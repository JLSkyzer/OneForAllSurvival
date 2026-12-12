package dev.oneforallsurvival.townhall.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Les deux paquets de l'appli Mairie : aller-retour, instantané absent sur un refus, rien de privé dans un texte. */
class PhoneTownPacketsTest {

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void gesteAllerRetour() {
        PhoneTownActionPacket p = new PhoneTownActionPacket(7, new TownDeskActionPacket(DeskTab.TAXES.ordinal(), 0,
                DeskAction.SALES_TAX, "", 8L, "", "Budget des routes"));
        FriendlyByteBuf b = buf();
        p.encode(b);
        assertEquals(p, PhoneTownActionPacket.decode(b));
        assertEquals(0, b.readableBytes());
        assertFalse(p.toString().contains("routes"));
    }

    @Test
    void reponseAllerRetour() {
        TownDeskStatePacket desk = new TownDeskStatePacket(DeskTab.RECORD, 1, 3, TownDesk.Result.DONE,
                new TownDeskView.Record(List.of()));
        PhoneTownStatePacket p = new PhoneTownStatePacket(7, PhoneTownStatePacket.Issue.OK, true, 1234L, desk);
        FriendlyByteBuf b = buf();
        p.encode(b);
        assertEquals(p, PhoneTownStatePacket.decode(b));
        assertEquals(0, b.readableBytes());
    }

    /** Un refus ne porte jamais d'instantané, même si on lui en donne un. */
    @Test
    void unRefusNePorteRien() {
        TownDeskStatePacket desk = new TownDeskStatePacket(DeskTab.RECORD, 0, 1, null,
                new TownDeskView.Record(List.of()));
        PhoneTownStatePacket p = new PhoneTownStatePacket(7, PhoneTownStatePacket.Issue.NO_NETWORK, false, 0L, desk);
        assertNull(p.desk());
        for (PhoneTownStatePacket.Issue issue : PhoneTownStatePacket.Issue.values()) {
            if (issue != PhoneTownStatePacket.Issue.OK) {
                FriendlyByteBuf b = buf();
                PhoneTownStatePacket refus = PhoneTownStatePacket.refused(3, issue);
                refus.encode(b);
                assertEquals(refus, PhoneTownStatePacket.decode(b));
            }
        }
    }

    @Test
    void unInstantaneContreditRefuseALaLecture() {
        FriendlyByteBuf b = buf();
        b.writeVarInt(1);
        b.writeEnum(PhoneTownStatePacket.Issue.OK);
        b.writeBoolean(false);
        b.writeVarLong(0L);
        b.writeBoolean(false);
        assertThrows(DecoderException.class, () -> PhoneTownStatePacket.decode(b));
    }
}
