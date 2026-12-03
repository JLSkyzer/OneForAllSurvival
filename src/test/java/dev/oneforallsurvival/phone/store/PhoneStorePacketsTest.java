package dev.oneforallsurvival.phone.store;

import static dev.oneforallsurvival.phone.social.PacketEssais.octets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.apps.AppOutcome;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.social.PacketEssais;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket.Action;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Ad;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Antenna;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.App;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Issue;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Summary;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Les deux paquets de l'App Store et de ses applis (lot T5, tâche 8), bornés sur les maxima réglables : notes de 20 000
 * caractères, 1 000 notes par téléphone, 4 096 antennes captées.
 */
class PhoneStorePacketsTest {

    private static final int C2S = 32_767;
    private static final int S2C = 1_048_576;
    private static final String SECRET = "la clé est sous la barque";
    private static final String NUMERO = "06 12 34 56 78";
    private static final String NOM = "Robinson";
    private static final UUID ID = UUID.fromString("12345678-1234-4321-8888-abcdefabcdef");

    private static PhoneStoreActionPacket retour(PhoneStoreActionPacket p) {
        return PacketEssais.allerRetour(p, PhoneStoreActionPacket::encode, PhoneStoreActionPacket::decode);
    }

    private static PhoneStoreStatePacket retour(PhoneStoreStatePacket p) {
        return PacketEssais.allerRetour(p, PhoneStoreStatePacket::encode, PhoneStoreStatePacket::decode);
    }

    private static void tient(PhoneStoreStatePacket p) {
        assertTrue(octets(p, PhoneStoreStatePacket::encode) < S2C, p.toString());
        assertEquals(p, retour(p));
    }

    @Test
    void chaqueGesteFaitLAllerRetour() {
        List<PhoneStoreActionPacket> gestes = new ArrayList<>(List.of(PhoneStoreActionPacket.catalogue(2),
                PhoneStoreActionPacket.buy(2, "notes", 12), PhoneStoreActionPacket.uninstall(2, "notes"),
                PhoneStoreActionPacket.adsList(2, true, ID), PhoneStoreActionPacket.adsList(2, false, null),
                PhoneStoreActionPacket.adsPost(2, "titre", SECRET, "3 pains", true),
                PhoneStoreActionPacket.adsDelete(2, ID), PhoneStoreActionPacket.adsContact(2, ID),
                PhoneStoreActionPacket.map(2), PhoneStoreActionPacket.notesList(2),
                PhoneStoreActionPacket.notesOpen(2, ID), PhoneStoreActionPacket.notesDelete(2, ID)));
        gestes.addAll(PhoneStoreActionPacket.notesSave(2, ID, SECRET));
        gestes.addAll(PhoneStoreActionPacket.notesSave(2, null, SECRET));
        for (PhoneStoreActionPacket geste : gestes) {
            assertEquals(geste, retour(geste), geste.action().name());
        }
        PhoneStoreActionPacket carte = new PhoneStoreActionPacket(1, Action.MAP, ID, 9, true, SECRET, SECRET, SECRET,
                2, 3);
        assertEquals(PhoneStoreActionPacket.map(1), carte, "un geste sans champ n'en garde aucun");
        assertNull(carte.id());
    }

