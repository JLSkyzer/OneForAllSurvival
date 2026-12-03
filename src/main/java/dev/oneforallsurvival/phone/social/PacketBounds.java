package dev.oneforallsurvival.phone.social;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Les bornes des paquets du lot T5 (tâche 8) : couper à la construction (jamais un envoi que la lecture refuse),
 * refuser à la lecture ce qui dépasse.
 */
public final class PacketBounds {

    private PacketBounds() {}

    /** {@code text} coupé à {@code max} unités UTF-16, sans couper un caractère en deux ; nul se lit vide. */
    public static String cut(@Nullable String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, cutAt(text, 0, max));
    }

    /** La fin d'un morceau de {@code max} unités au plus à partir de {@code from}, sans couper un caractère en deux. */
    public static int cutAt(String text, int from, int max) {
        int end = Math.min(text.length(), from + max);
        if (end < text.length() && end - 1 > from && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return end;
    }

    /** La liste coupée à {@code max} éléments (copie non modifiable) ; nulle se lit vide. */
    public static <E> List<E> first(@Nullable List<E> list, int max) {
        return list == null ? List.of() : List.copyOf(list.subList(0, Math.min(list.size(), max)));
    }

    public static <E> E pick(E[] values, int ordinal, String what) {
        if (ordinal < 0 || ordinal >= values.length) {
            throw new DecoderException(what + " inconnu : " + ordinal);
        }
        return values[ordinal];
    }

    public static void writeId(FriendlyByteBuf buf, @Nullable UUID id) {
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeUUID(id);
        }
    }

    @Nullable
    public static UUID readId(FriendlyByteBuf buf) {
        return buf.readBoolean() ? buf.readUUID() : null;
    }

    public static <E> void writeList(FriendlyByteBuf buf, List<E> list, BiConsumer<FriendlyByteBuf, E> each) {
        buf.writeVarInt(list.size());
        for (E e : list) {
            each.accept(buf, e);
        }
    }

    /** Une liste de {@code max} éléments au plus : un compte hors bornes est refusé avant de rien lire. */
    public static <E> List<E> readList(FriendlyByteBuf buf, int max, Function<FriendlyByteBuf, E> each) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) {
            throw new DecoderException("liste : " + n + " (au plus " + max + ")");
        }
        List<E> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(each.apply(buf));
        }
        return out;
    }
}
