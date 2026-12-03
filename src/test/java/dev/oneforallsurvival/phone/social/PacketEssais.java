package dev.oneforallsurvival.phone.social;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

/** Aides des essais de paquets : aller-retour et taille écrite. */
public final class PacketEssais {

    private PacketEssais() {}

    public static <P> P allerRetour(P packet, BiConsumer<P, FriendlyByteBuf> ecrire, Function<FriendlyByteBuf, P> lire) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ecrire.accept(packet, buf);
            P out = lire.apply(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    public static <P> int octets(P packet, BiConsumer<P, FriendlyByteBuf> ecrire) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ecrire.accept(packet, buf);
            return buf.readableBytes();
        } finally {
            buf.release();
        }
    }
}
