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
 */
public record Message(UUID id, Direction dir, String text, long atMillis, Status status) {

    /** Le sens d'un message, vu de la carte qui le garde. */
    public enum Direction { OUT, IN }

    /** Ce qu'est devenu un message : parti, ou resté chez l'expéditeur faute de trajet. */
    public enum Status { SENT, UNDELIVERED }

    public Message {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(dir, "dir");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(status, "status");
        atMillis = Math.max(0L, atMillis);
    }

    /** Le texte d'un message ne sort jamais dans un journal. */
    @Override
    public String toString() {
        return "Message[" + dir + ", " + status + ", " + text.length() + " car.]";
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("dir", dir.name());
        tag.putString("text", text);
        tag.putLong("at", atMillis);
        tag.putString("status", status.name());
        return tag;
    }

    /**
     * Relit un message ; nul si la ligne est illisible : identifiant, date, sens ou état absent ou d'un autre type,
     * texte vide ou qui ne passe plus {@link MessageRules#cleanText} tel quel.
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
        String raw = tag.getString("text");
        if (MessageRules.cleanText(raw).filter(raw::equals).isEmpty()) {
            return null;
        }
        return new Message(tag.getUUID("id"), dir, raw, tag.getLong("at"), status);
    }
}
