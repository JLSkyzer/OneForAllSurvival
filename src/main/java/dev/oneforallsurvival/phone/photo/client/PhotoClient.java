package dev.oneforallsurvival.phone.photo.client;

import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Ce que le client sait des photos (lot T4), en mémoire seulement, oublié à la déconnexion : aucune image n'est jamais
 * écrite sur le disque du client. Garde la dernière issue d'envoi, la galerie du téléphone ouvert, les images reçues
 * ({@link PhotoCache}, bornées) et celles que le serveur a dites introuvables ou retirées. Les écrans (page, repli)
 * viendront les lire aux tâches 5 et 6. Fil principal du client seulement.
 */
public final class PhotoClient {

    /** Images en cours de réception au plus (le serveur n'en sert qu'une à la fois par joueur). */
    private static final int MAX_DOWNLOADS = 4;
    /** Photos dites introuvables ou retirées retenues au plus. */
    private static final int MAX_REMEMBERED = 256;

    @Nullable
    private static PhoneMediaStatePacket lastOutcome;
    private static List<PhotoRef> gallery = List.of();
    private static final PhotoCache CACHE = new PhotoCache();
    private static final Map<UUID, PhotoDownload> DOWNLOADS = new HashMap<>();
    private static final Set<UUID> MISSING = new LinkedHashSet<>();
    private static final Set<UUID> REMOVED = new LinkedHashSet<>();
    @Nullable
    private static UUID lastReady;

    private PhotoClient() {}

    /** Un état reçu du serveur, sur le fil principal du client. */
    public static void accept(PhoneMediaStatePacket media) {
        switch (media.kind()) {
            case OUTCOME -> lastOutcome = media;
            case GALLERY -> gallery = media.photos();
            case PART -> part(media);
            case REMOVED -> {
                CACHE.forget(media.photo());
                DOWNLOADS.remove(media.photo());
                gallery = gallery.stream().filter(ref -> !ref.id().equals(media.photo())).toList();
                remember(REMOVED, media.photo());
            }
            case MISSING -> {
                DOWNLOADS.remove(media.photo());
                remember(MISSING, media.photo());
            }
        }
    }

    private static void part(PhoneMediaStatePacket media) {
        UUID photo = media.photo();
        PhotoDownload download = DOWNLOADS.get(photo);
        if (download == null) {
            if (media.index() != 0 || DOWNLOADS.size() >= MAX_DOWNLOADS) {
                return;
            }
            download = new PhotoDownload();
            DOWNLOADS.put(photo, download);
        }
        PhotoDownload.Result result = download.accept(media.index(), media.total(), media.data());
        if (result == PhotoDownload.Result.DONE) {
            DOWNLOADS.remove(photo);
            if (!REMOVED.contains(photo)) {
                byte[] image = download.image();
                if (image != null && CACHE.put(photo, image)) {
                    MISSING.remove(photo);
                    lastReady = photo;
                }
            }
        } else if (result == PhotoDownload.Result.BAD) {
            DOWNLOADS.remove(photo);
        }
    }

    private static void remember(Set<UUID> set, UUID photo) {
        set.remove(photo);
        set.add(photo);
        if (set.size() > MAX_REMEMBERED) {
            var oldest = set.iterator();
            oldest.next();
            oldest.remove();
        }
    }

    /** La dernière issue d'envoi reçue ({@code null} avant le premier envoi). */
    @Nullable
    public static PhoneMediaStatePacket lastOutcome() {
        return lastOutcome;
    }

    /** La galerie du téléphone ouvert, la plus récente en tête. */
    public static List<PhotoRef> gallery() {
        return gallery;
    }

    /** L'image reçue de cette photo, ou nul. */
    @Nullable
    public static byte[] image(UUID photo) {
        return CACHE.get(photo);
    }

    /** Le serveur a-t-il dit cette image introuvable ? */
    public static boolean missing(UUID photo) {
        return MISSING.contains(photo);
    }

    /** Le serveur a-t-il dit cette photo retirée par l'équipe ? */
    public static boolean removed(UUID photo) {
        return REMOVED.contains(photo);
    }

    /** La dernière image reçue en entier, ou nul. */
    @Nullable
    public static UUID lastReady() {
        return lastReady;
    }

    public static PhotoCache cache() {
        return CACHE;
    }

    /** Oublie tout (déconnexion). */
    public static void reset() {
        lastOutcome = null;
        gallery = List.of();
        CACHE.clear();
        DOWNLOADS.clear();
        MISSING.clear();
        REMOVED.clear();
        lastReady = null;
    }
}
