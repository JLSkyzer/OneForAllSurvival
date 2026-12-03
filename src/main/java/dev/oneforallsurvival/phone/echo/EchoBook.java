package dev.oneforallsurvival.phone.echo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le livre d'Écho (lot T5, tâche 2) : les publications dans l'ordre où elles sont nées (le fil se lit à l'envers), les
 * « j'aime » de chacune, les suspensions de compte, ce que chaque joueur a vu de ses mentions et le compte du jour des
 * publications officielles. Données du monde principal, écrites par le jeu avec le reste du monde.
 *
 * <p>Tout est borné : le nombre de publications par le plafond de l'appelant ({@link #add}), le reste par les bornes de
 * lecture. Une entrée illisible est sautée à la lecture, jamais d'exception. Aucun texte, nom ni identifiant entier
 * dans un {@code toString}. Fil du serveur seulement.
 */
public final class EchoBook extends SavedData {

    public static final String KEY = "oneforallsurvival_echo";

    /** Bornes dures de lecture (le plafond réglable de {@code echoPostsMax} va jusqu'à 100 000). */
    static final int HARD_MAX_POSTS = 100_000;
    static final int HARD_MAX_TEXT = 1_000;
    static final int HARD_MAX_MENTIONS = 50;
    static final int HARD_MAX_LIKES = 100_000;
    static final int HARD_MAX_PLAYERS = 100_000;
    /** Avis de retrait gardés au plus par auteur : au-delà, le compte ne grandit plus. */
    static final int HARD_MAX_NOTICES = 1_000;

    /** Dans l'ordre de naissance : la dernière entrée est la plus récente. */
    private final Map<UUID, EchoPost> posts = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> likes = new HashMap<>();
    /** Joueur → fin de la suspension ({@link EchoRules#FOREVER} : sans fin). */
    private final Map<UUID, Long> suspensions = new LinkedHashMap<>();
    /** Joueur → instant jusqu'où ses mentions ont été vues (page « Mentions » ouverte). */
    private final Map<UUID, Long> mentionsSeen = new LinkedHashMap<>();
    /** Joueur → instant jusqu'où ses mentions lui ont été annoncées (en ligne, ou à sa connexion). */
    private final Map<UUID, Long> mentionsNoticed = new LinkedHashMap<>();
    /** Auteur → publications retirées par l'équipe dont il n'a pas encore été prévenu (il était absent). */
    private final Map<UUID, Integer> removalNotices = new LinkedHashMap<>();
    private long officialDay = Long.MIN_VALUE;
    private int officialCount;

    public static EchoBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(EchoBook::load, EchoBook::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Publications
    // ---------------------------------------------------------------------------------------------

    public int size() {
        return posts.size();
    }

    public Optional<EchoPost> get(UUID id) {
        return Optional.ofNullable(posts.get(id));
    }

    /** La publication si elle existe et n'est pas retirée. */
    public Optional<EchoPost> visible(UUID id) {
        return Optional.ofNullable(posts.get(id)).filter(p -> !p.removed());
    }

    /**
     * Range une publication, la plus récente. Au-delà de {@code maxPosts}, les plus anciennes tombent (la nouvelle n'est
     * jamais refusée) ; elles sont rendues, avec leurs « j'aime » déjà effacés.
     */
    public List<EchoPost> add(EchoPost post, int maxPosts) {
        posts.remove(post.id());
        posts.put(post.id(), post);
        List<EchoPost> dropped = new ArrayList<>();
        int max = Math.max(1, maxPosts);
        while (posts.size() > max) {
            UUID oldest = posts.keySet().iterator().next();
            dropped.add(posts.remove(oldest));
            likes.remove(oldest);
        }
        setDirty();
        return dropped;
    }

    /** Fait tomber les plus anciennes au-delà de {@code maxPosts} (plafond réglé plus bas depuis la dernière fois). */
    public List<EchoPost> trim(int maxPosts) {
        List<EchoPost> dropped = new ArrayList<>();
        int max = Math.max(1, maxPosts);
        while (posts.size() > max) {
            UUID oldest = posts.keySet().iterator().next();
            dropped.add(posts.remove(oldest));
            likes.remove(oldest);
        }
        if (!dropped.isEmpty()) {
            setDirty();
        }
        return dropped;
    }

    /** Remplace une publication déjà là, sans changer sa place. Faux si elle n'existe plus. */
    public boolean replace(EchoPost post) {
        if (!posts.containsKey(post.id())) {
            return false;
        }
        posts.put(post.id(), post);
        setDirty();
        return true;
    }

    /** Efface une publication et ses « j'aime ». Rend la publication, vide si elle n'existe pas. */
    public Optional<EchoPost> remove(UUID id) {
        EchoPost gone = posts.remove(id);
        if (gone == null) {
            return Optional.empty();
        }
        likes.remove(id);
        setDirty();
        return Optional.of(gone);
    }

    /**
     * Retire une publication pour tous (l'équipe) : elle reste au livre, marquée retirée, pour qu'on sache encore qui
     * l'a écrite et quoi en dire à l'auteur, mais n'apparaît plus dans aucun fil, perd ses « j'aime » et ne retient plus
     * sa photo. Rend la publication telle qu'elle était, vide si elle n'existe pas ou l'est déjà.
     */
    public Optional<EchoPost> retire(UUID id) {
        EchoPost post = posts.get(id);
        if (post == null || post.removed()) {
            return Optional.empty();
        }
        posts.put(id, post.withRemoved(true));
        likes.remove(id);
        setDirty();
        return Optional.of(post);
    }

    /**
     * Les publications qui passent {@code filter} (hors retirées), la plus récente d'abord, à partir de celle qui suit
     * {@code before} dans cet ordre (nul : depuis la plus récente), {@code max} au plus. Un curseur qui n'existe plus ne
     * rend rien.
     */
    public List<EchoPost> newestFirst(Predicate<EchoPost> filter, @Nullable UUID before, int max) {
        List<EchoPost> out = new ArrayList<>();
        if (max <= 0 || (before != null && !posts.containsKey(before))) {
            return out;
        }
        List<EchoPost> all = new ArrayList<>(posts.values());
        int i = all.size() - 1;
        if (before != null) {
            while (i >= 0 && !all.get(i).id().equals(before)) {
                i--;
            }
            i--;
        }
        for (; i >= 0 && out.size() < max; i--) {
            EchoPost p = all.get(i);
            if (!p.removed() && filter.test(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Toutes les publications, la plus ancienne d'abord (copie). */
    public List<EchoPost> all() {
        return new ArrayList<>(posts.values());
    }

    /** Les photos que des publications non retirées citent encore : elles ne se balaient pas. */
    public Set<UUID> referencedPhotos() {
        Set<UUID> out = new HashSet<>();
        for (EchoPost p : posts.values()) {
            if (!p.removed() && p.photo() != null) {
                out.add(p.photo());
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // « J'aime »
    // ---------------------------------------------------------------------------------------------

    public int likeCount(UUID post) {
        Set<UUID> set = likes.get(post);
        return set == null ? 0 : set.size();
    }

    public boolean liked(UUID post, UUID player) {
        Set<UUID> set = likes.get(post);
        return set != null && set.contains(player);
    }

    /** Pose ou retire le « j'aime » ; vrai si quelque chose a changé (un deuxième « j'aime » n'en fait pas deux). */
    public boolean setLike(UUID post, UUID player, boolean on) {
        EchoPost target = posts.get(post);
        if (target == null || target.removed()) {
            return false;
        }
        boolean changed;
        if (on) {
            changed = likes.computeIfAbsent(post, k -> new LinkedHashSet<>()).add(player);
        } else {
            Set<UUID> set = likes.get(post);
            changed = set != null && set.remove(player);
            if (set != null && set.isEmpty()) {
                likes.remove(post);
            }
        }
        if (changed) {
            setDirty();
        }
        return changed;
    }

    // ---------------------------------------------------------------------------------------------
    // Suspensions
    // ---------------------------------------------------------------------------------------------

    public void suspend(UUID player, long until) {
        suspensions.put(player, until);
        setDirty();
    }

    /** Levée de la suspension ; faux si le joueur n'était pas suspendu. */
    public boolean lift(UUID player) {
        boolean was = suspensions.remove(player) != null;
        if (was) {
            setDirty();
        }
        return was;
    }

    /** La fin de la suspension inscrite pour ce joueur (même passée), ou vide. */
    public Optional<Long> suspensionOf(UUID player) {
        return Optional.ofNullable(suspensions.get(player));
    }

    /** Ce compte est-il suspendu à cet instant ? */
    public boolean suspended(UUID player, long now) {
        Long until = suspensions.get(player);
        return until != null && EchoRules.suspended(until, now);
    }

    /** Oublie les suspensions finies. */
    public int forgetEndedSuspensions(long now) {
        int before = suspensions.size();
        if (suspensions.values().removeIf(until -> !EchoRules.suspended(until, now))) {
            setDirty();
        }
        return before - suspensions.size();
    }

    // ---------------------------------------------------------------------------------------------
    // Mentions
    // ---------------------------------------------------------------------------------------------

    public long mentionsSeen(UUID player) {
        return mentionsSeen.getOrDefault(player, 0L);
    }

    public long mentionsNoticed(UUID player) {
        return mentionsNoticed.getOrDefault(player, 0L);
    }

    public void markMentionsSeen(UUID player, long at) {
        if (put(mentionsSeen, player, Math.max(at, mentionsSeen(player)))) {
            setDirty();
        }
    }

    public void markMentionsNoticed(UUID player, long at) {
        if (put(mentionsNoticed, player, Math.max(at, mentionsNoticed(player)))) {
            setDirty();
        }
    }

    /** Les mentions non retirées de ce joueur, nées après {@code since}. */
    public int mentionsAfter(UUID player, long since) {
        int n = 0;
        for (EchoPost p : posts.values()) {
            if (!p.removed() && p.at() > since && p.mentions().contains(player)) {
                n++;
            }
        }
        return n;
    }

    /** Borne la table à {@link #HARD_MAX_PLAYERS} entrées (la plus ancienne tombe). */
    private static boolean put(Map<UUID, Long> map, UUID player, long value) {
        Long old = map.remove(player);
        map.put(player, value);
        while (map.size() > HARD_MAX_PLAYERS) {
            map.remove(map.keySet().iterator().next());
        }
        return old == null || old != value;
    }

    // ---------------------------------------------------------------------------------------------
    // Avis de retrait gardés pour un auteur absent
    // ---------------------------------------------------------------------------------------------

    /** Garde un avis de retrait pour cet auteur, qui le lira à sa connexion. */
    public void addRemovalNotice(UUID author) {
        int n = removalNotices.getOrDefault(author, 0);
        if (n >= HARD_MAX_NOTICES) {
            return;
        }
        removalNotices.remove(author);
        removalNotices.put(author, n + 1);
        while (removalNotices.size() > HARD_MAX_PLAYERS) {
            removalNotices.remove(removalNotices.keySet().iterator().next());
        }
        setDirty();
    }

    public int pendingRemovalNotices(UUID author) {
        return removalNotices.getOrDefault(author, 0);
    }

    /** Remet les avis gardés pour cet auteur (et les oublie) : leur nombre. */
    public int takeRemovalNotices(UUID author) {
        Integer n = removalNotices.remove(author);
        if (n == null) {
            return 0;
        }
        setDirty();
        return n;
    }

    // ---------------------------------------------------------------------------------------------
    // Publications officielles du jour
    // ---------------------------------------------------------------------------------------------

    /** Publications officielles faites ce jour (numéro de jour d'{@link EchoRules#dayOf}) ; zéro un autre jour. */
    public int officialToday(long day) {
        return day == officialDay ? officialCount : 0;
    }

    /** Compte une publication officielle de plus ce jour (le compte d'un autre jour repart de zéro). */
    public void noteOfficial(long day) {
        if (day != officialDay) {
            officialDay = day;
            officialCount = 0;
        }
        officialCount++;
        setDirty();
    }

    @Override
    public String toString() {
        return "EchoBook[" + posts.size() + " publications]";
    }

    // ---------------------------------------------------------------------------------------------
    // Disque
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (EchoPost p : posts.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", p.id());
            t.putUUID("author", p.author());
            t.putString("authorName", p.authorName());
            t.putBoolean("official", p.official());
            t.putString("text", p.text());
            if (p.photo() != null) {
                t.putUUID("photo", p.photo());
            }
            t.putBoolean("thumb", p.hasThumb());
            t.putLong("at", p.at());
            t.putBoolean("removed", p.removed());
            ListTag mentions = new ListTag();
            for (UUID m : p.mentions()) {
                mentions.add(NbtUtils.createUUID(m));
            }
            t.put("mentions", mentions);
            Set<UUID> liked = likes.get(p.id());
            if (liked != null && !liked.isEmpty()) {
                ListTag l = new ListTag();
                for (UUID who : liked) {
                    l.add(NbtUtils.createUUID(who));
                }
                t.put("likes", l);
            }
            list.add(t);
        }
        tag.put("posts", list);
        tag.put("suspensions", longMap(suspensions));
        tag.put("mentionsSeen", longMap(mentionsSeen));
        tag.put("mentionsNoticed", longMap(mentionsNoticed));
        ListTag notices = new ListTag();
        for (Map.Entry<UUID, Integer> e : removalNotices.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("player", e.getKey());
            t.putInt("count", e.getValue());
            notices.add(t);
        }
        tag.put("removalNotices", notices);
        tag.putLong("officialDay", officialDay);
        tag.putInt("officialCount", officialCount);
        return tag;
    }

    private static ListTag longMap(Map<UUID, Long> map) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Long> e : map.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("player", e.getKey());
            t.putLong("value", e.getValue());
            list.add(t);
        }
        return list;
    }

    private static void readLongMap(CompoundTag tag, String key, Map<UUID, Long> into) {
        if (!tag.contains(key, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && into.size() < HARD_MAX_PLAYERS; i++) {
            CompoundTag t = list.getCompound(i);
            if (t.hasUUID("player") && t.contains("value", Tag.TAG_LONG)) {
                into.put(t.getUUID("player"), t.getLong("value"));
            }
        }
    }

    /** Un identifiant lu d'un tableau de quatre entiers ; tout autre contenu est sauté. */
    private static void uuidOf(Tag tag, java.util.Collection<UUID> into) {
        if (tag instanceof net.minecraft.nbt.IntArrayTag array && array.size() == 4) {
            into.add(NbtUtils.loadUUID(tag));
        }
    }

    /** Relit le livre ; une entrée illisible est sautée, les bornes sont ramenées à leur plafond. */
    public static EchoBook load(CompoundTag tag) {
        EchoBook book = new EchoBook();
        if (tag.contains("posts", Tag.TAG_LIST)) {
            ListTag list = tag.getList("posts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size() && book.posts.size() < HARD_MAX_POSTS; i++) {
                CompoundTag t = list.getCompound(i);
                if (!t.hasUUID("id") || !t.hasUUID("author")) {
                    continue;
                }
                String text = t.getString("text");
                if (text.length() > HARD_MAX_TEXT) {
                    text = text.substring(0, HARD_MAX_TEXT);
                }
                List<UUID> mentions = new ArrayList<>();
                ListTag m = t.getList("mentions", Tag.TAG_INT_ARRAY);
                for (int j = 0; j < m.size() && mentions.size() < HARD_MAX_MENTIONS; j++) {
                    uuidOf(m.get(j), mentions);
                }
                EchoPost post = new EchoPost(t.getUUID("id"), t.getUUID("author"), t.getString("authorName"),
                        t.getBoolean("official"), text, t.hasUUID("photo") ? t.getUUID("photo") : null,
                        t.getBoolean("thumb"), t.getLong("at"), mentions, t.getBoolean("removed"));
                book.posts.put(post.id(), post);
                if (t.contains("likes", Tag.TAG_LIST)) {
                    ListTag l = t.getList("likes", Tag.TAG_INT_ARRAY);
                    Set<UUID> who = new LinkedHashSet<>();
                    for (int j = 0; j < l.size() && who.size() < HARD_MAX_LIKES; j++) {
                        uuidOf(l.get(j), who);
                    }
                    if (!who.isEmpty()) {
                        book.likes.put(post.id(), who);
                    }
                }
            }
        }
        readLongMap(tag, "suspensions", book.suspensions);
        readLongMap(tag, "mentionsSeen", book.mentionsSeen);
        readLongMap(tag, "mentionsNoticed", book.mentionsNoticed);
        if (tag.contains("removalNotices", Tag.TAG_LIST)) {
            ListTag notices = tag.getList("removalNotices", Tag.TAG_COMPOUND);
            for (int i = 0; i < notices.size() && book.removalNotices.size() < HARD_MAX_PLAYERS; i++) {
                CompoundTag t = notices.getCompound(i);
                int count = Math.min(HARD_MAX_NOTICES, t.getInt("count"));
                if (t.hasUUID("player") && count > 0) {
                    book.removalNotices.put(t.getUUID("player"), count);
                }
            }
        }
        book.officialDay = tag.contains("officialDay", Tag.TAG_LONG) ? tag.getLong("officialDay") : Long.MIN_VALUE;
        book.officialCount = Math.max(0, tag.getInt("officialCount"));
        return book;
    }
}
