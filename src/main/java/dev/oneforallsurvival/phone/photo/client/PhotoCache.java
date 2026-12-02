package dev.oneforallsurvival.phone.photo.client;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Le cache des images du client (lot T4, tâche 4) : en mémoire seulement, jamais sur le disque, borné en octets, la
 * moins récemment lue part la première. Oublié à la déconnexion et photo par photo quand le serveur la retire. Une
 * image plus grosse que tout le cache n'y entre pas. Fil du client seulement.
 */
public final class PhotoCache {

    /** La borne du jeu : 64 Mio (photos à la résolution de l'écran). */
    public static final long DEFAULT_MAX_BYTES = 64L * 1024 * 1024;

    private final long maxBytes;
    private final LinkedHashMap<UUID, byte[]> images = new LinkedHashMap<>(16, 0.75f, true);
    private long bytes;

    public PhotoCache() {
        this(DEFAULT_MAX_BYTES);
    }

    public PhotoCache(long maxBytes) {
        this.maxBytes = Math.max(0L, maxBytes);
    }

    /** Range une image (elle remplace la précédente de même identifiant) ; faux si elle dépasse tout le cache. */
    public boolean put(UUID photo, byte[] image) {
        forget(photo);
        if (image == null || image.length == 0 || image.length > maxBytes) {
            return false;
        }
        images.put(photo, image);
        bytes += image.length;
        Iterator<Map.Entry<UUID, byte[]>> oldest = images.entrySet().iterator();
        while (bytes > maxBytes && oldest.hasNext()) {
            Map.Entry<UUID, byte[]> e = oldest.next();
            bytes -= e.getValue().length;
            oldest.remove();
        }
        return true;
    }

    /** L'image si elle est là (et la voilà la plus récemment lue), sinon nul. */
    @Nullable
    public byte[] get(UUID photo) {
        return images.get(photo);
    }

    public boolean contains(UUID photo) {
        return images.containsKey(photo);
    }

    /** Oublie cette image (retrait par l'équipe). */
    public void forget(UUID photo) {
        byte[] old = images.remove(photo);
        if (old != null) {
            bytes -= old.length;
        }
    }

    /** Oublie tout (déconnexion). */
    public void clear() {
        images.clear();
        bytes = 0L;
    }

    public long bytes() {
        return bytes;
    }

    public int size() {
        return images.size();
    }
}
