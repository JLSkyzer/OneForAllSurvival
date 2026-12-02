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
 * les lisent. Fil principal du client seulement.
 *
 * <p>Tâche 6 : le client note les images qu'il a demandées ({@link #requested}) : une image qui arrive sans avoir été
 * demandée est celle que {@code /phone photos voir} envoie à l'équipe ({@link Event#IMAGE_PUSHED}).
 */
public final class PhotoClient {

    /** Ce que le dernier paquet a changé, pour que l'écran sache quoi remettre à jour. */
    public enum Event {
        NONE,
        /** Une issue d'envoi est arrivée ({@link #lastOutcome}). */
        OUTCOME,
        GALLERY,
        /** Un morceau de plus d'une image en route, pas la fin. */
        PART,
        /** Une image demandée est entière dans le cache. */
        IMAGE_REQUESTED,
        /** Une image que personne n'a demandée est entière (envoyée par la commande de l'équipe). */
        IMAGE_PUSHED,
        MISSING,
        REMOVED
    }

    /** Images en cours de réception au plus (le serveur n'en sert qu'une à la fois par joueur). */
    private static final int MAX_DOWNLOADS = 4;
    /** Photos dites introuvables ou retirées retenues au plus. */
    private static final int MAX_REMEMBERED = 256;
    /** Demandes en attente retenues au plus. */
    private static final int MAX_REQUESTED = 64;

    @Nullable
    private static PhoneMediaStatePacket lastOutcome;
    private static List<PhotoRef> gallery = List.of();
    private static final PhotoCache CACHE = new PhotoCache();
    private static final Map<UUID, PhotoDownload> DOWNLOADS = new HashMap<>();
    private static final Set<UUID> MISSING = new LinkedHashSet<>();
    private static final Set<UUID> REMOVED = new LinkedHashSet<>();
    private static final Set<UUID> REQUESTED = new LinkedHashSet<>();
    @Nullable
    private static UUID lastReady;
    /** Faux tant que le serveur n'a pas envoyé la galerie de cette session (la liste vide n'est pas « chargée »). */
    private static boolean galleryLoaded;

    private PhotoClient() {}

    /** Un état reçu du serveur, sur le fil principal du client. */
    public static Event accept(PhoneMediaStatePacket media) {
        switch (media.kind()) {
            case OUTCOME -> {
                lastOutcome = media;
                return Event.OUTCOME;
            }
            case GALLERY -> {
                gallery = media.photos();
                galleryLoaded = true;
                return Event.GALLERY;
            }
            case PART -> {
                return part(media);
            }
            case REMOVED -> {
                CACHE.forget(media.photo());
                DOWNLOADS.remove(media.photo());
                REQUESTED.remove(media.photo());
                gallery = gallery.stream().filter(ref -> !ref.id().equals(media.photo())).toList();
                remember(REMOVED, media.photo());
                return Event.REMOVED;
            }
            case MISSING -> {
                DOWNLOADS.remove(media.photo());
                REQUESTED.remove(media.photo());
                remember(MISSING, media.photo());
                return Event.MISSING;
            }
        }
        return Event.NONE;
    }

    private static Event part(PhoneMediaStatePacket media) {
        UUID photo = media.photo();
        PhotoDownload download = DOWNLOADS.get(photo);
        if (download == null) {
            if (media.index() != 0 || DOWNLOADS.size() >= MAX_DOWNLOADS) {
                return Event.NONE;
            }
            download = new PhotoDownload();
            DOWNLOADS.put(photo, download);
        }
        PhotoDownload.Result result = download.accept(media.index(), media.total(), media.data());
        if (result == PhotoDownload.Result.DONE) {
            DOWNLOADS.remove(photo);
            boolean asked = REQUESTED.remove(photo);
            if (!REMOVED.contains(photo)) {
                byte[] image = download.image();
                if (image != null && CACHE.put(photo, image)) {
                    MISSING.remove(photo);
                    lastReady = photo;
                    return asked ? Event.IMAGE_REQUESTED : Event.IMAGE_PUSHED;
                }
            }
            return Event.NONE;
        } else if (result == PhotoDownload.Result.BAD) {
            DOWNLOADS.remove(photo);
            REQUESTED.remove(photo);
            return Event.NONE;
        }
        return Event.PART;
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

    /**
     * Note que cette image vient d'être demandée au serveur : son arrivée n'est pas un envoi de l'équipe. Faux si elle
     * est déjà là (rien à demander).
     */
    public static boolean request(UUID photo) {
        if (CACHE.contains(photo)) {
            return false;
        }
        REQUESTED.remove(photo);
        REQUESTED.add(photo);
        if (REQUESTED.size() > MAX_REQUESTED) {
            var oldest = REQUESTED.iterator();
            oldest.next();
            oldest.remove();
        }
        // Une photo redemandée n'est plus « introuvable » : le serveur dira ce qu'il en est.
        MISSING.remove(photo);
        return true;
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

    /** Le serveur a-t-il envoyé la galerie depuis l'ouverture de cette session ? */
    public static boolean galleryLoaded() {
        return galleryLoaded;
    }

    /** Une nouvelle session de téléphone : la galerie d'avant n'est plus celle-ci. */
    public static void newSession() {
        gallery = List.of();
        galleryLoaded = false;
        REQUESTED.clear();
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
        galleryLoaded = false;
        CACHE.clear();
        DOWNLOADS.clear();
        MISSING.clear();
        REMOVED.clear();
        REQUESTED.clear();
        lastReady = null;
    }
}
