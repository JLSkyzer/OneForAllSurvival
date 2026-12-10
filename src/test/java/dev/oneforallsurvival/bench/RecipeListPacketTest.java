package dev.oneforallsurvival.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Chaque fragment de catalogue porte son métier. Les recettes elles-mêmes demandent les registres du jeu : leur
 * aller-retour est éprouvé en GameTest.
 */
class RecipeListPacketTest {

    @Test
    void leMetierVoyageAvecChaqueFragment() {
        for (BenchKind kind : BenchKind.values()) {
            List<RecipeListPacket> fragments = RecipeListPacket.fragments(7, kind, List.of());
            assertEquals(1, fragments.size(), "un catalogue vide s'envoie aussi");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            fragments.get(0).encode(buf);
            RecipeListPacket relu = RecipeListPacket.decode(buf);
            assertEquals(kind, relu.kind());
            assertEquals(7, relu.generation());
            assertEquals(1, relu.parts());
            assertEquals(0, buf.readableBytes());
        }
    }
}
