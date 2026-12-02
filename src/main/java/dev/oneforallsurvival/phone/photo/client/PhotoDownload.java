package dev.oneforallsurvival.phone.photo.client;

import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.io.ByteArrayOutputStream;
import javax.annotation.Nullable;

/**
 * Le réassemblage d'une image reçue du serveur par morceaux (lot T4, tâche 4) : règle pure. Les morceaux arrivent dans
 * l'ordre ; un morceau hors ordre, un nombre de morceaux qui change ou un total qui dépasse la borne rejette l'image
 * entière (rien n'est gardé). Fil du client seulement.
 */
public final class PhotoDownload {

    public enum Result { MORE, DONE, BAD }

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private int total = -1;
    private int next;
    private boolean bad;

    /** Reçoit le morceau de rang {@code index} parmi {@code total}. */
    public Result accept(int index, int total, byte[] data) {
        if (bad) {
            return Result.BAD;
        }
        if (total <= 0 || total > PhoneMediaUploadPacket.MAX_TOTAL || index != next
                || (this.total >= 0 && total != this.total) || data == null || data.length == 0
                || data.length > PhotoRules.CHUNK_BYTES
                // Tous les morceaux sauf le dernier ont la taille pleine.
                || (index < total - 1 && data.length != PhotoRules.CHUNK_BYTES)
                || bytes.size() + data.length > (long) total * PhotoRules.CHUNK_BYTES) {
            bad = true;
            return Result.BAD;
        }
        this.total = total;
        bytes.write(data, 0, data.length);
        next++;
        return next == total ? Result.DONE : Result.MORE;
    }

    /** L'image entière, ou nul tant qu'elle n'est pas finie. */
    @Nullable
    public byte[] image() {
        return total >= 0 && next == total && !bad ? bytes.toByteArray() : null;
    }

    public int received() {
        return next;
    }
}
