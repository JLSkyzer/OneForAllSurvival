package dev.oneforallsurvival.phone.shadow;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le livre d'Ombre (lot T5, tâche 4) : le pseudo de chaque téléphone ({@code phone_id}), les canaux (clé normalisée, nom
 * d'origine, membres par {@code phone_id}) et leurs messages. Données du monde principal, écrites par le jeu avec le
 * reste du monde ; elles ne sortent que par {@link ShadowService}, qui n'en montre ni auteur ni membre.
 *
 * <p>Tout est borné : les plafonds viennent de l'appelant ; à la relecture, une entrée illisible est sautée et les
 * bornes dures s'appliquent. Aucun pseudo, nom de canal, texte, identifiant entier ni nom de joueur dans un {@code
 * toString}. Fil du serveur seulement.
 */
public final class ShadowBook extends SavedData {

    public static final String KEY = "oneforallsurvival_shadow";

    static final int HARD_MAX_PSEUDOS = 100_000;
    static final int HARD_MAX_CHANNELS = 100_000;
    static final int HARD_MAX_MEMBERS = 100_000;
    static final int HARD_MAX_MESSAGES = 10_000;
    static final int HARD_MAX_TEXT = 1_000;
    static final int HARD_MAX_NAME = 64;
    static final int HARD_MAX_BANS = 10_000;

    /**
     * Le pseudo d'un téléphone et qui l'a pris (l'équipe seule le sait : la tâche 5 le lit pour {@code /phone ombre qui}).
     */
    public record Pseudo(String name, UUID owner, String ownerName, long at) {

        @Override
        public String toString() {
            return "Pseudo[]";
        }
    }

    /** Un message : {@code phoneId} et {@code author} ne sortent jamais vers un lecteur. */
    public record Message(UUID id, UUID phoneId, UUID author, String pseudo, String text, long at) {

        @Override
        public String toString() {
            return "Message[" + text.length() + " caracteres]";
        }
    }

    /** Un canal : son nom d'origine, ses membres, ses messages du plus ancien au plus récent. */
    static final class Channel {
        final String name;
        final Set<UUID> members = new LinkedHashSet<>();
        final Deque<Message> messages = new ArrayDeque<>();

        Channel(String name) {
            this.name = name;
        }

        boolean empty() {
            return members.isEmpty() && messages.isEmpty();
        }
    }

    private final Map<UUID, Pseudo> pseudos = new LinkedHashMap<>();
    /** Index inverse : clé du pseudo → téléphone. */
    private final Map<String, UUID> byKey = new HashMap<>();
    private final Map<String, Channel> channels = new LinkedHashMap<>();
    /** Les bannissements posés par l'équipe : un par joueur au plus (le dernier remplace le précédent). */
    private final Map<UUID, Ban> bans = new LinkedHashMap<>();

    /**
     * Un bannissement : il vise le joueur réel <b>et</b> le téléphone qui portait le pseudo, de sorte qu'un {@code /phone
     * reset} ne le contourne pas et qu'un téléphone volé ne le fait pas passer. {@code until} : instant de fin
     * ({@code Long.MAX_VALUE} : sans fin).
     */
    public record Ban(UUID player, UUID phone, long until) {

        @Override
        public String toString() {
            return "Ban[]";
        }
    }

    public static ShadowBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ShadowBook::load, ShadowBook::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Pseudos
    // ---------------------------------------------------------------------------------------------

    public int pseudoCount() {
        return pseudos.size();
    }

    public Optional<Pseudo> pseudoOf(UUID phone) {
        return Optional.ofNullable(pseudos.get(phone));
    }

    /** Le téléphone qui porte ce pseudo (la casse ne compte pas), s'il y en a un. */
    public Optional<UUID> phoneOf(String pseudo) {
        return Optional.ofNullable(byKey.get(ShadowRules.pseudoKey(pseudo)));
    }

