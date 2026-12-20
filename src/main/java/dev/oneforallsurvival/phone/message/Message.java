package dev.oneforallsurvival.phone.message;

import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Un message d'une conversation, vu de la carte qui le garde.
 *
 * @param id le même chez l'expéditeur et chez le destinataire
 * @param dir envoyé ou reçu
 * @param text le texte, déjà nettoyé ({@link MessageRules#cleanText})
 * @param atMillis instant d'envoi ({@code EconomyClock.now()}) ; jamais négatif
 * @param status parti, ou non distribué (seulement chez l'expéditeur, et renvoyable)
 * @param photo l'identifiant de la photo que le message porte (lot T4, tâche 7), nul pour un message sans photo ; le
 *     texte peut alors être vide (une photo seule) ; l'image se demande à part, sous contrôle de droit
 * @param extra une position, un vocal ou un contact (bouton « + ») ; nul sinon ; le texte est alors vide
 */
public record Message(UUID id, Direction dir, String text, long atMillis, Status status, @Nullable UUID photo,
        @Nullable Extra extra) {

    /** Un message sans extra (photo ou texte). */
    public Message(UUID id, Direction dir, String text, long atMillis, Status status, @Nullable UUID photo) {
        this(id, dir, text, atMillis, status, photo, null);
    }

    /** Le sens d'un message, vu de la carte qui le garde. */
    public enum Direction { OUT, IN }

    /** Ce qu'est devenu un message : parti, ou resté chez l'expéditeur faute de trajet. */
    public enum Status { SENT, UNDELIVERED }

    /** Un message sans photo (tout ce qui précède le lot T4). */
    public Message(UUID id, Direction dir, String text, long atMillis, Status status) {
        this(id, dir, text, atMillis, status, null);
    }

    public Message {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(dir, "dir");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(status, "status");
        atMillis = Math.max(0L, atMillis);
    }

    /** Ni le texte ni l'identifiant de la photo ne sortent dans un journal : leur présence et la taille du texte. */
    @Override
    public String toString() {
        return "Message[" + dir + ", " + status + ", " + text.length() + " car." + (photo != null ? ", photo" : "")
                + (extra != null ? ", " + extra.kind() : "") + "]";
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("dir", dir.name());
        tag.putString("text", text);
        tag.putLong("at", atMillis);
        tag.putString("status", status.name());
        if (photo != null) {
            tag.putUUID("photo", photo);
        }
        if (extra != null) {
            tag.put("extra", extra.save());
        }
        return tag;
    }

    /**
     * Relit un message ; nul si la ligne est illisible : identifiant, date, sens ou état absent ou d'un autre type,
     * texte qui ne passe plus tel quel {@link MessageRules#cleanText} (vide compris, sauf avec une photo : alors
     * {@link MessageRules#cleanCaption}), ou photo présente mais qui n'est pas un UUID. Un ancien message, sans photo,
     * se relit comme avant.
     */
    @Nullable
    static Message load(CompoundTag tag) {
        if (!tag.hasUUID("id") || !tag.contains("at", Tag.TAG_ANY_NUMERIC) || !tag.contains("text", Tag.TAG_STRING)) {
            return null;
        }
        Direction dir;
        Status status;
        try {
            dir = Direction.valueOf(tag.getString("dir"));
            status = Status.valueOf(tag.getString("status"));
        } catch (IllegalArgumentException e) {
            return null;
        }
        UUID photo = null;
        if (tag.contains("photo")) {
            if (!tag.hasUUID("photo")) {
                return null;
            }
            photo = tag.getUUID("photo");
        }
        Extra extra = null;
        if (tag.contains("extra")) {
            extra = tag.contains("extra", Tag.TAG_COMPOUND) ? Extra.load(tag.getCompound("extra")) : null;
            if (extra == null || photo != null) {
                return null;
            }
        }
        String raw = tag.getString("text");
        var clean = photo == null && extra == null ? MessageRules.cleanText(raw) : MessageRules.cleanCaption(raw);
        if (clean.filter(raw::equals).isEmpty()) {
            return null;
        }
        return new Message(tag.getUUID("id"), dir, raw, tag.getLong("at"), status, photo, extra);
    }
}
