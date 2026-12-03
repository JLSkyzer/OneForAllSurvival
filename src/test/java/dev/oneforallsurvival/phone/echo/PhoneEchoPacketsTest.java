package dev.oneforallsurvival.phone.echo;

import static dev.oneforallsurvival.phone.social.PacketEssais.octets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Issue;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Post;
import dev.oneforallsurvival.phone.social.PacketEssais;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Les deux paquets d'Écho (lot T5, tâche 8) : aller-retour, bornes à la construction (jamais un envoi que la lecture
 * refuse), refus à la lecture d'un paquet trafiqué, tailles au pire sous les limites du protocole, {@code toString}
 * sans texte, nom ni identifiant.
 */
class PhoneEchoPacketsTest {

    /** Limite d'un message du client vers le serveur (F1). */
    private static final int C2S = 32_767;
    /** Limite d'un message du serveur vers le client (F1). */
    private static final int S2C = 1_048_576;
    private static final String SECRET = "le trésor est sous le vieux phare";
    private static final String NOM = "Robinson";
    private static final UUID ID = UUID.fromString("12345678-1234-4321-8888-abcdefabcdef");

    private static PhoneEchoActionPacket retour(PhoneEchoActionPacket p) {
        return PacketEssais.allerRetour(p, PhoneEchoActionPacket::encode, PhoneEchoActionPacket::decode);
    }

    private static PhoneEchoStatePacket retour(PhoneEchoStatePacket p) {
        return PacketEssais.allerRetour(p, PhoneEchoStatePacket::encode, PhoneEchoStatePacket::decode);
    }

    private static Post post(String nom, String texte) {
        return new Post(ID, nom, true, texte, ID, true, 120_000L, 3, true, false);
    }

    @Test
    void chaqueGesteFaitLAllerRetourEtNeGardeQueSesChamps() {
        List<PhoneEchoActionPacket> gestes = List.of(PhoneEchoActionPacket.page(4, EchoService.Feed.MENTIONS, ID),
                PhoneEchoActionPacket.page(4, EchoService.Feed.ALL, null),
                PhoneEchoActionPacket.post(4, SECRET, ID, true), PhoneEchoActionPacket.like(4, ID),
                PhoneEchoActionPacket.unlike(4, ID), PhoneEchoActionPacket.delete(4, ID));
        for (PhoneEchoActionPacket geste : gestes) {
            assertEquals(geste, retour(geste), geste.action().name());
        }
        PhoneEchoActionPacket aimer = new PhoneEchoActionPacket(1, Action.LIKE, EchoService.Feed.MINE, ID, SECRET, ID,
                true);
        assertEquals("", aimer.text());
        assertNull(aimer.photo());
        assertFalse(aimer.official());
        assertEquals(EchoService.Feed.ALL, aimer.feed());
        assertThrows(IllegalArgumentException.class,
                () -> new PhoneEchoActionPacket(1, null, null, null, null, null, false));
    }

    /** Un texte énorme est coupé au-delà de ce que le serveur accepte : coupé, il reste refusé, jamais publié tronqué. */
    @Test
    void unTexteEnormeEstCoupeBienAuDessusDeLaBorneDuServeur() {
        PhoneEchoActionPacket p = PhoneEchoActionPacket.post(1, "é".repeat(50_000), null, false);
        assertEquals(PhoneEchoActionPacket.MAX_TEXT, p.text().length());
        assertTrue(PhoneEchoActionPacket.MAX_TEXT > 1000 * 4 + 64, "au-dessus de la borne grossière du service");
        assertEquals(p, retour(p));
        PhoneEchoActionPacket pire = new PhoneEchoActionPacket(Integer.MAX_VALUE, Action.POST, null, null,
                "€".repeat(PhoneEchoActionPacket.MAX_TEXT), ID, true);
        assertTrue(octets(pire, PhoneEchoActionPacket::encode) < C2S);
    }

