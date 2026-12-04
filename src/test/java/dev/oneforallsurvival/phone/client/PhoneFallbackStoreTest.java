package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Art;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Words;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket.Action;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Issue;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** L'App Store, les Notes, les Annonces et la Carte au repli (lot T5, tâche 13) : règles sans écran. */
class PhoneFallbackStoreTest {

    static final int LH = 9;
    static final ToIntFunction<String> WIDTH = s -> 6 * s.length();

    /** Un écran de papier : ce que l'appli demande est noté. */
    static final class Ecran implements PhoneFallbackApp.Host {
        long now = 1000L;
        List<String> installed = new ArrayList<>();
        final List<String> opened = new ArrayList<>();
        final List<String> written = new ArrayList<>();
        int homes;
        int bottoms;
        boolean atBottom = true;
        int kept;

        @Override public int session() { return 7; }
        @Override public long millis() { return now; }
        @Override public long serverNow() { return 1_800_000_000_000L + now; }
        @Override public int zoneOffsetSeconds() { return 3600; }
        @Override public void changed() {}
        @Override public void top() {}
        @Override public void bottom() { bottoms++; }
        @Override public boolean atBottom() { return atBottom; }
        @Override public void keepFromEnd() { kept++; }
        @Override public void home() { homes++; }
        @Override public List<String> installed() { return installed; }
        @Override public void open(String page) { opened.add(page); }
        @Override public void write(String number) { written.add(number); }
    }

    static List<Btn> buttons(PhoneFallbackSheet sheet) {
        List<Btn> out = new ArrayList<>();
        for (var block : concat(sheet)) {
            if (block instanceof PhoneFallbackSheet.Buttons b) {
                out.addAll(b.buttons());
            }
        }
        sheet.foot().forEach(out::addAll);
        return out;
    }

    private static List<PhoneFallbackSheet.Block> concat(PhoneFallbackSheet sheet) {
        List<PhoneFallbackSheet.Block> all = new ArrayList<>(sheet.head());
        all.addAll(sheet.body());
        if (sheet.pinned() != null) {
            all.add(sheet.pinned());
        }
        return all;
    }

    static Btn button(PhoneFallbackApp app, String id) {
        return buttons(app.sheet()).stream().filter(b -> b.id().equals(id)).findFirst().orElse(null);
    }

    static void press(PhoneFallbackApp app, String id) {
        Btn b = button(app, id);
        assertNotNull(b, "pas de bouton " + id);
        assertTrue(b.active(), "bouton inactif : " + id);
        b.press().run();
    }

    static Field field(PhoneFallbackApp app, String id) {
        return concat(app.sheet()).stream().filter(b -> b instanceof Field f && f.id().equals(id))
                .map(b -> (Field) b).findFirst().orElse(null);
    }

    /** La clé de langue d'un texte traduit (la première, pour un assemblage), ou le texte littéral. */
    static String key(Component c) {
        if (c.getContents() instanceof TranslatableContents t) {
            return t.getKey().replace(PhoneFallbackApp.KEY, "");
        }
        return c.getString();
    }

    static List<String> words(PhoneFallbackApp app) {
        return concat(app.sheet()).stream().filter(b -> b instanceof Words).map(b -> key(((Words) b).text())).toList();
    }

