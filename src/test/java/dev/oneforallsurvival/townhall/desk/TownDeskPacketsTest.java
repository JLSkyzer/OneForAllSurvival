package dev.oneforallsurvival.townhall.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class TownDeskPacketsTest {

    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-");

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    private static TownDeskActionPacket back(TownDeskActionPacket sent) {
        FriendlyByteBuf buf = buffer();
        sent.encode(buf);
        TownDeskActionPacket read = TownDeskActionPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return read;
    }

    private static TownDeskStatePacket back(TownDeskStatePacket sent) {
        FriendlyByteBuf buf = buffer();
        sent.encode(buf);
        TownDeskStatePacket read = TownDeskStatePacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return read;
    }

    @Test
    void unGesteEtUneDemandeFontLAllerRetour() {
        TownDeskActionPacket pay = new TownDeskActionPacket(DeskTab.TREASURY.ordinal(), 0, DeskAction.PAY_PLAYER,
                "Robin", 500L, "", "prime du port");
        assertEquals(pay, back(pay));
        TownDeskActionPacket ask = TownDeskActionPacket.ask(DeskTab.RECORD, 3, "");
        assertEquals(ask, back(ask));
        assertNull(back(ask).action());
        TownDeskActionPacket last = new TownDeskActionPacket(0, 0, DeskAction.ANNOUNCE, "t", 0L, "x", "");
        assertEquals(DeskAction.ANNOUNCE, back(last).action());
    }

    @Test
    void lesTextesSontBornesALaConstruction() {
        TownDeskActionPacket packet = new TownDeskActionPacket(0, 0, null, "a".repeat(2000), 0L, "b".repeat(2000),
                "c".repeat(2000));
        assertEquals(TownDeskActionPacket.MAX_TARGET, packet.target().length());
        assertEquals(TownDeskActionPacket.MAX_TEXT, packet.text().length());
        assertEquals(TownDeskActionPacket.MAX_REASON, packet.reason().length());
        assertEquals(packet, back(packet), "ce que le client construit, le serveur le lit");
    }

    @Test
    void unOngletOuUnGesteInconnuNeSeLitPas() {
        for (int[] bad : new int[][] {{99, 0}, {-1, 0}, {0, DeskAction.values().length + 1}, {0, -1}}) {
            FriendlyByteBuf buf = buffer();
            buf.writeVarInt(bad[0]);
            buf.writeVarInt(0);
            buf.writeVarInt(bad[1]);
            buf.writeUtf("");
            buf.writeVarLong(0L);
            buf.writeUtf("");
            buf.writeUtf("");
            assertThrows(RuntimeException.class, () -> TownDeskActionPacket.decode(buf),
                    "onglet " + bad[0] + ", geste " + bad[1]);
        }
    }

    @Test
    void lesListesDuTresorSontBornees() {
        List<TownDeskView.Move> moves = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            moves.add(new TownDeskView.Move(i, "SPEND", i, "n".repeat(100), "r".repeat(900)));
            names.add("j" + i + "x".repeat(100));
        }
        TownDeskView.Treasury view = new TownDeskView.Treasury(12L, moves, names);
        assertEquals(TownDeskView.MAX_MOVES, view.moves().size());
        assertEquals(TownDeskView.MAX_NAMES, view.names().size());
        assertEquals(TownDeskView.REASON_LENGTH, view.moves().get(0).reason().length());
        TownDeskStatePacket packet = new TownDeskStatePacket(DeskTab.TREASURY, 0, 1, TownDesk.Result.DONE, view);
        assertEquals(packet, back(packet));
    }

    @Test
    void annoncesEtRegistreFontLAllerRetourAuxBornes() {
        List<TownDeskView.Note> notes = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            notes.add(new TownDeskView.Note(i, "Maire " + "é".repeat(100), "é".repeat(200), "é".repeat(2000)));
            lines.add("n° " + i + " " + "é".repeat(2000));
        }
        TownDeskStatePacket announcements = new TownDeskStatePacket(DeskTab.ANNOUNCEMENTS, 0, 1, null,
                new TownDeskView.Announcements(2, 3, 48, 280, notes));
        assertEquals(announcements, back(announcements));
        assertEquals(TownDeskView.MAX_NOTES, ((TownDeskView.Announcements) announcements.view()).notes().size());
        TownDeskStatePacket record = new TownDeskStatePacket(DeskTab.RECORD, 4, 9, TownDesk.Result.DAILY_LIMIT,
                new TownDeskView.Record(lines));
        assertEquals(record, back(record));
        assertEquals(TownDeskView.MAX_LINES, ((TownDeskView.Record) record.view()).lines().size());
    }

    @Test
    void taxesEtReseauxFontLAllerRetourAuxBornes() {
        List<TownDeskView.Setting> settings = new ArrayList<>();
        List<TownDeskView.Network> entries = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            settings.add(new TownDeskView.Setting(DeskAction.FINE, "m" + i, "é".repeat(200), 5L, -1L, 9L));
            entries.add(new TownDeskView.Network(i % 2 == 0, "é".repeat(200), "f".repeat(100), i, i + 1, 1, 2L, 3L,
                    4L, 5L, -1L));
        }
        TownDeskStatePacket taxes = new TownDeskStatePacket(DeskTab.TAXES, 0, 1, null,
                new TownDeskView.Taxes(settings));
        assertEquals(taxes, back(taxes));
        assertEquals(TownDeskView.MAX_SETTINGS, ((TownDeskView.Taxes) taxes.view()).settings().size());
        TownDeskStatePacket networks = new TownDeskStatePacket(DeskTab.NETWORKS, 2, 15, TownDesk.Result.DONE,
                new TownDeskView.Networks(60, 1000L, 10L, 20L, 30L, settings, entries));
        assertEquals(networks, back(networks));
        // Les deux plafonds, et eux seuls : une liste plus longue est coupée.
        assertEquals(2, ((TownDeskView.Networks) networks.view()).caps().size());
        assertEquals(1, ((TownDeskView.Networks) networks.view()).entries().get(0).pending());
        assertEquals(TownDeskView.NETWORKS_PER_PAGE, ((TownDeskView.Networks) networks.view()).entries().size());
    }

    @Test
    void uneListeTropLongueNeSeLitPas() {
        FriendlyByteBuf buf = buffer();
        buf.writeEnum(DeskTab.RECORD);
        buf.writeVarInt(0);
        buf.writeVarInt(1);
        buf.writeVarInt(0);
        buf.writeVarInt(TownDeskView.MAX_LINES + 1);
        for (int i = 0; i <= TownDeskView.MAX_LINES; i++) {
            buf.writeUtf("x");
        }
        assertThrows(RuntimeException.class, () -> TownDeskStatePacket.decode(buf));
    }

    @Test
    void aucunIdentifiantDeJoueurNeSeLit() {
        String all = new TownDeskActionPacket(0, 0, DeskAction.PAY_PLAYER, "Robin", 5L, "", "prime").toString()
                + new TownDeskStatePacket(DeskTab.TREASURY, 0, 1, null, new TownDeskView.Treasury(0L,
                        List.of(new TownDeskView.Move(1L, "SPEND", 5L, "Maelle", "prime")), List.of("Robin")));
        assertFalse(UUID_TEXT.matcher(all).find(), all);
        for (Class<?> type : new Class<?>[] {TownDeskActionPacket.class, TownDeskStatePacket.class,
                TownDeskView.Treasury.class, TownDeskView.Move.class, TownDeskView.Note.class}) {
            for (var part : type.getRecordComponents()) {
                assertTrue(part.getType() != java.util.UUID.class, type.getSimpleName() + "." + part.getName());
            }
        }
    }
}
