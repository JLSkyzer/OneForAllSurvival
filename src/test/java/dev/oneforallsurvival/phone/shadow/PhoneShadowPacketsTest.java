package dev.oneforallsurvival.phone.shadow;

import static dev.oneforallsurvival.phone.social.PacketEssais.octets;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Entry;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Issue;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Line;
import dev.oneforallsurvival.phone.social.PacketEssais;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Les deux paquets d'Ombre (lot T5, tâche 8) : aller-retour, bornes, tailles au pire, {@code toString} masqué. */
class PhoneShadowPacketsTest {

    private static final int C2S = 32_767;
    private static final int S2C = 1_048_576;
    private static final String SECRET = "rendez-vous à minuit";
    private static final String PSEUDO = "Corbeau";
    private static final String CANAL = "Quai-Nord";
    private static final String CLE = "quai-nord";
    private static final UUID ID = UUID.fromString("12345678-1234-4321-8888-abcdefabcdef");

    private static PhoneShadowActionPacket retour(PhoneShadowActionPacket p) {
        return PacketEssais.allerRetour(p, PhoneShadowActionPacket::encode, PhoneShadowActionPacket::decode);
    }

    private static PhoneShadowStatePacket retour(PhoneShadowStatePacket p) {
        return PacketEssais.allerRetour(p, PhoneShadowStatePacket::encode, PhoneShadowStatePacket::decode);
    }