    public boolean pseudoTaken(String pseudo) {
        return byKey.containsKey(ShadowRules.pseudoKey(pseudo));
    }

    /**
     * Donne ce pseudo à ce téléphone. Faux, sans rien changer, si le téléphone en a déjà un ou si le pseudo est pris.
     * Le plafond de pseudos est l'affaire de l'appelant.
     */
    public boolean setPseudo(UUID phone, Pseudo pseudo) {
        String key = ShadowRules.pseudoKey(pseudo.name());
        if (pseudos.containsKey(phone) || byKey.containsKey(key)) {
            return false;
        }
        pseudos.put(phone, pseudo);
        byKey.put(key, phone);
        setDirty();
        return true;
    }

    /**
     * Libère le pseudo de ce téléphone et le retire de tous ses canaux (téléphone remis à zéro). Ses messages restent
     * jusqu'à leur péremption (l'équipe peut encore les lire). Un canal sans membre ni message est oublié. Rend vrai si
     * quelque chose a changé.
     */
    public boolean release(UUID phone) {
        boolean changed = false;
        Pseudo gone = pseudos.remove(phone);
        if (gone != null) {
            byKey.remove(ShadowRules.pseudoKey(gone.name()));
            changed = true;
        }
        for (var it = channels.values().iterator(); it.hasNext();) {
            Channel c = it.next();
            if (c.members.remove(phone)) {
                changed = true;
                if (c.empty()) {
                    it.remove();
                }
            }
        }
        if (changed) {
            setDirty();
        }
        return changed;
    }

    // ---------------------------------------------------------------------------------------------
    // Canaux
    // ---------------------------------------------------------------------------------------------

    public int channelCount() {
        return channels.size();
    }

    public boolean channelExists(String key) {
        return channels.containsKey(key);
    }

    public boolean isMember(String key, UUID phone) {
        Channel c = channels.get(key);
        return c != null && c.members.contains(phone);
    }

    /** Les canaux que ce téléphone a rejoints. */
    public int joinedCount(UUID phone) {
        int n = 0;
        for (Channel c : channels.values()) {
            if (c.members.contains(phone)) {
                n++;
            }
        }
        return n;
    }

    /** Les noms (d'origine) des canaux de ce téléphone, dans l'ordre de leur création. */
    public List<String> joinedNames(UUID phone) {
        List<String> out = new ArrayList<>();
        for (Channel c : channels.values()) {
            if (c.members.contains(phone)) {
                out.add(c.name);
            }
        }
        return out;
    }

    /** Les clés de tous les canaux (équipe : retrouver un canal par son identifiant de journal). */
    public List<String> channelKeys() {
        return new ArrayList<>(channels.keySet());
    }

    /** Le nom d'origine d'un canal, s'il existe. */
    public Optional<String> channelName(String key) {
        Channel c = channels.get(key);
        return c == null ? Optional.empty() : Optional.of(c.name);
    }

    /**
     * Ajoute ce téléphone aux membres de ce canal, qui est créé s'il n'existe pas ({@code name} est alors son nom
     * d'origine). Le plafond de canaux et de canaux par téléphone est l'affaire de l'appelant. Rend vrai si le canal
     * vient d'être créé.
     */
    public boolean join(String key, String name, UUID phone) {
        Channel c = channels.get(key);
        boolean created = c == null;
        if (created) {
            c = new Channel(name);
            channels.put(key, c);
        }
        if (c.members.size() < HARD_MAX_MEMBERS && c.members.add(phone) || created) {
            setDirty();
        }
        return created;
    }

    /** Retire ce téléphone des membres ; faux s'il n'y était pas. Un canal sans membre ni message est oublié. */
    public boolean leave(String key, UUID phone) {
        Channel c = channels.get(key);
        if (c == null || !c.members.remove(phone)) {
            return false;
        }
        if (c.empty()) {
            channels.remove(key);
        }
        setDirty();
        return true;
    }

