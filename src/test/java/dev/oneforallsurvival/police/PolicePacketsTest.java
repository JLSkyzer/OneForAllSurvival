package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.police.cell.CellActionPacket;
import dev.oneforallsurvival.police.cell.CellOpenPacket;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class PolicePacketsTest {

    private static <T> T retour(T packet, BiConsumer<T, FriendlyByteBuf> encode, Function<FriendlyByteBuf, T> decode) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        encode.accept(packet, buf);
        T lu = decode.apply(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return lu;
    }

    @Test
    void lesQuatrePaquetsFontLAllerRetour() {
        FineOpenPacket open = new FineOpenPacket(12, "Maelle",
                List.of(new FineOpenPacket.Motif("vol", "Vol à l'étalage", 500L)), 1000L);
        assertEquals(open, retour(open, FineOpenPacket::encode, FineOpenPacket::decode));
        FineIssuePacket issue = new FineIssuePacket(12, "", "Tags sur la mairie", 250L);
        assertEquals(issue, retour(issue, FineIssuePacket::encode, FineIssuePacket::decode));
        CellOpenPacket cell = new CellOpenPacket(new BlockPos(-3, 64, 9),
                List.of(new CellOpenPacket.Person(4, "Inconnu masqué", 0)),
                List.of(new CellOpenPacket.Person(7, "Robin", 12)), 30);
        assertEquals(cell, retour(cell, CellOpenPacket::encode, CellOpenPacket::decode));
        CellActionPacket action = new CellActionPacket(new BlockPos(-3, 64, 9), CellActionPacket.Action.RELEASE, 7, 0);
        assertEquals(action, retour(action, CellActionPacket::encode, CellActionPacket::decode));
    }

    @Test
    void ilsSontBornesALaConstructionEtALaLecture() {
        List<FineOpenPacket.Motif> trop = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            trop.add(new FineOpenPacket.Motif("m" + i, "x".repeat(80), i));
        }
        FineOpenPacket open = new FineOpenPacket(1, "n".repeat(90), trop, 1000L);
        assertTrue(open.motifs().size() == 32 && open.targetName().length() == 64
                && open.motifs().get(0).label().length() == 48);
        assertEquals(open, retour(open, FineOpenPacket::encode, FineOpenPacket::decode));
        assertEquals(48, new FineIssuePacket(1, "", "y".repeat(60), 1L).label().length());

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeUtf("n");
        buf.writeVarInt(33);
        assertThrows(DecoderException.class, () -> FineOpenPacket.decode(buf));
        FriendlyByteBuf cell = new FriendlyByteBuf(Unpooled.buffer());
        cell.writeBlockPos(BlockPos.ZERO);
        cell.writeVarInt(4);
        assertThrows(DecoderException.class, () -> CellOpenPacket.decode(cell));
        FriendlyByteBuf action = new FriendlyByteBuf(Unpooled.buffer());
        action.writeBlockPos(BlockPos.ZERO);
        action.writeByte(9);
        assertThrows(DecoderException.class, () -> CellActionPacket.decode(action));
    }
}