    @Test
    void unGesteTrafiqueNeSeLitPas() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeByte(Action.values().length);
        assertThrows(DecoderException.class, () -> PhoneEchoActionPacket.decode(buf));
        FriendlyByteBuf trop = new FriendlyByteBuf(Unpooled.buffer());
        trop.writeVarInt(1);
        trop.writeByte(Action.POST.ordinal());
        trop.writeByte(0);
        trop.writeBoolean(false);
        trop.writeUtf("x".repeat(PhoneEchoActionPacket.MAX_TEXT + 1), 30_000);
        trop.writeBoolean(false);
        trop.writeBoolean(false);
        assertThrows(DecoderException.class, () -> PhoneEchoActionPacket.decode(trop));
    }

    @Test
    void chaqueEtatFaitLAllerRetour() {
        List<PhoneEchoStatePacket> etats = List.of(
                PhoneEchoStatePacket.page(EchoService.Feed.MENTIONS, ID, Issue.OK, true, 2, List.of(post(NOM, SECRET))),
                PhoneEchoStatePacket.page(EchoService.Feed.ALL, null, Issue.NO_NETWORK, false, 0, List.of()),
                PhoneEchoStatePacket.outcome(Action.LIKE, Issue.OK, ID, post(NOM, SECRET)),
                PhoneEchoStatePacket.outcome(Action.POST, Issue.TOO_FAST, null, null),
                PhoneEchoStatePacket.removed(ID), PhoneEchoStatePacket.photoRemoved(ID), PhoneEchoStatePacket.badge(7));
        for (PhoneEchoStatePacket etat : etats) {
            assertEquals(etat, retour(etat), etat.body().getClass().getSimpleName());
        }
        Post sansPhoto = new Post(ID, NOM, false, SECRET, null, true, -1L, -4, false, true);
        assertFalse(sansPhoto.thumb(), "pas de vignette sans photo");
        assertEquals(0, sansPhoto.likes());
        assertEquals(0L, sansPhoto.atMinute());
    }

    /** La page est bornée à la construction : jamais plus que ce que la lecture accepte. */
    @Test
    void unePageTropLongueEstCoupeeALaConstruction() {
        List<Post> trop = new ArrayList<>();
        for (int i = 0; i < EchoService.PAGE_MAX + 5; i++) {
            trop.add(post(NOM, SECRET));
        }
        PhoneEchoStatePacket page = PhoneEchoStatePacket.page(EchoService.Feed.ALL, null, Issue.OK, false, 0, trop);
        assertEquals(EchoService.PAGE_MAX, ((PhoneEchoStatePacket.Page) page.body()).posts().size());
        assertEquals(page, retour(page));
        Post enorme = post("n".repeat(500), "x".repeat(5_000));
        assertEquals(PhoneEchoStatePacket.MAX_NAME, enorme.name().length());
        assertEquals(PhoneEchoStatePacket.MAX_TEXT, enorme.text().length());
    }

    @Test
    void lePireEtatTientDansUnPaquet() {
        List<Post> pire = new ArrayList<>();
        for (int i = 0; i < EchoService.PAGE_MAX; i++) {
            pire.add(post("€".repeat(PhoneEchoStatePacket.MAX_NAME), "€".repeat(PhoneEchoStatePacket.MAX_TEXT)));
        }
        PhoneEchoStatePacket page = PhoneEchoStatePacket.page(EchoService.Feed.ALL, ID, Issue.OK, true,
                Integer.MAX_VALUE, pire);
        assertTrue(octets(page, PhoneEchoStatePacket::encode) < S2C);
        assertEquals(page, retour(page));
    }

    @Test
    void unEtatTrafiqueNeSeLitPas() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(PhoneEchoStatePacket.Kind.values().length);
        assertThrows(DecoderException.class, () -> PhoneEchoStatePacket.decode(buf));
        FriendlyByteBuf page = new FriendlyByteBuf(Unpooled.buffer());
        page.writeByte(PhoneEchoStatePacket.Kind.PAGE.ordinal());
        page.writeByte(0);
        page.writeBoolean(false);
        page.writeByte(0);
        page.writeBoolean(false);
        page.writeVarInt(0);
        page.writeVarInt(EchoService.PAGE_MAX + 1);
        assertThrows(DecoderException.class, () -> PhoneEchoStatePacket.decode(page));
    }

    @Test
    void aucunTexteNomNiIdentifiantDansUnToString() {
        PhoneEchoStatePacket page = PhoneEchoStatePacket.page(EchoService.Feed.ALL, ID, Issue.OK, true, 1,
                List.of(post(NOM, SECRET)));
        PhoneEchoStatePacket issue = PhoneEchoStatePacket.outcome(Action.LIKE, Issue.OK, ID, post(NOM, SECRET));
        String tout = "" + PhoneEchoActionPacket.post(1, SECRET, ID, true) + PhoneEchoActionPacket.like(1, ID) + page
                + page.body() + issue + issue.body() + PhoneEchoStatePacket.removed(ID)
                + PhoneEchoStatePacket.removed(ID).body() + PhoneEchoStatePacket.photoRemoved(ID).body()
                + post(NOM, SECRET);
        assertFalse(tout.contains(SECRET), tout);
        assertFalse(tout.contains("trésor"), tout);
        assertFalse(tout.contains(NOM), tout);
        assertFalse(tout.contains(ID.toString()), tout);
    }
}
