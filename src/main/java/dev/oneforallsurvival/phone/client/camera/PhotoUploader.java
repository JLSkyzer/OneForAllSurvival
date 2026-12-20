package dev.oneforallsurvival.phone.client.camera;

import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.util.ArrayList;
import java.util.List;

/**
 * Le découpage d'une photo en paquets (lot T4, tâche 5), règle pure : {@code BEGIN} (taille, nombre de morceaux, selfie),
 * les morceaux de {@value PhotoRules#CHUNK_BYTES} octets dans l'ordre (le dernier est le reste), puis {@code END}. Aucune
 * image n'est écrite nulle part ; l'envoi lui-même est fait par {@code CameraClient} sur le fil principal.
 */
public final class PhotoUploader {

    private PhotoUploader() {}

    /** Les paquets d'un envoi complet ; vide si l'image est vide ou trop grosse pour le protocole. */
    public static List<PhoneMediaUploadPacket> packets(int session, int upload, byte[] jpeg, boolean selfie) {
        return packets(session, upload, jpeg, selfie, false);
    }

    /** Comme ci-dessus ; {@code video} : le contenu est une vidéo ({@code VideoContainer}), jugée aux plafonds des vidéos. */
    public static List<PhoneMediaUploadPacket> packets(int session, int upload, byte[] jpeg, boolean selfie,
            boolean video) {
        if (jpeg == null || jpeg.length == 0 || jpeg.length > PhoneMediaUploadPacket.MAX_BYTES) {
            return List.of();
        }
        int total = (jpeg.length + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES;
        if (total > PhoneMediaUploadPacket.MAX_TOTAL) {
            return List.of();
        }
        List<PhoneMediaUploadPacket> out = new ArrayList<>(total + 2);
        out.add(PhoneMediaUploadPacket.begin(session, upload, jpeg.length, selfie, video));
        for (int i = 0; i < total; i++) {
            int from = i * PhotoRules.CHUNK_BYTES;
            int to = Math.min(jpeg.length, from + PhotoRules.CHUNK_BYTES);
            byte[] part = new byte[to - from];
            System.arraycopy(jpeg, from, part, 0, part.length);
            out.add(PhoneMediaUploadPacket.chunk(session, upload, i, total, part));
        }
        out.add(PhoneMediaUploadPacket.end(session, upload));
        return out;
    }
}