    /** La plus longue note réglable (20 000) part en morceaux qui tiennent chacun dans un message client vers serveur. */
    @Test
    void laPlusLongueNotePartEnMorceauxQuiTiennentEtSeRecollent() {
        String pire = "€".repeat(20_000);
        List<PhoneStoreActionPacket> parts = PhoneStoreActionPacket.notesSave(1, ID, pire);
        assertEquals(3, parts.size());
        StringBuilder recolle = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            PhoneStoreActionPacket p = parts.get(i);
            assertEquals(i, p.part());
            assertEquals(parts.size(), p.parts());
            assertTrue(octets(p, PhoneStoreActionPacket::encode) < C2S, "morceau " + i);
            recolle.append(retour(p).second());
        }
        assertEquals(pire, recolle.toString());
        // Un caractère en deux unités n'est jamais coupé entre deux morceaux.
        String emojis = "a" + "😀".repeat(10_000);
        StringBuilder encore = new StringBuilder();
        for (PhoneStoreActionPacket p : PhoneStoreActionPacket.notesSave(1, null, emojis)) {
            encore.append(retour(p).second());
        }
        assertEquals(emojis, encore.toString());
        // Au-delà de tout réglage, ce qui part reste plus long que le maximum : le serveur refuse, jamais une note tronquée.
        int envoye = 0;
        for (PhoneStoreActionPacket p : PhoneStoreActionPacket.notesSave(1, null, "x".repeat(100_000))) {
            envoye += p.second().length();
        }
        assertTrue(envoye > 20_000 && envoye <= PhoneStoreActionPacket.MAX_NOTE_RAW);
        assertEquals(1, PhoneStoreActionPacket.notesSave(1, null, "").size());
    }

    @Test
    void lesAutresGestesAuPireTiennent() {
        String x = "€".repeat(40_000);
        PhoneStoreActionPacket annonce = PhoneStoreActionPacket.adsPost(Integer.MAX_VALUE, x, x, x, true);
        assertEquals(PhoneStoreActionPacket.MAX_SHORT, annonce.first().length());
        assertEquals(PhoneStoreActionPacket.MAX_PART, annonce.second().length());
        assertEquals(PhoneStoreActionPacket.MAX_SHORT, annonce.third().length());
        assertTrue(octets(annonce, PhoneStoreActionPacket::encode) < C2S);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeByte(Action.values().length);
        assertThrows(DecoderException.class, () -> PhoneStoreActionPacket.decode(buf));
    }

    @Test
    void chaqueEtatFaitLAllerRetour() {
        List<PhoneStoreStatePacket> etats = List.of(
                PhoneStoreStatePacket.catalogue(Issue.OK, List.of(new App(StoreApp.NOTES, 12, true, true))),
                PhoneStoreStatePacket.outcome(Action.BUY, Issue.NOT_ENOUGH, null, "notes"),
                PhoneStoreStatePacket.ads(Issue.OK, true, ID,
                        List.of(new Ad(ID, NOM, "titre", SECRET, "3 pains", true, 5L, false))),
                PhoneStoreStatePacket.contact(Issue.OK, ID, NUMERO),
                PhoneStoreStatePacket.map(Issue.OK, true, 256, "minecraft:overworld", -5, 70, 9, 0, 1,
                        List.of(new Antenna("Opé", "minecraft:overworld", 1, -2, 3, MapService.State.UP))),
                PhoneStoreStatePacket.notes(Issue.OK, List.of(new Summary(ID, "extrait", 30, 4L))),
                PhoneStoreStatePacket.note(Issue.OK, ID, SECRET, 8L));
        for (PhoneStoreStatePacket etat : etats) {
            assertEquals(etat, retour(etat), etat.body().getClass().getSimpleName());
        }
        for (AppOutcome o : AppOutcome.values()) {
            PhoneStoreStatePacket.issue(o);
        }
        for (StoreService.Buy b : StoreService.Buy.values()) {
            PhoneStoreStatePacket.issue(b);
        }
    }

    @Test
    void laPlusLongueNoteEtMilleNotesTiennentChacuneDansUnPaquet() {
        PhoneStoreStatePacket note = PhoneStoreStatePacket.note(Issue.OK, ID, "€".repeat(25_000), 1L);
        assertEquals(20_000, ((PhoneStoreStatePacket.Note) note.body()).text().length());
        tient(note);
        PhoneStoreStatePacket liste = PhoneStoreStatePacket.notes(Issue.OK,
                Collections.nCopies(1_005, new Summary(ID, "€".repeat(90), Integer.MAX_VALUE, Long.MAX_VALUE)));
        assertEquals(1_000, ((PhoneStoreStatePacket.Notes) liste.body()).notes().size());
        tient(liste);
    }

    /** 4 096 antennes aux textes les plus longs : en parties de 256, chacune sous la limite. */
    @Test
    void laCartePleinePartEnPartiesQuiTiennent() {
        List<MapService.Antenna> pleines = Collections.nCopies(4_096, new MapService.Antenna("€".repeat(64),
                "€".repeat(256), Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, MapService.State.DOWN));
        List<PhoneStoreStatePacket> parts = PhoneStoreStatePacket.mapParts(new MapService.View(AppOutcome.OK, true, 256,
                "€".repeat(256), 1, 2, 3, pleines));
        assertEquals(16, parts.size());
        int total = 0;
        for (int i = 0; i < parts.size(); i++) {
            PhoneStoreStatePacket.MapPart p = (PhoneStoreStatePacket.MapPart) parts.get(i).body();
            assertEquals(i, p.part());
            assertEquals(16, p.parts());
            total += p.antennas().size();
            tient(parts.get(i));
        }
        assertEquals(4_096, total);
        List<PhoneStoreStatePacket> vide = PhoneStoreStatePacket.mapParts(new MapService.View(AppOutcome.LOCKED, false,
                0, "", 0, 0, 0, List.of()));
        assertEquals(1, vide.size());
        PhoneStoreStatePacket.MapPart trop = (PhoneStoreStatePacket.MapPart) PhoneStoreStatePacket.map(Issue.OK, true, 1,
                "d", 0, 0, 0, 99, 99, Collections.nCopies(900, new Antenna("o", "d", 0, 0, 0, MapService.State.UP)))
                .body();
        assertEquals(PhoneStoreStatePacket.MAP_PAGE, trop.antennas().size());
        assertTrue(trop.part() < trop.parts() && trop.parts() <= PhoneStoreStatePacket.MAX_MAP_PARTS);
    }

    @Test
    void lesAutresListesSontCoupeesEtUnEtatTrafiqueNeSeLitPas() {
        PhoneStoreStatePacket annonces = PhoneStoreStatePacket.ads(Issue.OK, false, null, Collections.nCopies(30,
                new Ad(ID, "€".repeat(900), "€".repeat(900), "€".repeat(900), "€".repeat(900), true, 1L, true)));
        assertEquals(20, ((PhoneStoreStatePacket.Ads) annonces.body()).ads().size());
        tient(annonces);
        PhoneStoreStatePacket catalogue = PhoneStoreStatePacket.catalogue(Issue.OK,
                Collections.nCopies(40, new App(StoreApp.MAP, -3, false, false)));
        assertEquals(StoreApp.values().length, ((PhoneStoreStatePacket.Catalogue) catalogue.body()).apps().size());
        tient(catalogue);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(PhoneStoreStatePacket.Kind.values().length);
        assertThrows(DecoderException.class, () -> PhoneStoreStatePacket.decode(buf));
        FriendlyByteBuf notes = new FriendlyByteBuf(Unpooled.buffer());
        notes.writeByte(PhoneStoreStatePacket.Kind.NOTES.ordinal());
        notes.writeByte(0);
        notes.writeVarInt(1_001);
        assertThrows(DecoderException.class, () -> PhoneStoreStatePacket.decode(notes));
    }

    @Test
    void aucunTexteNumeroNiNomDansUnToString() {
        Ad ad = new Ad(ID, NOM, "barque", SECRET, "3 pains", true, 5L, false);
        Antenna antenne = new Antenna(NOM, "minecraft:overworld", 1234, 70, 9, MapService.State.UP);
        Summary resume = new Summary(ID, SECRET, 30, 4L);
        StringBuilder tout = new StringBuilder();
        tout.append(PhoneStoreActionPacket.adsPost(1, "barque", SECRET, "3 pains", true));
        PhoneStoreActionPacket.notesSave(1, ID, SECRET).forEach(tout::append);
        for (PhoneStoreStatePacket p : List.of(PhoneStoreStatePacket.ads(Issue.OK, true, ID, List.of(ad)),
                PhoneStoreStatePacket.contact(Issue.OK, ID, NUMERO),
                PhoneStoreStatePacket.map(Issue.OK, true, 256, "d", 4321, 70, 9, 0, 1, List.of(antenne)),
                PhoneStoreStatePacket.notes(Issue.OK, List.of(resume)),
                PhoneStoreStatePacket.note(Issue.OK, ID, SECRET, 8L))) {
            tout.append(p).append(p.body());
        }
        tout.append(ad).append(antenne).append(resume);
        for (String interdit : List.of(SECRET, "barque", NUMERO, NOM, "3 pains", "1234", "4321", ID.toString())) {
            assertFalse(tout.toString().contains(interdit), interdit + " dans " + tout);
        }
    }
}
