package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les conversations de chaque carte SIM, gardées par le serveur (données du monde principal, écrites par le jeu avec le
 * reste du monde). Tout est rangé par identifiant de carte ({@code simId}) : les conversations suivent la carte d'un
 * téléphone à l'autre, et une carte remplacée les garde. Chaque conversation est celle d'un correspondant, désigné par
 * son numéro (dix chiffres sans espaces). Au plus {@link MessageRules#MAX_CONVERSATIONS} conversations par carte et
 * {@link MessageRules#MAX_MESSAGES} messages par conversation, à l'écriture comme à la lecture.
 *
 * <p>Au plus {@link MessageRules#MAX_BOOKS} cartes sur le serveur, comme les carnets ({@code PhoneDirectory}) : une carte
 * désactivée ou inconnue du registre ne reçoit pas de conversation neuve, et au plafond ce sont les conversations de
 * ces cartes mortes qui sont oubliées (celles des cartes actives ou suspendues, jamais ; sous le plafond, une carte
 * morte garde les siennes). Rien ici ne vérifie qu'un joueur a le droit de toucher à une carte : l'appelant passe le
 * {@code simId} de la ligne qu'il a vérifiée. Ne se touche que depuis le fil du serveur ; aucun texte de message ne
 * sort dans un {@code toString} ni un journal.
 */
public final class PhoneMessages extends SavedData {

    public static final String KEY = "oneforallsurvival_phone_messages";

    /** Une conversation vue de dehors : son correspondant, son dernier message, ses messages non lus. */
    public record Conversation(String number, Message last, int unread) {}

    /** Place pour un message de ce sens dans les conversations d'une carte. */
    public enum Room {
        YES,
        /** La carte est désactivée ou inconnue du registre : elle ne reçoit pas de conversation neuve. */
        DEAD_CARD,
        /** Un message envoyé ne fait pas tomber une conversation : la carte en a déjà le maximum. */
        CONVERSATIONS_FULL,
        /** Le serveur garde déjà le maximum de cartes vivantes avec des conversations. */
        SERVER_FULL
    }

    /** Une conversation : ses messages du plus ancien au plus récent, et combien sont non lus (les plus récents). */
    private static final class Chat {
        private final List<Message> messages = new ArrayList<>();
        private int unread;
        /** Ordre d'écriture dans le registre : départage deux messages du même instant (le plus récemment écrit gagne). */
        private long touched;

        private Message last() {
            return messages.get(messages.size() - 1);
        }
    }

    /** Les conversations d'une carte, par numéro de correspondant. */
    private static final class Book {
        private final Map<String, Chat> threads = new LinkedHashMap<>();
    }

    private final Map<UUID, Book> books = new LinkedHashMap<>();
    private long clock;
    private Predicate<UUID> liveCard;

    /** Un registre neuf, détaché du monde (essais), où toute carte est vivante ; celui du serveur : {@link #get}. */
    public PhoneMessages() {
        this(simId -> true);
    }

    /** Un registre neuf, détaché du monde (essais), qui juge les cartes par {@code liveCard}. */
    public PhoneMessages(Predicate<UUID> liveCard) {
        this.liveCard = Objects.requireNonNull(liveCard, "liveCard");
    }

    /** Les conversations du serveur ; une carte y est vivante si le registre la connaît et qu'elle n'est pas désactivée. */
    public static PhoneMessages get(MinecraftServer server) {
        PhoneMessages messages = server.overworld().getDataStorage()
                .computeIfAbsent(PhoneMessages::load, PhoneMessages::new, KEY);
        messages.liveCard = simId -> PhoneOperators.get(server).card(simId)
                .filter(card -> card.state() != SimCard.State.DEACTIVATED).isPresent();
        return messages;
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    /** Les conversations de cette carte, la plus récente en tête (dernier message le plus récent). Copie. */
    public List<Conversation> conversations(UUID simId) {
        Book book = books.get(simId);
        if (book == null) {
            return List.of();
        }
        List<Map.Entry<String, Chat>> rows = new ArrayList<>(book.threads.entrySet());
        rows.sort(Comparator.<Map.Entry<String, Chat>>comparingLong(e -> e.getValue().last().atMillis())
                .thenComparingLong(e -> e.getValue().touched).reversed());
        return rows.stream().map(e -> new Conversation(e.getKey(), e.getValue().last(), e.getValue().unread)).toList();
    }

    /** Les messages échangés avec ce numéro (écrit avec ou sans espaces), du plus ancien au plus récent. Copie. */
    public List<Message> thread(UUID simId, String number) {
        Chat thread = threadOf(simId, number);
        return thread == null ? List.of() : List.copyOf(thread.messages);
    }

    /** Les messages non lus de cette carte, toutes conversations confondues. */
    public int unread(UUID simId) {
        Book book = books.get(simId);
        return book == null ? 0 : book.threads.values().stream().mapToInt(t -> t.unread).sum();
    }

    /** Les messages non lus de la conversation avec ce numéro. */
    public int unread(UUID simId, String number) {
        Chat thread = threadOf(simId, number);
        return thread == null ? 0 : thread.unread;
    }

    /** Ce message est-il un message envoyé resté « non distribué » dans cette conversation, donc à renvoyer ? */
    public boolean resendable(UUID simId, String number, UUID messageId) {
        return find(simId, number, messageId).filter(m -> m.dir() == Message.Direction.OUT
                && m.status() == Message.Status.UNDELIVERED).isPresent();
    }

    /** Ce message de cette conversation, s'il existe. */
    public Optional<Message> find(UUID simId, String number, UUID messageId) {
        Chat thread = threadOf(simId, number);
        return thread == null ? Optional.empty()
                : thread.messages.stream().filter(m -> m.id().equals(messageId)).findFirst();
    }

    /**
     * Les photos que les messages de ce serveur citent, toutes cartes confondues (lot T4, tâche 7) : la source de
     * références du balayage des photos. Une photo qu'aucune conversation ni galerie ne cite n'a plus de raison de vivre.
     */
    public Set<UUID> referencedPhotos() {
        Set<UUID> out = new HashSet<>();
        for (Book book : books.values()) {
            for (Chat thread : book.threads.values()) {
                for (Message m : thread.messages) {
                    if (m.photo() != null) {
                        out.add(m.photo());
                    }
                }
            }
        }
        return out;
    }

    /** Les vocaux que les messages de ce serveur citent, toutes cartes confondues (balayage des fichiers). */
    public Set<UUID> referencedVoiceNotes() {
        Set<UUID> out = new HashSet<>();
        for (Book book : books.values()) {
            for (Chat thread : book.threads.values()) {
                for (Message m : thread.messages) {
                    if (m.extra() != null && m.extra().kind() == Extra.Kind.VOICE) {
                        out.add(m.extra().ref());
                    }
                }
            }
        }
        return out;
    }

    /** Une conversation de cette carte cite-t-elle ce vocal ? (le droit d'écouter un vocal reçu ou envoyé) */
    public boolean citesVoice(UUID simId, UUID voice) {
        Book book = books.get(simId);
        if (book == null || voice == null) {
            return false;
        }
        for (Chat thread : book.threads.values()) {
            for (Message m : thread.messages) {
                if (m.extra() != null && m.extra().kind() == Extra.Kind.VOICE && voice.equals(m.extra().ref())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Une conversation de cette carte cite-t-elle cette photo ? (le droit de voir d'une photo reçue ou envoyée) */
    public boolean cites(UUID simId, UUID photo) {
        Book book = books.get(simId);
        if (book == null || photo == null) {
            return false;
        }
        for (Chat thread : book.threads.values()) {
            for (Message m : thread.messages) {
                if (photo.equals(m.photo())) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Écriture
    // ---------------------------------------------------------------------------------------------

    /**
     * Peut-on écrire un message de ce sens dans la conversation de cette carte avec ce numéro ? Une conversation
     * existante s'écrit toujours. Une neuve n'est ouverte qu'à une carte vivante, sous {@link MessageRules#MAX_BOOKS}
     * cartes (au plafond, les cartes mortes sont oubliées d'abord) ; et quand la carte a déjà
     * {@link MessageRules#MAX_CONVERSATIONS} conversations, un message reçu fait tomber la plus ancienne, un message
     * envoyé est refusé. Ne crée rien.
     */
    public Room room(UUID simId, String number, Message.Direction dir) {
        Optional<String> parsed = SimNumbers.parse(number);
        if (parsed.isEmpty()) {
            return Room.CONVERSATIONS_FULL;
        }
        Book book = books.get(simId);
        if (book != null && book.threads.containsKey(parsed.get())) {
            return Room.YES;
        }
        if (book != null) {
            return book.threads.size() >= MessageRules.MAX_CONVERSATIONS && dir == Message.Direction.OUT
                    ? Room.CONVERSATIONS_FULL : Room.YES;
        }
        if (!liveCard.test(simId)) {
            return Room.DEAD_CARD;
        }
        if (books.size() >= MessageRules.MAX_BOOKS && books.keySet().removeIf(id -> !liveCard.test(id))) {
            setDirty();
        }
        return books.size() >= MessageRules.MAX_BOOKS ? Room.SERVER_FULL : Room.YES;
    }

    /**
     * Écrit ce message à la fin de la conversation de cette carte avec ce numéro ; au-delà de
     * {@link MessageRules#MAX_MESSAGES}, le plus ancien tombe. Un message reçu ({@code unreadForOwner}) compte comme non
     * lu. Un message reçu dans une carte qui a déjà {@link MessageRules#MAX_CONVERSATIONS} conversations fait tomber la
     * plus ancienne des lues (à défaut, la plus ancienne).
     *
     * @return faux, sans rien changer, si {@link #room} ne rend pas {@code YES} ou si le numéro n'est pas un numéro de
     *         carte
     */
    public boolean add(UUID simId, String number, Message message, boolean unreadForOwner) {
        Objects.requireNonNull(simId, "simId");
        Objects.requireNonNull(message, "message");
        Optional<String> parsed = SimNumbers.parse(number);
        if (parsed.isEmpty() || room(simId, parsed.get(), message.dir()) != Room.YES) {
            return false;
        }
        Book book = books.computeIfAbsent(simId, id -> new Book());
        Chat thread = book.threads.get(parsed.get());
        if (thread == null) {
            if (book.threads.size() >= MessageRules.MAX_CONVERSATIONS) {
                dropOldest(book);
            }
            thread = new Chat();
            book.threads.put(parsed.get(), thread);
        }
        thread.messages.add(message);
        if (unreadForOwner) {
            thread.unread++;
        }
        while (thread.messages.size() > MessageRules.MAX_MESSAGES) {
            thread.messages.remove(0);
        }
        thread.unread = Math.min(thread.unread, thread.messages.size());
        thread.touched = ++clock;
        setDirty();
        return true;
    }

    /**
     * Retire un message d'une conversation (le remplacement d'un message renvoyé). Le dernier message d'une
     * conversation l'efface avec lui.
     *
     * @return faux, et rien ne change, si ce message n'est pas dans cette conversation
     */
    public boolean remove(UUID simId, String number, UUID messageId) {
        Chat thread = threadOf(simId, number);
        if (thread == null) {
            return false;
        }
        int index = -1;
        for (int i = 0; i < thread.messages.size(); i++) {
            if (thread.messages.get(i).id().equals(messageId)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return false;
        }
        if (thread.messages.size() == 1) {
            return delete(simId, number);
        }
        // Les non lus sont les derniers messages REÇUS (les siens ne comptent jamais) : seul un message reçu retiré parmi
        // eux en fait un de moins. Retirer son propre message (le renvoi) ne lit aucun message reçu.
        if (thread.messages.get(index).dir() == Message.Direction.IN) {
            int recusDepuisLa = 0;
            for (int i = index; i < thread.messages.size(); i++) {
                if (thread.messages.get(i).dir() == Message.Direction.IN) {
                    recusDepuisLa++;
                }
            }
            if (recusDepuisLa <= thread.unread) {
                thread.unread--;
            }
        }
        thread.messages.remove(index);
        setDirty();
        return true;
    }

    /** Marque toute la conversation avec ce numéro comme lue. */
    public void markRead(UUID simId, String number) {
        Chat thread = threadOf(simId, number);
        if (thread != null && thread.unread > 0) {
            thread.unread = 0;
            setDirty();
        }
    }

    /**
     * Efface la conversation avec ce numéro.
     *
     * @return faux, et rien ne change, si cette carte n'a pas de conversation avec lui
     */
    public boolean delete(UUID simId, String number) {
        Book book = books.get(simId);
        Optional<String> parsed = SimNumbers.parse(number);
        if (book == null || parsed.isEmpty() || book.threads.remove(parsed.get()) == null) {
            return false;
        }
        if (book.threads.isEmpty()) {
            books.remove(simId);
        }
        setDirty();
        return true;
    }

    @Nullable
    private Chat threadOf(UUID simId, String number) {
        Book book = books.get(simId);
        Optional<String> parsed = SimNumbers.parse(number);
        return book == null || parsed.isEmpty() ? null : book.threads.get(parsed.get());
    }

    /** Fait tomber la conversation la plus ancienne (dernier message le plus ancien) : une lue d'abord. */
    private static void dropOldest(Book book) {
        Comparator<Map.Entry<String, Chat>> oldest = Comparator
                .<Map.Entry<String, Chat>>comparingLong(e -> e.getValue().last().atMillis())
                .thenComparingLong(e -> e.getValue().touched);
        book.threads.entrySet().stream().filter(e -> e.getValue().unread == 0).min(oldest)
                .or(() -> book.threads.entrySet().stream().min(oldest))
                .ifPresent(e -> book.threads.remove(e.getKey()));
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag bookList = new ListTag();
        books.forEach((simId, book) -> {
            CompoundTag row = new CompoundTag();
            row.putUUID("sim", simId);
            ListTag threads = new ListTag();
            // Dans l'ordre d'écriture : la relecture retrouve l'ordre de départage.
            book.threads.entrySet().stream().sorted(Comparator.comparingLong(e -> e.getValue().touched))
                    .forEach(e -> {
                        CompoundTag thread = new CompoundTag();
                        thread.putString("number", e.getKey());
                        thread.putInt("unread", e.getValue().unread);
                        ListTag messages = new ListTag();
                        e.getValue().messages.forEach(m -> messages.add(m.save()));
                        thread.put("messages", messages);
                        threads.add(thread);
                    });
            row.put("threads", threads);
            bookList.add(row);
        });
        tag.put("books", bookList);
        return tag;
    }

    /**
     * Relit les conversations, sans jamais planter : une entrée illisible est ignorée ({@link Message#load}, numéro qui
     * n'est pas un numéro de carte écrit en dix chiffres), un doublon aussi (carte ou conversation déjà relue : la
     * première gagne), et chaque liste s'arrête à son plafond : les premières cartes lues restent
     * ({@link MessageRules#MAX_BOOKS}), les conversations et les messages les plus récents restent (ce sont les plus
     * anciens qui tombent).
     */
    public static PhoneMessages load(CompoundTag tag) {
        PhoneMessages messages = new PhoneMessages();
        for (Tag entry : tag.getList("books", Tag.TAG_COMPOUND)) {
            if (messages.books.size() >= MessageRules.MAX_BOOKS) {
                break;
            }
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("sim") || messages.books.containsKey(row.getUUID("sim"))) {
                continue;
            }
            Book book = messages.readBook(row);
            if (!book.threads.isEmpty()) {
                messages.books.put(row.getUUID("sim"), book);
            }
        }
        return messages;
    }

    private Book readBook(CompoundTag row) {
        Book book = new Book();
        for (Tag entry : row.getList("threads", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) entry;
            String raw = line.getString("number");
            Optional<String> number = SimNumbers.parse(raw);
            if (number.isEmpty() || !number.get().equals(raw) || book.threads.containsKey(raw)) {
                continue;
            }
            Chat thread = new Chat();
            for (Tag message : line.getList("messages", Tag.TAG_COMPOUND)) {
                Message read = Message.load((CompoundTag) message);
                if (read != null) {
                    thread.messages.add(read);
                }
            }
            if (thread.messages.isEmpty()) {
                continue;
            }
            while (thread.messages.size() > MessageRules.MAX_MESSAGES) {
                thread.messages.remove(0);
            }
            thread.unread = Math.max(0, Math.min(line.getInt("unread"), thread.messages.size()));
            thread.touched = ++clock;
            book.threads.put(raw, thread);
        }
        while (book.threads.size() > MessageRules.MAX_CONVERSATIONS) {
            // Écrites de la moins récente à la plus récente : la première tombe.
            book.threads.remove(book.threads.keySet().iterator().next());
        }
        return book;
    }
}
