package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket.Action;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Issue;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Le pont de l'App Store et de ses applis (lot T5, tâche 12) : ce qui part, ce qui est refusé, ce que la page reçoit. */
class StoreBridgeMessagesTest {

    private static final Pattern UUID_ECRIT =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final StoreBridgeMessages.Settings REGLAGES = new StoreBridgeMessages.Settings(3, 7, 2000, 50);

    private static List<PhoneStoreActionPacket> relu(String json, StoreRefs refs) {
        return StoreBridgeMessages.toActions(JsonParser.parseString(json).getAsJsonObject(), 4, refs);
    }

    private static JsonObject page(PhoneStoreStatePacket paquet, StoreRefs refs) {
        JsonObject o = StoreBridgeMessages.state(paquet.body(), refs, REGLAGES, montant -> montant + " pièces")
                .orElseThrow();
        assertFalse(UUID_ECRIT.matcher(o.toString()).find(), "un UUID entre dans la page : " + o.get("kind"));
        return o;
    }

    @Test
    void lesGestesDuMagasinPartentAvecLeurSession() {
        StoreRefs refs = new StoreRefs();
        assertEquals(PhoneStoreActionPacket.catalogue(4), relu("{\"a\":\"storeCatalogue\"}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.buy(4, "notes", 50),
                relu("{\"a\":\"storeBuy\",\"app\":\"notes\",\"price\":50}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.uninstall(4, "carte"),
                relu("{\"a\":\"storeRemove\",\"app\":\"carte\"}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.map(4), relu("{\"a\":\"mapView\"}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.notesList(4), relu("{\"a\":\"notesList\"}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.adsList(4, true, null),
                relu("{\"a\":\"adsList\",\"mine\":true,\"before\":0}", refs).get(0));
        assertEquals(PhoneStoreActionPacket.adsPost(4, "Pain", "Frais", "3 cuivres", true),
                relu("{\"a\":\"adsPost\",\"title\":\"Pain\",\"text\":\"Frais\",\"price\":\"3 cuivres\",\"number\":true}",
                        refs).get(0));
    }

    @Test
    void toutAutreFormeEstRefusee() {
        StoreRefs refs = new StoreRefs();
        refs.ads.of(UUID.randomUUID());
        for (String mauvais : new String[] {"{\"a\":\"storeCatalogue\",\"x\":1}",
                "{\"a\":\"storeBuy\",\"app\":\"notes\",\"price\":-1}", "{\"a\":\"storeBuy\",\"app\":\"notes\",\"price\":1.5}",
                "{\"a\":\"storeBuy\",\"app\":\"notes\",\"price\":\"50\"}", "{\"a\":\"storeBuy\",\"app\":\"Notes\",\"price\":1}",
                "{\"a\":\"storeBuy\",\"app\":\"notes\"}", "{\"a\":\"storeRemove\",\"app\":\"../x\"}",
                "{\"a\":\"adsList\",\"mine\":1,\"before\":0}", "{\"a\":\"adsList\",\"mine\":true,\"before\":7}",
                "{\"a\":\"adsContact\",\"ad\":2}", "{\"a\":\"adsContact\",\"ad\":0}",
                "{\"a\":\"adsDelete\",\"ad\":\"1\"}", "{\"a\":\"noteOpen\",\"note\":1}",
                "{\"a\":\"adsPost\",\"title\":\"x\",\"text\":\"\",\"price\":\"\"}", "{\"a\":\"inconnu\"}", "{}"}) {
            assertTrue(relu(mauvais, refs).isEmpty(), mauvais);
        }
        assertEquals(1, relu("{\"a\":\"adsContact\",\"ad\":1}", refs).size());
        for (String a : new String[] {"storeCatalogue", "storeBuy", "storeRemove", "adsList", "adsPost", "adsDelete",
                "adsContact", "mapView", "notesList", "noteOpen", "noteSave", "noteDelete"}) {
            assertTrue(StoreBridgeMessages.isStore(a), a);
        }
        assertFalse(StoreBridgeMessages.isStore("msgSend"));
    }

    private static String morceau(int note, int part, int parts, String texte) {
        JsonObject o = new JsonObject();
        o.addProperty("a", "noteSave");
        o.addProperty("note", note);
        o.addProperty("part", part);
        o.addProperty("parts", parts);
        o.addProperty("text", texte);
        return o.toString();
    }

    @Test
    void uneNoteEnMorceauxNePartQueRecolleeEtEntiere() {
        StoreRefs refs = new StoreRefs();
        assertTrue(relu(morceau(0, 0, 3, "a".repeat(1800)), refs).isEmpty());
        assertTrue(relu(morceau(0, 1, 3, "b".repeat(1800)), refs).isEmpty());
        List<PhoneStoreActionPacket> partis = relu(morceau(0, 2, 3, "fin"), refs);
        assertEquals(PhoneStoreActionPacket.notesSave(4, null, "a".repeat(1800) + "b".repeat(1800) + "fin"), partis);
        // Un morceau hors de son rang, ou sans le premier, jette l'envoi.
        assertTrue(relu(morceau(0, 0, 3, "a"), refs).isEmpty());
        assertTrue(relu(morceau(0, 2, 3, "c"), refs).isEmpty());
        assertTrue(relu(morceau(0, 1, 3, "b"), refs).isEmpty());
        assertTrue(relu(morceau(0, 1, 2, "b"), refs).isEmpty());
        // Trop de morceaux, ou une note que cet écran n'a jamais vue.
        assertTrue(relu(morceau(0, 0, StoreRefs.NOTE_PARTS + 1, "a"), refs).isEmpty());
        assertTrue(relu(morceau(5, 0, 1, "a"), refs).isEmpty());
        // Une note vue se réécrit sous son identifiant.
        UUID note = UUID.randomUUID();
        int k = refs.notes.of(note);
        assertEquals(PhoneStoreActionPacket.notesSave(4, note, "corrigée"), relu(morceau(k, 0, 1, "corrigée"), refs));
        // Le plus haut réglage de la longueur tient dans les morceaux permis.
        assertTrue((long) StoreRefs.NOTE_PARTS * 1800 >= PhoneStoreStatePacket.MAX_NOTE);
    }

    @Test
    void leCatalogueEtLesIssuesArriventSansIdentifiant() {
        StoreRefs refs = new StoreRefs();
        JsonObject c = page(PhoneStoreStatePacket.catalogue(Issue.OK,
                List.of(new PhoneStoreStatePacket.App(StoreApp.NOTES, 50, false, true))), refs);
        assertEquals("{\"app\":\"notes\",\"price\":50,\"priceText\":\"50 pièces\",\"installed\":false,\"owned\":true}",
                c.getAsJsonArray("apps").get(0).toString());
        UUID note = UUID.randomUUID();
        JsonObject o = page(PhoneStoreStatePacket.outcome(Action.NOTES_SAVE, Issue.OK, note, ""), refs);
        assertEquals(1, o.get("item").getAsInt());
        assertEquals(Optional.of(note), refs.notes.id(1));
        JsonObject n = page(PhoneStoreStatePacket.notes(Issue.OK,
                List.of(new PhoneStoreStatePacket.Summary(note, "extrait", 7, 12L))), refs);
        assertEquals(1, n.getAsJsonArray("notes").get(0).getAsJsonObject().get("k").getAsInt());
        assertEquals(2000, n.get("maxText").getAsInt());
        assertEquals(50, n.get("max").getAsInt());
        assertEquals(1, page(PhoneStoreStatePacket.note(Issue.OK, note, "texte", 1L), refs).get("k").getAsInt());
    }

    @Test
    void uneAnnonceNePorteQueLeNomDeSonAuteurEtContacterLeNumero() {
        StoreRefs refs = new StoreRefs();
        UUID ad = UUID.randomUUID();
        JsonObject a = page(PhoneStoreStatePacket.ads(Issue.OK, false, null,
                List.of(new PhoneStoreStatePacket.Ad(ad, "Robin", "Pain", "Frais", "3 pains", true, 5L, false))), refs);
        assertEquals("[k, author, title, text, price, hasNumber, at, mine]",
                a.getAsJsonArray("ads").get(0).getAsJsonObject().keySet().toString());
        assertEquals(3, a.get("perPlayer").getAsInt());
        assertEquals(7, a.get("keepDays").getAsInt());
        JsonObject c = page(PhoneStoreStatePacket.contact(Issue.OK, ad, "06 12 34 56 78"), refs);
        assertEquals("0612345678", c.get("number").getAsString());
        assertEquals(1, c.get("ad").getAsInt());
    }

    @Test
    void laCarteNArriveQuEntiereAvecLesSeulesAntennesDeLaDimensionLesPlusProchesDAbord() {
        StoreRefs refs = new StoreRefs();
        List<MapService.Antenna> toutes = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            toutes.add(new MapService.Antenna("Op" + i, "minecraft:overworld", 1000 - i, 64, 0, MapService.State.UP));
        }
        toutes.add(new MapService.Antenna("Ailleurs", "minecraft:the_nether", 0, 64, 0, MapService.State.DOWN));
        List<PhoneStoreStatePacket> parties = PhoneStoreStatePacket.mapParts(new MapService.View(
                dev.oneforallsurvival.phone.apps.AppOutcome.OK, true, 128, "minecraft:overworld", 700, 70, 0, toutes));
        assertEquals(2, parties.size());
        assertTrue(StoreBridgeMessages.state(parties.get(0).body(), refs, REGLAGES, m -> "").isEmpty());
        JsonObject carte = page(parties.get(1), refs);
        assertEquals(300, carte.get("total").getAsInt());
        assertEquals(1, carte.get("elsewhere").getAsInt());
        assertEquals(StoreRefs.MAP_SHOWN, carte.getAsJsonArray("antennas").size());
        assertEquals(701, carte.getAsJsonArray("antennas").get(0).getAsJsonObject().get("x").getAsInt());
        assertFalse(carte.toString().contains("minecraft:"), "la page n'a pas besoin des dimensions");
        // Une seconde partie sans la première ne montre rien.
        assertTrue(StoreBridgeMessages.state(parties.get(1).body(), refs, REGLAGES, m -> "").isEmpty());
    }

    private static Optional<StoreBridgeMessages.Keep> garde(String json, StoreRefs refs) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        assertTrue(relu(json, new StoreRefs()).isEmpty(), "un brouillon ne part jamais au serveur");
        return StoreBridgeMessages.toDraft(o, refs);
    }

    @Test
    void leBrouillonDUneNoteResteChezLeClientEtRevientAUnePageNeuve() {
        StoreRefs refs = new StoreRefs();
        assertTrue(garde("{\"a\":\"noteDraft\",\"note\":0,\"part\":0,\"parts\":2,\"text\":\"pain \"}", refs)
                .isEmpty(), "pas avant le dernier morceau");
        assertEquals(new NoteDrafts.Draft(null, "", "pain et sel"),
                garde("{\"a\":\"noteDraft\",\"note\":0,\"part\":1,\"parts\":2,\"text\":\"et sel\"}", refs)
                        .orElseThrow().draft());
        UUID id = UUID.randomUUID();
        JsonObject recue = page(PhoneStoreStatePacket.note(Issue.OK, id, "Courses", 0L), refs);
        int k = recue.get("k").getAsInt();
        NoteDrafts.Draft modifiee = garde(
                "{\"a\":\"noteDraft\",\"note\":" + k + ",\"part\":0,\"parts\":1,\"text\":\"Courses et sel\"}",
                refs).orElseThrow().draft();
        assertEquals(new NoteDrafts.Draft(id, "Courses", "Courses et sel"), modifiee);
        StoreRefs neuve = new StoreRefs();
        JsonObject rendu = StoreBridgeMessages.draft(modifiee, neuve, 2000);
        assertEquals("NOTE_DRAFT", rendu.get("kind").getAsString());
        assertEquals("Courses", rendu.get("original").getAsString());
        assertEquals("Courses et sel", rendu.get("text").getAsString());
        assertFalse(UUID_ECRIT.matcher(rendu.toString()).find(), "aucun UUID dans la page");
        // La page neuve continue d'écrire sous le numéro reçu.
        assertEquals(modifiee, garde("{\"a\":\"noteDraft\",\"note\":" + rendu.get("k").getAsInt()
                + ",\"part\":0,\"parts\":1,\"text\":\"Courses et sel\"}", neuve).orElseThrow().draft());
        assertTrue(garde("{\"a\":\"noteDraftDrop\"}", refs).orElseThrow().draft() == null);
    }

    @Test
    void unBrouillonMalFormeOuDUneNoteInconnueEstRefuse() {
        StoreRefs refs = new StoreRefs();
        for (String json : List.of("{\"a\":\"noteDraft\",\"note\":9,\"part\":0,\"parts\":1,\"text\":\"x\"}",
                "{\"a\":\"noteDraft\",\"note\":0,\"part\":1,\"parts\":2,\"text\":\"x\"}",
                "{\"a\":\"noteDraft\",\"note\":0,\"part\":0,\"parts\":1}",
                "{\"a\":\"noteDraftDrop\",\"note\":1}")) {
            assertTrue(garde(json, refs).isEmpty(), json);
        }
    }
}