    // --- Mise en page ------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 360", "1920, 1080"})
    void laFeuilleTientDansLeTelephoneEtDefile(int w, int h) {
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(w, h), LH);
        List<PhoneFallbackSheet.Block> body = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            body.add(PhoneFallbackSheet.text(Component.literal("une ligne de texte assez longue " + i), 0));
            body.add(PhoneFallbackSheet.row(Btn.of("b" + i, Component.literal("Ouvrir"), () -> {})));
        }
        PhoneFallbackSheet sheet = new PhoneFallbackSheet(
                List.of(PhoneFallbackSheet.title(Component.literal("App Store"))), body,
                List.of(List.of(Btn.of("home", Component.literal("Accueil"), () -> {}))));
        int scroll = 0;
        List<String> seen = new ArrayList<>();
        while (true) {
            PhoneFallbackSheet.Layout layout = sheet.place(zone, LH, WIDTH, scroll);
            for (PhoneFallbackSheet.Placed p : layout.placed()) {
                Rect r = p.rect();
                assertTrue(r.x() >= zone.x() && r.x() + r.width() <= zone.x() + zone.width()
                        && r.y() >= zone.y() && r.y() + r.height() <= zone.y() + zone.height(), "dehors : " + r);
                if (p instanceof PhoneFallbackSheet.Press b) {
                    seen.add(b.button().id());
                }
            }
            assertNotNull(layout.track(), "la liste défile : une barre");
            assertTrue(layout.track().x() >= zone.x() + zone.width(), "la barre dans la marge");
            if (scroll >= layout.maxScroll()) {
                break;
            }
            scroll += layout.rowStep();
        }
        for (int i = 0; i < 40; i++) {
            assertTrue(seen.contains("b" + i), "jamais montré : b" + i);
        }
    }

    @Test
    void unTexteDeJoueurPasseALaLigneSansRienPerdre() {
        assertEquals(List.of("ab cd", "ef", "", "ghijk", "lm"),
                PhoneFallbackSheet.lines("ab cd ef\n\nghijklm", 30, WIDTH));
    }

    @Test
    void leChampAPlusieursLignesGardeLaPlaceDuCompte() {
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(320, 240), LH);
        PhoneFallbackSheet sheet = new PhoneFallbackSheet(List.of(), List.of(
                new Field("a", "", 100, Component.empty(), true, true, v -> {})),
                List.of(List.of(Btn.of("ok", Component.literal("OK"), () -> {}))));
        PhoneFallbackSheet.Layout layout = sheet.place(zone, LH, WIDTH, 0);
        Rect box = layout.placed().stream().filter(p -> p instanceof PhoneFallbackSheet.Input).findFirst()
                .orElseThrow().rect();
        Rect ok = layout.placed().get(0).rect();
        assertEquals(0, layout.maxScroll(), "rien à défiler");
        assertTrue(box.y() + box.height() + PhoneFallbackSheet.counter(LH) <= ok.y(), "le compte sur « OK »");
        assertTrue(box.height() > zone.height() / 2, "le champ prend la place : " + box.height());
    }

    // --- App Store ---------------------------------------------------------------------------------------------

    private static PhoneStoreStatePacket.Body catalogue(Issue issue, boolean installed, long price) {
        return PhoneStoreStatePacket.catalogue(issue,
                List.of(new PhoneStoreStatePacket.App(StoreApp.NOTES, price, installed, installed))).body();
    }

    private static PhoneStoreStatePacket.Body outcome(Action action, Issue issue, String app) {
        return PhoneStoreStatePacket.outcome(action, issue, null, app).body();
    }

    @Test
    void unSecondToucherNAchetePasDeuxFois() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        assertEquals(Action.CATALOGUE, sent.get(0).action());
        store.accept(catalogue(Issue.OK, false, 50));
        Btn get = button(store, "store-get-notes");
        get.press().run();
        get.press().run(); // le bouton d'avant la reconstruction, touché deux fois de suite
        assertEquals(1, sent.stream().filter(p -> p.action() == Action.BUY).count(), "un seul achat");
        assertEquals(50L, sent.get(1).price(), "le prix affiché");
        assertFalse(button(store, "store-get-notes").active(), "en route : inactif");
        // La réponse arrive avant la fin de la seconde : le catalogue n'est redemandé qu'à sa fin.
        store.accept(outcome(Action.BUY, Issue.OK, "notes"));
        assertEquals(2, sent.size());
        ecran.now += PhoneFallbackStore.BAR_MS;
        store.tick();
        assertEquals(Action.CATALOGUE, sent.get(2).action());
        ecran.installed.add("notes");
        store.accept(catalogue(Issue.OK, true, 50));
        press(store, "store-open-notes");
        assertEquals(List.of("notes"), ecran.opened);
    }

    @Test
    void leRefusSeDitEtLePrixSeRedemande() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        store.accept(catalogue(Issue.OK, false, 50));
        press(store, "store-get-notes");
        store.accept(outcome(Action.BUY, Issue.PRICE_CHANGED, "notes"));
        assertEquals(List.of("store.buy_failed", "issue.price_changed"), words(store));
        assertEquals(Action.CATALOGUE, sent.get(sent.size() - 1).action());
        press(store, "ask-0");
        assertNotNull(button(store, "store-get-notes"));
    }

    @Test
    void desinstallerSeConfirmeEtUneAppliRetireeResteMontree() {
        Ecran ecran = new Ecran();
        ecran.installed.add("carte");
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        store.accept(catalogue(Issue.OK, false, 50));
        assertTrue(words(store).contains("store.retired"), words(store).toString());
        press(store, "store-del-map");
        assertEquals(1, sent.size(), "rien avant la confirmation");
        press(store, "ask-1");
        assertEquals(Action.UNINSTALL, sent.get(1).action());
        assertEquals("carte", sent.get(1).first());
    }

    @Test
    void sansReseauLeMagasinNAcheteRienEtLeSilenceSeDit() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        ecran.now += PhoneFallbackApp.WAIT_MS;
        store.tick();
        assertTrue(words(store).contains("silent"), words(store).toString());
        store.accept(catalogue(Issue.OK, false, 50));
        store.accept(PhoneStoreStatePacket.catalogue(Issue.NO_NETWORK, List.of()).body());
        assertTrue(words(store).contains("issue.no_network"));
        assertFalse(button(store, "store-get-notes").active(), "la dernière liste reste, grisée");
    }

    @Test
    void ouvertSansReseauLesApplisInstalleesSeDesinstallent() {
        Ecran ecran = new Ecran();
        ecran.installed.add("carte");
        ecran.installed.add("notes");
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        store.accept(PhoneStoreStatePacket.catalogue(Issue.NO_NETWORK, List.of()).body());
        assertTrue(words(store).contains("issue.no_network"));
        assertTrue(words(store).contains("store.installed"), words(store).toString());
        assertFalse(words(store).contains("store.retired"), "hors réseau, on ne sait pas si elle est retirée");
        assertNotNull(button(store, "store-open-notes"));
        press(store, "store-del-notes");
        press(store, "ask-1");
        assertEquals(Action.UNINSTALL, sent.get(sent.size() - 1).action());
        store.accept(outcome(Action.UNINSTALL, Issue.OK, "notes"));
        ecran.installed.remove("notes");
        store.tick();
        store.accept(PhoneStoreStatePacket.catalogue(Issue.NO_NETWORK, List.of()).body());
        assertNull(button(store, "store-del-notes"));
        assertNotNull(button(store, "store-del-map"));
    }

    @Test
    void reseauPerduLaLigneDesinstalleeNeRestePasInstallee() {
        Ecran ecran = new Ecran();
        ecran.installed.add("notes");
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackStore store = new PhoneFallbackStore(ecran, sent::add, p -> p + " c");
        store.enter();
        store.accept(catalogue(Issue.OK, true, 50));
        store.accept(PhoneStoreStatePacket.catalogue(Issue.NO_NETWORK, List.of()).body());
        press(store, "store-del-notes");
        press(store, "ask-1");
        store.accept(outcome(Action.UNINSTALL, Issue.OK, "notes"));
        ecran.installed.clear(); // le serveur redit ce qui est installé
        store.tick();
        store.accept(PhoneStoreStatePacket.catalogue(Issue.NO_NETWORK, List.of()).body());
        assertNull(button(store, "store-del-notes"), "la ligne reste installée");
        assertNull(button(store, "store-open-notes"));
        assertTrue(words(store).contains("store.owned"), words(store).toString());
        assertFalse(button(store, "store-get-notes").active(), "réinstaller demande le réseau");
    }

    // --- Notes -------------------------------------------------------------------------------------------------

    private static PhoneFallbackNotes notes(Ecran ecran, List<PhoneStoreActionPacket> sent, UUID id) {
        PhoneFallbackNotes notes = new PhoneFallbackNotes(ecran, sent::add, () -> 2000);
        notes.enter();
        notes.accept(PhoneStoreStatePacket.notes(Issue.OK,
                List.of(new PhoneStoreStatePacket.Summary(id, "Courses", 12, 0L))).body());
        return notes;
    }

    @Test
    void uneNoteSOuvreSEcritEtSEnregistre() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        UUID id = UUID.randomUUID();
        PhoneFallbackNotes notes = notes(ecran, sent, id);
        assertNull(button(notes, "nt-row-1").label().getString().contains(id.toString()) ? "uuid" : null);
        press(notes, "nt-row-1");
        assertNull(field(notes, "nt-input"), "pas de champ tant que la note n'est pas là");
        notes.accept(PhoneStoreStatePacket.note(Issue.OK, id, "Courses\npain", 0L).body());
        field(notes, "nt-input").change().accept("Courses\n\tpain et sel");
        press(notes, "nt-save");
        PhoneStoreActionPacket save = sent.get(sent.size() - 1);
        assertEquals(Action.NOTES_SAVE, save.action());
        assertEquals(id, save.id());
        assertEquals("Courses\n pain et sel", save.second());
        assertFalse(button(notes, "nt-save").active(), "un envoi à la fois");
        notes.accept(outcome(Action.NOTES_SAVE, Issue.OK, ""));
        assertFalse(notes.editing());
        assertEquals(Action.NOTES_LIST, sent.get(sent.size() - 1).action());
    }

    @Test
    void quitterUneNoteChangeeDemandeEtSupprimerAussi() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        UUID id = UUID.randomUUID();
        PhoneFallbackNotes notes = notes(ecran, sent, id);
        press(notes, "nt-add");
        field(notes, "nt-input").change().accept("brouillon");
        press(notes, "nt-back");
        press(notes, "ask-0"); // « Continuer »
        assertEquals("brouillon", field(notes, "nt-input").value());
        press(notes, "nt-back");
        press(notes, "ask-1"); // « Abandonner »
        assertFalse(notes.editing());
        press(notes, "nt-row-1");
        notes.accept(PhoneStoreStatePacket.note(Issue.OK, id, "x", 0L).body());
        int before = sent.size();
        press(notes, "nt-delete");
        assertEquals(before, sent.size(), "rien avant la confirmation");
        press(notes, "ask-1");
        assertEquals(Action.NOTES_DELETE, sent.get(before).action());
    }

    @Test
    void uneNoteVideNePartPasEtUnRefusSeDit() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackNotes notes = notes(ecran, sent, UUID.randomUUID());
        press(notes, "nt-add");
        int before = sent.size();
        field(notes, "nt-input").change().accept("  \n ");
        press(notes, "nt-save");
        assertEquals(before, sent.size());
        assertTrue(words(notes).contains("notes.empty_text"));
        field(notes, "nt-input").change().accept("a");
        press(notes, "nt-save");
        notes.accept(outcome(Action.NOTES_SAVE, Issue.LIMIT, ""));
        assertEquals(List.of("notes.save_failed", "notes.limit"), words(notes));
        press(notes, "ask-0");
        assertEquals("a", field(notes, "nt-input").value(), "le texte refusé reste");
    }

    /** La case d'un brouillon, comme celle que le client tient pour un téléphone. */
    private static NoteDrafts.Slot slot(NoteDrafts drafts, NoteDrafts.Key key) {
        return new NoteDrafts.Slot() {
            @Override
            public java.util.Optional<NoteDrafts.Draft> get() {
                return drafts.get(key);
            }

            @Override
            public void keep(NoteDrafts.Draft draft) {
                drafts.keep(key, draft);
            }
        };
    }

    @Test
    void leBrouillonRevientQuandLeTelephoneEstRessortiEtSeulementSurLui() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        NoteDrafts drafts = new NoteDrafts();
        NoteDrafts.Key cle = new NoteDrafts.Key(UUID.randomUUID(), UUID.randomUUID(), "OWNER:Maëlle");
        PhoneFallbackNotes notes = new PhoneFallbackNotes(ecran, sent::add, () -> 2000, slot(drafts, cle));
        notes.enter();
        press(notes, "nt-add");
        field(notes, "nt-input").change().accept("à ne pas perdre");
        notes.leave(); // le téléphone se range : l'écran est jeté
        int before = sent.size();
        PhoneFallbackNotes revenu = new PhoneFallbackNotes(ecran, sent::add, () -> 2000, slot(drafts, cle));
        revenu.enter();
        assertEquals("à ne pas perdre", field(revenu, "nt-input").value());
        assertEquals(before, sent.size(), "rien n'est demandé au serveur");
        PhoneFallbackNotes ailleurs = new PhoneFallbackNotes(ecran, sent::add, () -> 2000,
                slot(drafts, new NoteDrafts.Key(cle.player(), UUID.randomUUID(), cle.whose())));
        ailleurs.enter();
        assertFalse(ailleurs.editing(), "un autre téléphone ne le voit pas");
        press(revenu, "nt-save");
        assertEquals("à ne pas perdre", sent.get(sent.size() - 1).second());
        assertTrue(drafts.get(cle).isPresent(), "gardé tant que le serveur n'a pas dit oui");
        revenu.accept(outcome(Action.NOTES_SAVE, Issue.OK, ""));
        assertTrue(drafts.get(cle).isEmpty());
    }

    @Test
    void unBrouillonDUneNoteExistanteSAbandonneOuSEffaceQuandRienNeChange() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        NoteDrafts drafts = new NoteDrafts();
        NoteDrafts.Key cle = new NoteDrafts.Key(UUID.randomUUID(), UUID.randomUUID(), "OWNER:Maëlle");
        UUID id = UUID.randomUUID();
        PhoneFallbackNotes notes = new PhoneFallbackNotes(ecran, sent::add, () -> 2000, slot(drafts, cle));
        notes.enter();
        notes.accept(PhoneStoreStatePacket.notes(Issue.OK,
                List.of(new PhoneStoreStatePacket.Summary(id, "Courses", 12, 0L))).body());
        press(notes, "nt-row-1");
        notes.accept(PhoneStoreStatePacket.note(Issue.OK, id, "Courses", 0L).body());
        field(notes, "nt-input").change().accept("Courses et sel");
        assertEquals(new NoteDrafts.Draft(id, "Courses", "Courses et sel"), drafts.get(cle).orElseThrow());
        field(notes, "nt-input").change().accept("Courses");
        assertTrue(drafts.get(cle).isEmpty(), "revenu au texte gardé");
        field(notes, "nt-input").change().accept("autre");
        press(notes, "nt-back");
        press(notes, "ask-1"); // « Abandonner »
        assertTrue(drafts.get(cle).isEmpty(), "abandonné");
    }

    // --- Annonces ----------------------------------------------------------------------------------------------

    private static PhoneStoreStatePacket.Ad ad(UUID id, boolean mine, boolean number) {
        return new PhoneStoreStatePacket.Ad(id, "Maëlle", "Vends <b>pain</b>", "frais", "2 argent", number, 0L, mine);
    }

    private static PhoneFallbackAds ads(Ecran ecran, List<PhoneStoreActionPacket> sent) {
        PhoneFallbackAds ads = new PhoneFallbackAds(ecran, sent::add, () -> 3, () -> 7);
        ads.enter();
        return ads;
    }

    @Test
    void contacterOuvreLeFilDuNumeroSeulementPourSonAnnonce() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackAds ads = ads(ecran, sent);
        UUID id = UUID.randomUUID();
        ads.accept(PhoneStoreStatePacket.ads(Issue.OK, false, null, List.of(ad(id, false, true))).body());
        assertTrue(words(ads).contains("Vends <b>pain</b>"), "le texte d'un joueur tel quel");
        press(ads, "ad-contact-1");
        ads.accept(PhoneStoreStatePacket.contact(Issue.OK, UUID.randomUUID(), "06 11 22 33 44").body());
        assertTrue(ecran.written.isEmpty(), "le numéro d'une autre annonce");
        ads.accept(PhoneStoreStatePacket.contact(Issue.OK, id, "06 11 22 33 44").body());
        assertEquals(List.of("0611223344"), ecran.written);
    }

    @Test
    void publierDemandeUnTitreEtLaLimiteSeDit() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackAds ads = ads(ecran, sent);
        ads.accept(PhoneStoreStatePacket.ads(Issue.OK, false, null, List.of()).body());
        press(ads, "ad-add");
        press(ads, "ad-post");
        assertEquals(1, sent.size());
        assertTrue(words(ads).contains("ads.need_title"));
        field(ads, "ad-title").change().accept(" Pain ");
        press(ads, "ad-number");
        press(ads, "ad-post");
        PhoneStoreActionPacket post = sent.get(1);
        assertEquals("Pain", post.first());
        assertTrue(post.flag(), "numéro joint");
        ads.accept(outcome(Action.ADS_POST, Issue.LIMIT, ""));
        assertEquals(List.of("ads.post_failed", "ads.limit"), words(ads));
    }

    @Test
    void laReponseDUnOngletQuitteEstIgnoreeEtRetirerSeConfirme() {
        Ecran ecran = new Ecran();
        List<PhoneStoreActionPacket> sent = new ArrayList<>();
        PhoneFallbackAds ads = ads(ecran, sent);
        press(ads, "ad-tab-mine");
        ads.accept(PhoneStoreStatePacket.ads(Issue.OK, false, null, List.of(ad(UUID.randomUUID(), false, true))).body());
        assertNull(button(ads, "ad-contact-1"));
        UUID id = UUID.randomUUID();
        ads.accept(PhoneStoreStatePacket.ads(Issue.OK, true, null, List.of(ad(id, true, true))).body());
        press(ads, "ad-del-1");
        press(ads, "ask-1");
        assertEquals(Action.ADS_DELETE, sent.get(sent.size() - 1).action());
        assertEquals(id, sent.get(sent.size() - 1).id());
    }

    // --- Carte -------------------------------------------------------------------------------------------------

    private static PhoneStoreStatePacket.Antenna antenna(String dim, int x, int z) {
        return new PhoneStoreStatePacket.Antenna("Île Télécom", dim, x, 64, z, MapService.State.UP);
    }

    private static PhoneStoreStatePacket.MapPart part(int part, int parts, List<PhoneStoreStatePacket.Antenna> list) {
        return (PhoneStoreStatePacket.MapPart) PhoneStoreStatePacket.map(Issue.OK, true, 200, "a", 0, 64, 0, part,
                parts, list).body();
    }

    @Test
    void laCarteAttendToutesSesPartiesEtTrieLesProches() {
        PhoneFallbackMap map = new PhoneFallbackMap(new Ecran(), p -> {});
        map.enter();
        map.accept(part(0, 2, List.of(antenna("a", 500, 0), antenna("b", 1, 1))));
        assertNull(map.data(), "pas entière");
        map.accept(part(1, 2, List.of(antenna("a", 0, -3))));
        assertEquals(2, map.data().antennas().size());
        assertEquals(-3, map.data().antennas().get(0).z(), "la plus proche d'abord");
        assertEquals(1, map.data().elsewhere());
        assertTrue(concat(map.sheet()).stream().anyMatch(b -> b instanceof Art));
    }

    @Test
    void leNordEstEnHautEtLeCarreTientLesPortees() {
        assertEquals(0, PhoneFallbackMap.side(0, -10));
        assertEquals(2, PhoneFallbackMap.side(10, 0));
        assertEquals(4, PhoneFallbackMap.side(0, 10));
        assertEquals(7, PhoneFallbackMap.side(-10, -10));
        PhoneFallbackMap.Data data = new PhoneFallbackMap.Data(true, 200, 0, 0, List.of(antenna("a", 100, -300)), 1, 0);
        PhoneFallbackMap.Square s = PhoneFallbackMap.square(data);
        assertTrue(s.across(300, 100) <= 100 && s.across(-100, 100) >= 0, "la portée tient en largeur");
        assertTrue(s.down(-500, 100) >= 0 && s.down(0, 100) <= 100, "et en hauteur");
        assertTrue(s.down(-300, 100) < s.down(0, 100), "le nord en haut");
        assertEquals("map.far", key(PhoneFallbackMap.where(data, antenna("a", 100, -300))));
    }

    // --- Accueil -----------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void lAccueilTientLesApplisSousLeMessage(int w, int h) {
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(w, h), LH);
        List<String> tiles = List.of("store", "echo", "shadow", "notes", "ads", "map");
        PhoneFallbackLayout.Home home = PhoneFallbackLayout.home(zone, LH, true, true, tiles);
        List<Rect> all = new ArrayList<>(home.tiles().values());
        all.addAll(List.of(home.antenna(), home.camera(), home.photos(), home.messages(), home.phone(),
                home.settings()));
        assertEquals(6, home.tiles().size());
        for (int i = 0; i < all.size(); i++) {
            Rect a = all.get(i);
            assertTrue(a.height() >= PhoneFallbackLayout.MIN_ROW, "trop bas : " + a);
            assertTrue(a.y() >= zone.y() + PhoneFallbackLayout.homeText(zone, LH), "sur le texte : " + a);
            assertTrue(a.y() + a.height() <= zone.y() + zone.height(), "dehors : " + a);
            for (int j = 0; j < i; j++) {
                Rect b = all.get(j);
                assertFalse(a.x() < b.x() + b.width() && b.x() < a.x() + a.width() && a.y() < b.y() + b.height()
                        && b.y() < a.y() + a.height(), "chevauchement " + a + " " + b);
            }
        }
    }
}
