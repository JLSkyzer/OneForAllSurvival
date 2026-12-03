package dev.oneforallsurvival.phone.apps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le livre des petites annonces (lot T5, tâche 7), dans l'ordre où elles sont nées (la liste se lit à l'envers).
 * Données du monde principal. Les plafonds réglables sont à l'appelant ({@link AdsService}) ; ici, des bornes dures de
 * lecture. Une entrée illisible est sautée, jamais d'exception. Aucun texte, nom, numéro ni identifiant d'auteur dans
 * un {@code toString}. Fil du serveur seulement.
 */
public final class AdsBook extends SavedData {

    public static final String KEY = "oneforallsurvival_ads";

    public static final int MAX_TITLE = 40;
    public static final int MAX_TEXT = 280;
    /** Le prix est un texte libre et facultatif (« 3 pains », « à débattre »). */
    public static final int MAX_PRICE = 24;
    static final int MAX_NAME = 64;
    /** Borne dure (le plafond réglable {@code adsMax} va jusqu'à 100 000) ; au-delà, la plus ancienne tombe. */
    static final int HARD_MAX = 100_000;

    private static final long DAY = 86_400_000L;
    private static final Pattern NUMBER = Pattern.compile("0[0-9]{9}");

    /**
     * Une annonce.
     *
     * @param author le compte : le joueur
     * @param number le numéro de la carte jointe par l'auteur (dix chiffres), vide s'il ne l'a pas joint
     * @param at l'instant de la publication ({@code EconomyClock.now()})
     */
    public record Ad(UUID id, UUID author, String authorName, String title, String text, String price, String number,
            long at) {

        public Ad {
            authorName = cut(authorName, MAX_NAME);
            title = cut(title, MAX_TITLE);
            text = cut(text, MAX_TEXT);
            price = cut(price, MAX_PRICE);
            number = number != null && NUMBER.matcher(number).matches() ? number : "";
            at = Math.max(0L, at);
        }

        public boolean hasNumber() {
            return !number.isEmpty();
        }

        /** Un identifiant tronqué et des tailles seulement. */
        @Override
        public String toString() {
            return "Ad[" + id.toString().substring(0, 8) + ", titre " + title.length() + ", texte " + text.length()
                    + "]";
        }
    }

    private final Map<UUID, Ad> ads = new LinkedHashMap<>();

    public static AdsBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(AdsBook::load, AdsBook::new, KEY);
    }

    public int size() {
        return ads.size();
    }

    public Optional<Ad> get(UUID id) {
        return Optional.ofNullable(ads.get(id));
    }

    /** Les annonces de ce joueur gardées au livre (balayer d'abord pour ne compter que les actives). */
    public int countOf(UUID author) {
        int n = 0;
        for (Ad ad : ads.values()) {
            if (ad.author().equals(author)) {
                n++;
            }
        }
        return n;
    }

    public void add(Ad ad) {
        ads.remove(ad.id());
        ads.put(ad.id(), ad);
        while (ads.size() > HARD_MAX) {
            ads.remove(ads.keySet().iterator().next());
        }
        setDirty();
    }

    public Optional<Ad> remove(UUID id) {
        Ad gone = ads.remove(id);
        if (gone != null) {
            setDirty();
        }
        return Optional.ofNullable(gone);
    }

    /**
     * Les annonces qui passent {@code filter}, la plus récente d'abord, {@code max} au plus, après l'annonce
     * {@code after} (nul : depuis la plus récente). Un curseur inconnu (annonce partie entre-temps) ne rend rien.
     */
    public List<Ad> page(Predicate<Ad> filter, @Nullable UUID after, int max) {
        List<Ad> out = new ArrayList<>();
        if (max <= 0 || (after != null && !ads.containsKey(after))) {
            return out;
        }
        List<Ad> all = new ArrayList<>(ads.values());
        Collections.reverse(all);
        boolean started = after == null;
        for (Ad ad : all) {
            if (out.size() >= max) {
                break;
            }
            if (!started) {
                started = ad.id().equals(after);
            } else if (filter.test(ad)) {
                out.add(ad);
            }
        }
        return out;
    }

    /**
     * Efface les annonces de {@code keepDays} jours ou plus. Une date dans le futur (horloge qui a reculé) est d'abord
     * ramenée à {@code now} : une annonce ne vit jamais plus de {@code keepDays} jours après la correction. Rend le
     * nombre d'annonces effacées.
     */
    public int sweep(long now, int keepDays) {
        long keep = Math.max(1, keepDays) * DAY;
        int removed = 0;
        boolean changed = false;
        for (Iterator<Map.Entry<UUID, Ad>> it = ads.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, Ad> entry = it.next();
            Ad ad = entry.getValue();
            if (ad.at() > now) {
                ad = new Ad(ad.id(), ad.author(), ad.authorName(), ad.title(), ad.text(), ad.price(), ad.number(), now);
                entry.setValue(ad);
                changed = true;
            }
            if (now - ad.at() >= keep) {
                it.remove();
                removed++;
            }
        }
        if (changed || removed > 0) {
            setDirty();
        }
        return removed;
    }

    @Override
    public String toString() {
        return "AdsBook[" + ads.size() + " annonces]";
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Ad ad : ads.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", ad.id());
            t.putUUID("author", ad.author());
            t.putString("authorName", ad.authorName());
            t.putString("title", ad.title());
            t.putString("text", ad.text());
            t.putString("price", ad.price());
            t.putString("number", ad.number());
            t.putLong("at", ad.at());
            list.add(t);
        }
        tag.put("ads", list);
        return tag;
    }

    public static AdsBook load(CompoundTag tag) {
        AdsBook book = new AdsBook();
        if (!tag.contains("ads", Tag.TAG_LIST)) {
            return book;
        }
        ListTag list = tag.getList("ads", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && book.ads.size() < HARD_MAX; i++) {
            CompoundTag t = list.getCompound(i);
            if (!t.hasUUID("id") || !t.hasUUID("author") || t.getString("title").isEmpty()) {
                continue;
            }
            Ad ad = new Ad(t.getUUID("id"), t.getUUID("author"), t.getString("authorName"), t.getString("title"),
                    t.getString("text"), t.getString("price"), t.getString("number"), t.getLong("at"));
            book.ads.put(ad.id(), ad);
        }
        return book;
    }

    /** Au plus {@code max} unités, sans couper une paire de substitution ; jamais nul. */
    static String cut(@Nullable String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.length() <= max) {
            return text;
        }
        int end = max > 0 && Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max;
        return text.substring(0, end);
    }
}