    /** Ferme un canal : membres et messages partent. Faux s'il n'existe pas. */
    public boolean close(String key) {
        if (channels.remove(key) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    /** Les téléphones membres de ce canal (copie ; serveur seulement, jamais vers un lecteur). */
    public Set<UUID> members(String key) {
        Channel c = channels.get(key);
        return c == null ? Set.of() : new LinkedHashSet<>(c.members);
    }

    // ---------------------------------------------------------------------------------------------
    // Messages
    // ---------------------------------------------------------------------------------------------

    /** Range un message, le plus récent ; au-delà de {@code maxPerChannel}, le plus ancien tombe. Faux si le canal n'existe pas. */
    public boolean addMessage(String key, Message message, int maxPerChannel) {
        Channel c = channels.get(key);
        if (c == null) {
            return false;
        }
        c.messages.addLast(message);
        int max = Math.max(1, Math.min(maxPerChannel, HARD_MAX_MESSAGES));
        while (c.messages.size() > max) {
            c.messages.pollFirst();
        }
        setDirty();
        return true;
    }

    public int messageCount() {
        int n = 0;
        for (Channel c : channels.values()) {
            n += c.messages.size();
        }
        return n;
    }

    public int messageCount(String key) {
        Channel c = channels.get(key);
        return c == null ? 0 : c.messages.size();
    }

    /**
     * Les messages de ce canal, du plus ancien au plus récent, {@code max} au plus, parmi ceux qui précèdent {@code before}
     * (nul : depuis le plus récent) et que {@code live} garde. Un curseur qui n'existe plus ne rend rien.
     */
    public List<Message> latest(String key, @Nullable UUID before, int max, java.util.function.Predicate<Message> live) {
        Channel c = channels.get(key);
        if (c == null || max <= 0) {
            return List.of();
        }
        List<Message> all = new ArrayList<>(c.messages);
        int i = all.size() - 1;
        if (before != null) {
            while (i >= 0 && !all.get(i).id().equals(before)) {
                i--;
            }
            if (i < 0) {
                return List.of();
            }
            i--;
        }
        List<Message> out = new ArrayList<>();
        for (; i >= 0 && out.size() < max; i--) {
            if (live.test(all.get(i))) {
                out.add(all.get(i));
            }
        }
        java.util.Collections.reverse(out);
        return out;
    }

    /** Un message par son identifiant, avec la clé de son canal (commandes de l'équipe). */
    public Optional<Map.Entry<String, Message>> findMessage(UUID id) {
        for (Map.Entry<String, Channel> e : channels.entrySet()) {
            for (Message m : e.getValue().messages) {
                if (m.id().equals(id)) {
                    return Optional.of(Map.entry(e.getKey(), m));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Le balayage : ramène chaque date dans {@code [0, now]}, efface les messages de {@code keepHours} heures ou plus,
     * oublie les canaux sans membre ni message. Rend le nombre de messages effacés.
     */
    public int sweep(long now, int keepHours) {
        int removed = 0;
        boolean changed = false;
        for (var it = channels.values().iterator(); it.hasNext();) {
            Channel c = it.next();
            Deque<Message> kept = new ArrayDeque<>();
            for (Message m : c.messages) {
                if (ShadowRules.expired(m.at(), now, keepHours)) {
                    removed++;
                    continue;
                }
                long at = ShadowRules.clampAt(m.at(), now);
                if (at != m.at()) {
                    m = new Message(m.id(), m.phoneId(), m.author(), m.pseudo(), m.text(), at);
                    changed = true;
                }
                kept.addLast(m);
            }
            if (kept.size() != c.messages.size() || changed) {
                c.messages.clear();
                c.messages.addAll(kept);
            }
            if (c.empty()) {
                it.remove();
                changed = true;
            }
        }
        if (removed > 0 || changed) {
            setDirty();
        }
        return removed;
    }

    /** Retire un message par son identifiant (équipe). Rend la clé de son canal et le message, ou vide s'il n'existe plus. */
    public Optional<Map.Entry<String, Message>> removeMessage(UUID id) {
        for (Map.Entry<String, Channel> e : channels.entrySet()) {
            Channel c = e.getValue();
            for (Message m : c.messages) {
                if (m.id().equals(id)) {
                    c.messages.remove(m);
                    Optional<Map.Entry<String, Message>> out = Optional.of(Map.entry(e.getKey(), m));
                    if (c.empty()) {
                        channels.remove(e.getKey());
                    }
                    setDirty();
                    return out;
                }
            }
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------------------------------------
    // Bannissements (équipe)
    // ---------------------------------------------------------------------------------------------

    /** Pose (ou remplace) le bannissement de ce joueur ; la table est bornée (le plus ancien tombe). */
    public void ban(Ban ban) {
        bans.remove(ban.player());
        bans.put(ban.player(), ban);
        while (bans.size() > HARD_MAX_BANS) {
            bans.remove(bans.keySet().iterator().next());
        }
        setDirty();
    }

    /** Ce joueur ou ce téléphone est-il banni à cet instant ? */
    public boolean banned(UUID player, UUID phone, long now) {
        for (Ban b : bans.values()) {
            if ((b.player().equals(player) || b.phone().equals(phone))
                    && dev.oneforallsurvival.phone.echo.EchoRules.suspended(b.until(), now)) {
                return true;
            }
        }
        return false;
    }

    /** Lève tout bannissement qui vise ce joueur ou ce téléphone ; faux s'il n'y en avait aucun. */
    public boolean lift(@Nullable UUID player, @Nullable UUID phone) {
        boolean changed = bans.values().removeIf(b -> b.player().equals(player) || b.phone().equals(phone));
        if (changed) {
            setDirty();
        }
        return changed;
    }

    /** Oublie les bannissements finis. */
    public int purgeBans(long now) {
        int before = bans.size();
        if (bans.values().removeIf(b -> !dev.oneforallsurvival.phone.echo.EchoRules.suspended(b.until(), now))) {
            setDirty();
        }
        return before - bans.size();
    }

    public int banCount() {
        return bans.size();
    }

    /** Essais : vide le livre (pseudos, canaux, messages, bannissements). */
    public void clear() {
        pseudos.clear();
        byKey.clear();
        channels.clear();
        bans.clear();
        setDirty();
    }

    @Override
    public String toString() {
        return "ShadowBook[" + pseudos.size() + " pseudos, " + channels.size() + " canaux, " + bans.size() + " bans]";
    }

    // ---------------------------------------------------------------------------------------------
    // Disque
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag ps = new ListTag();
        for (Map.Entry<UUID, Pseudo> e : pseudos.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("phone", e.getKey());
            t.putString("name", e.getValue().name());
            t.putUUID("owner", e.getValue().owner());
            t.putString("ownerName", e.getValue().ownerName());
            t.putLong("at", e.getValue().at());
            ps.add(t);
        }
        tag.put("pseudos", ps);
        ListTag cs = new ListTag();
        for (Channel c : channels.values()) {
            CompoundTag t = new CompoundTag();
            t.putString("name", c.name);
            ListTag members = new ListTag();
            for (UUID m : c.members) {
                members.add(NbtUtils.createUUID(m));
            }
            t.put("members", members);
            ListTag messages = new ListTag();
            for (Message m : c.messages) {
                CompoundTag mt = new CompoundTag();
                mt.putUUID("id", m.id());
                mt.putUUID("phone", m.phoneId());
                mt.putUUID("author", m.author());
                mt.putString("pseudo", m.pseudo());
                mt.putString("text", m.text());
                mt.putLong("at", m.at());
                messages.add(mt);
            }
            t.put("messages", messages);
            cs.add(t);
        }
        tag.put("channels", cs);
        ListTag bs = new ListTag();
        for (Ban b : bans.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("player", b.player());
            t.putUUID("phone", b.phone());
            t.putLong("until", b.until());
            bs.add(t);
        }
        tag.put("bans", bs);
        return tag;
    }

    /** Relit le livre ; une entrée illisible est sautée, les bornes sont ramenées à leur plafond. */
    public static ShadowBook load(CompoundTag tag) {
        ShadowBook book = new ShadowBook();
        if (tag.contains("pseudos", Tag.TAG_LIST)) {
            ListTag list = tag.getList("pseudos", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size() && book.pseudos.size() < HARD_MAX_PSEUDOS; i++) {
                CompoundTag t = list.getCompound(i);
                if (!t.hasUUID("phone") || !t.hasUUID("owner")) {
                    continue;
                }
                Optional<String> name = ShadowRules.pseudo(t.getString("name"));
                if (name.isEmpty() || book.pseudos.containsKey(t.getUUID("phone"))
                        || book.byKey.containsKey(ShadowRules.pseudoKey(name.get()))) {
                    continue;
                }
                String ownerName = t.getString("ownerName");
                if (ownerName.length() > HARD_MAX_NAME) {
                    ownerName = ownerName.substring(0, HARD_MAX_NAME);
                }
                UUID phone = t.getUUID("phone");
                book.pseudos.put(phone, new Pseudo(name.get(), t.getUUID("owner"), ownerName, Math.max(0L, t.getLong("at"))));
                book.byKey.put(ShadowRules.pseudoKey(name.get()), phone);
            }
        }
        if (tag.contains("channels", Tag.TAG_LIST)) {
            ListTag list = tag.getList("channels", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size() && book.channels.size() < HARD_MAX_CHANNELS; i++) {
                CompoundTag t = list.getCompound(i);
                Optional<String> name = ShadowRules.channel(t.getString("name"));
                if (name.isEmpty() || book.channels.containsKey(ShadowRules.channelKey(name.get()))) {
                    continue;
                }
                Channel c = new Channel(name.get());
                ListTag members = t.getList("members", Tag.TAG_INT_ARRAY);
                for (int j = 0; j < members.size() && c.members.size() < HARD_MAX_MEMBERS; j++) {
                    if (members.get(j) instanceof net.minecraft.nbt.IntArrayTag array && array.size() == 4) {
                        c.members.add(NbtUtils.loadUUID(array));
                    }
                }
                ListTag messages = t.getList("messages", Tag.TAG_COMPOUND);
                for (int j = 0; j < messages.size() && c.messages.size() < HARD_MAX_MESSAGES; j++) {
                    CompoundTag mt = messages.getCompound(j);
                    if (!mt.hasUUID("id") || !mt.hasUUID("phone") || !mt.hasUUID("author")) {
                        continue;
                    }
                    String text = mt.getString("text");
                    if (text.length() > HARD_MAX_TEXT) {
                        text = text.substring(0, HARD_MAX_TEXT);
                    }
                    String pseudo = mt.getString("pseudo");
                    if (pseudo.length() > ShadowRules.PSEUDO_MAX) {
                        pseudo = pseudo.substring(0, ShadowRules.PSEUDO_MAX);
                    }
                    c.messages.addLast(new Message(mt.getUUID("id"), mt.getUUID("phone"), mt.getUUID("author"), pseudo,
                            text, Math.max(0L, mt.getLong("at"))));
                }
                if (!c.empty()) {
                    book.channels.put(ShadowRules.channelKey(name.get()), c);
                }
            }
        }
        if (tag.contains("bans", Tag.TAG_LIST)) {
            ListTag list = tag.getList("bans", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size() && book.bans.size() < HARD_MAX_BANS; i++) {
                CompoundTag t = list.getCompound(i);
                if (t.hasUUID("player") && t.hasUUID("phone") && t.contains("until", Tag.TAG_LONG)) {
                    book.bans.put(t.getUUID("player"), new Ban(t.getUUID("player"), t.getUUID("phone"), t.getLong("until")));
                }
            }
        }
        return book;
    }
}