    private static byte[] ecrit(PhoneShadowStatePacket p) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        p.encode(buf);
        return ByteBufUtil.getBytes(buf);
    }

    @Test
    void chaqueGesteFaitLAllerRetourEtNeGardeQueSesChamps() {
        List<PhoneShadowActionPacket> gestes = List.of(PhoneShadowActionPacket.pseudo(3, PSEUDO),
                PhoneShadowActionPacket.join(3, CANAL), PhoneShadowActionPacket.leave(3, CANAL),
                PhoneShadowActionPacket.home(3), PhoneShadowActionPacket.open(3, CANAL, ID),
                PhoneShadowActionPacket.send(3, CANAL, SECRET));
        for (PhoneShadowActionPacket geste : gestes) {
            assertEquals(geste, retour(geste), geste.action().name());
        }
        PhoneShadowActionPacket pseudo = new PhoneShadowActionPacket(1, Action.PSEUDO, CANAL, PSEUDO, ID);
        assertEquals("", pseudo.channel());
        assertNull(pseudo.before());
        PhoneShadowActionPacket entrer = new PhoneShadowActionPacket(1, Action.JOIN, CANAL, SECRET, ID);
        assertEquals("", entrer.text());
        assertNull(entrer.before());
        assertThrows(IllegalArgumentException.class, () -> new PhoneShadowActionPacket(1, null, "", "", null));
    }

    @Test
    void lesBornesDuGesteDepassentCellesDuServeurEtTiennentDansUnPaquet() {
        PhoneShadowActionPacket p = PhoneShadowActionPacket.send(1, "c".repeat(900), "x".repeat(40_000));
        assertEquals(PhoneShadowActionPacket.MAX_CHANNEL, p.channel().length());
        assertEquals(PhoneShadowActionPacket.MAX_TEXT, p.text().length());
        assertTrue(PhoneShadowActionPacket.MAX_CHANNEL > ShadowRules.CHANNEL_MAX * 4 + 64);
        assertTrue(PhoneShadowActionPacket.MAX_TEXT > 1000 * 4 + 64);
        PhoneShadowActionPacket pire = PhoneShadowActionPacket.send(Integer.MAX_VALUE,
                "€".repeat(PhoneShadowActionPacket.MAX_CHANNEL), "€".repeat(PhoneShadowActionPacket.MAX_TEXT));
        assertTrue(octets(pire, PhoneShadowActionPacket::encode) < C2S);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeByte(Action.values().length);
        assertThrows(DecoderException.class, () -> PhoneShadowActionPacket.decode(buf));
    }

    @Test
    void chaqueEtatFaitLAllerRetour() {
        List<PhoneShadowStatePacket> etats = List.of(
                PhoneShadowStatePacket.home(Issue.OK, PSEUDO, List.of(new Entry(CANAL, CLE, true))),
                PhoneShadowStatePacket.channel(Issue.OK, CANAL, CLE, ID,
                        List.of(new Line(ID, PSEUDO, SECRET, 120_000L, true))),
                PhoneShadowStatePacket.channel(Issue.NOT_MEMBER, "", "", null, List.of()),
                PhoneShadowStatePacket.outcome(Action.SEND, Issue.OK, CANAL, CLE, ID),
                PhoneShadowStatePacket.outcome(Action.PSEUDO, Issue.UNAVAILABLE, "", "", null),
                PhoneShadowStatePacket.fresh(CLE), PhoneShadowStatePacket.removed(CLE, ID),
                PhoneShadowStatePacket.closed(CLE));
        for (PhoneShadowStatePacket etat : etats) {
            assertEquals(etat, retour(etat), etat.body().getClass().getSimpleName());
        }
    }

    /** « Déjà pris » et « nom d'un joueur » : les mêmes octets, rien ne dit lequel des deux. */
    @Test
    void unPseudoPrisEtUnNomDeJoueurSEnvoientIdentiques() {
        assertEquals(Issue.UNAVAILABLE, PhoneShadowStatePacket.issue(ShadowService.Pseudo.TAKEN));
        assertEquals(Issue.UNAVAILABLE, PhoneShadowStatePacket.issue(ShadowService.Pseudo.PLAYER_NAME));
        assertArrayEquals(
                ecrit(PhoneShadowStatePacket.outcome(Action.PSEUDO,
                        PhoneShadowStatePacket.issue(ShadowService.Pseudo.TAKEN), "", "", null)),
                ecrit(PhoneShadowStatePacket.outcome(Action.PSEUDO,
                        PhoneShadowStatePacket.issue(ShadowService.Pseudo.PLAYER_NAME), "", "", null)));
        for (ShadowService.Pseudo p : ShadowService.Pseudo.values()) {
            PhoneShadowStatePacket.issue(p);
        }
        for (ShadowService.Join j : ShadowService.Join.values()) {
            PhoneShadowStatePacket.issue(j);
        }
        for (ShadowService.SendOutcome s : ShadowService.SendOutcome.values()) {
            PhoneShadowStatePacket.issue(s);
        }
        for (ShadowService.Status s : ShadowService.Status.values()) {
            PhoneShadowStatePacket.issue(s);
        }
    }

    @Test
    void lesListesSontCoupeesALaConstructionEtLePireTient() {
        List<Entry> canaux = new ArrayList<>();
        for (int i = 0; i < PhoneShadowStatePacket.MAX_CHANNELS + 3; i++) {
            canaux.add(new Entry("€".repeat(300), "€".repeat(300), true));
        }
        PhoneShadowStatePacket accueil = PhoneShadowStatePacket.home(Issue.OK, "p".repeat(200), canaux);
        PhoneShadowStatePacket.Home h = (PhoneShadowStatePacket.Home) accueil.body();
        assertEquals(500, PhoneShadowStatePacket.MAX_CHANNELS);
        assertEquals(500, h.channels().size());
        assertEquals(PhoneShadowStatePacket.MAX_PSEUDO, h.pseudo().length());
        assertEquals(PhoneShadowStatePacket.MAX_NAME, h.channels().get(0).name().length());
        assertEquals(PhoneShadowStatePacket.MAX_KEY, h.channels().get(0).key().length());
        assertEquals(accueil, retour(accueil));
        assertTrue(octets(accueil, PhoneShadowStatePacket::encode) < S2C);
        List<Line> messages = new ArrayList<>();
        for (int i = 0; i < ShadowService.PAGE_MAX + 9; i++) {
            messages.add(new Line(ID, "€".repeat(99), "€".repeat(5_000), Long.MAX_VALUE, false));
        }
        PhoneShadowStatePacket canal = PhoneShadowStatePacket.channel(Issue.OK, "€".repeat(300), "€".repeat(300), ID,
                messages);
        assertEquals(ShadowService.PAGE_MAX, ((PhoneShadowStatePacket.Channel) canal.body()).messages().size());
        assertEquals(canal, retour(canal));
        assertTrue(octets(canal, PhoneShadowStatePacket::encode) < S2C);
    }

    @Test
    void unEtatTrafiqueNeSeLitPas() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(PhoneShadowStatePacket.Kind.values().length);
        assertThrows(DecoderException.class, () -> PhoneShadowStatePacket.decode(buf));
        FriendlyByteBuf home = new FriendlyByteBuf(Unpooled.buffer());
        home.writeByte(PhoneShadowStatePacket.Kind.HOME.ordinal());
        home.writeByte(0);
        home.writeUtf("");
        home.writeVarInt(PhoneShadowStatePacket.MAX_CHANNELS + 1);
        assertThrows(DecoderException.class, () -> PhoneShadowStatePacket.decode(home));
    }

    @Test
    void aucunTextePseudoNiCanalDansUnToString() {
        StringBuilder tout = new StringBuilder();
        tout.append(PhoneShadowActionPacket.send(1, CANAL, SECRET)).append(PhoneShadowActionPacket.pseudo(1, PSEUDO));
        for (PhoneShadowStatePacket p : List.of(
                PhoneShadowStatePacket.home(Issue.OK, PSEUDO, List.of(new Entry(CANAL, CLE, true))),
                PhoneShadowStatePacket.channel(Issue.OK, CANAL, CLE, ID,
                        List.of(new Line(ID, PSEUDO, SECRET, 0L, true))),
                PhoneShadowStatePacket.outcome(Action.SEND, Issue.OK, CANAL, CLE, ID),
                PhoneShadowStatePacket.fresh(CLE), PhoneShadowStatePacket.removed(CLE, ID),
                PhoneShadowStatePacket.closed(CLE))) {
            tout.append(p).append(p.body());
        }
        tout.append(new Entry(CANAL, CLE, true)).append(new Line(ID, PSEUDO, SECRET, 0L, true));
        for (String interdit : List.of(SECRET, "minuit", PSEUDO, CANAL, CLE, ID.toString())) {
            assertFalse(tout.toString().contains(interdit), tout.toString());
        }
    }
}
