package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.button;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.press;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.words;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Entry;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Issue;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Line;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import org.junit.jupiter.params.provider.CsvSource;

/** Ombre au repli (lot T5, tâche 13) : règles sans écran, dont l'anonymat. */
class PhoneFallbackShadowTest {

    private final PhoneFallbackStoreTest.Ecran screen = new PhoneFallbackStoreTest.Ecran();
    private final List<PhoneShadowActionPacket> sent = new ArrayList<>();
    private final PhoneFallbackShadow shadow = new PhoneFallbackShadow(screen, sent::add, () -> 280, () -> 24);

    private PhoneShadowActionPacket last() {
        return sent.get(sent.size() - 1);
    }

    private void home(String pseudo, Entry... channels) {
        shadow.accept(PhoneShadowStatePacket.home(Issue.OK, pseudo, List.of(channels)).body());
    }

    private void channel(Issue issue, UUID before, Line... lines) {
        shadow.accept(PhoneShadowStatePacket.channel(issue, "quai", "quai", before, List.of(lines)).body());
    }

    private void outcome(Action action, Issue issue, UUID message) {
        shadow.accept(PhoneShadowStatePacket.outcome(action, issue, "quai", "quai", message).body());
    }

    private static Line line(String pseudo, String text) {
        return new Line(UUID.randomUUID(), pseudo, text, 1_800_000_000_000L, false);
    }

    /** Un champ de la feuille, celui épinglé au pied compris. */
    private Field field(String id) {
        PhoneFallbackSheet sheet = shadow.sheet();
        if (sheet.pinned() != null && sheet.pinned().id().equals(id)) {
            return sheet.pinned();
        }
        return PhoneFallbackStoreTest.field(shadow, id);
    }

    private void type(String id, String value) {
        field(id).change().accept(value);
    }

    private void inChannel(Line... lines) {
        shadow.enter();
        home("Corbeau", new Entry("quai", "quai", true));
        press(shadow, "om-row-0");
        channel(Issue.OK, null, lines);
    }

    @Test
    void sansPseudoOnLeChoisitEtLeRefusSeDit() {
        shadow.enter();
        assertEquals(Action.OPEN, last().action());
        assertEquals("", last().channel());
        assertTrue(words(shadow).contains("loading"));
        home("");
        assertNotNull(field("om-pseudo"));
        sent.clear();
        press(shadow, "om-pseudo-ok");
        assertTrue(sent.isEmpty(), "rien à envoyer");
        type("om-pseudo", "  Corbeau ");
        press(shadow, "om-pseudo-ok");
        assertEquals(Action.PSEUDO, last().action());
        assertEquals("Corbeau", last().text());
        assertFalse(button(shadow, "om-pseudo-ok").active(), "un geste à la fois");
        outcome(Action.PSEUDO, Issue.UNAVAILABLE, null);
        assertTrue(words(shadow).contains("shadow.unavailable"));
        assertEquals("  Corbeau ", field("om-pseudo").value());
        press(shadow, "om-pseudo-ok");
        outcome(Action.PSEUDO, Issue.INVALID, null);
        assertTrue(words(shadow).contains("shadow.bad_pseudo"));
        press(shadow, "om-pseudo-ok");
        outcome(Action.PSEUDO, Issue.OK, null);
        home("Corbeau");
        assertTrue(words(shadow).contains("shadow.me"));
        assertTrue(words(shadow).contains("shadow.none"));
    }

    @Test
    void rejoindreOuvreLeCanalEtEntreeVautLeBouton() {
        shadow.enter();
        home("Corbeau");
        type("om-channel", "quai");
        sent.clear();
        assertTrue(shadow.submit("om-channel"));
        shadow.submit("om-channel");
        assertEquals(1, sent.size(), "un geste à la fois");
        assertEquals(Action.JOIN, last().action());
        outcome(Action.JOIN, Issue.INVALID, null);
        assertTrue(words(shadow).contains("shadow.bad_channel"));
        press(shadow, "om-join");
        outcome(Action.JOIN, Issue.OK, null);
        assertEquals(PhoneFallbackShadow.View.CHANNEL, shadow.view());
        assertEquals(Action.OPEN, last().action());
        assertEquals("quai", last().channel());
        channel(Issue.OK, null);
        assertTrue(words(shadow).contains("shadow.silence"));
    }

    @Test
    void leCanalNeMontreQueDesPseudosEtLesTextesTelsQuels() {
        Line a = line("Renard", "<b>ici</b> %s §c");
        inChannel(a);
        assertTrue(words(shadow).contains("<b>ici</b> %s §c"));
        String all = shadow.sheet().toString();
        assertFalse(all.contains(a.id().toString()), "aucun identifiant");
        assertFalse(shadow.sheet().toString().contains("Maëlle"));
        assertTrue(screen.bottoms > 0, "le plus récent, en bas, est montré");
    }

    @Test
    void envoyerGardeLeMessageRefuseEtVideLeMessagePris() {
        inChannel();
        type("om-input", "rendez-vous");
        sent.clear();
        assertTrue(shadow.submit("om-input"));
        assertEquals(Action.SEND, last().action());
        assertEquals("quai", last().channel());
        assertEquals("rendez-vous", last().text());
        outcome(Action.SEND, Issue.TOO_FAST, null);
        assertEquals("rendez-vous", field("om-input").value());
        assertTrue(words(shadow).contains("shadow.too_fast"));
        press(shadow, "om-send");
        outcome(Action.SEND, Issue.OK, UUID.randomUUID());
        assertEquals("", field("om-input").value());
        assertEquals(Action.OPEN, last().action());
    }

    @Test
    void sansReseauLesMessagesRestentEtRienNePart() {
        inChannel(line("Renard", "gardé"));
        shadow.reach();
        channel(Issue.NO_NETWORK, null);
        assertTrue(words(shadow).contains("gardé"));
        assertTrue(words(shadow).contains("issue.no_network"));
        assertFalse(button(shadow, "om-send").active());
        type("om-input", "x");
        sent.clear();
        shadow.submit("om-input");
        assertTrue(sent.isEmpty());
    }

    @Test
    void lesMessagesPrecedentsSeMettentDevant() {
        Line[] full = new Line[100];
        for (int i = 0; i < full.length; i++) {
            full[i] = line("Renard", "m" + i);
        }
        inChannel(full);
        press(shadow, "om-more");
        assertEquals(full[0].id(), last().before());
        int bottoms = screen.bottoms;
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(427, 240), 9);
        PhoneFallbackSheet.Layout read = shadow.sheet().place(zone, 9, s -> 6 * s.length(), 0);
        int fromEnd = read.maxScroll(); // on lit tout en haut, là où est « Messages précédents »
        assertEquals(0, screen.kept);
        channel(Issue.OK, full[0].id(), line("Renard", "avant"), full[0]);
        assertEquals(1, screen.kept, "la lecture se garde");
        PhoneFallbackSheet.Layout after = shadow.sheet().placeFromEnd(zone, 9, s -> 6 * s.length(), fromEnd);
        assertEquals(fromEnd, after.maxScroll() - after.scroll(), "à la même distance de la fin");
        assertTrue(after.scroll() > 0, "les anciens sont au-dessus, pas sous les yeux");
        List<String> shown = words(shadow);
        assertTrue(shown.indexOf("avant") < shown.indexOf("m0"));
        assertEquals(1, shown.stream().filter("m0"::equals).count(), "pas de doublon");
        assertEquals(bottoms, screen.bottoms, "on ne saute pas en bas");
        assertNull(button(shadow, "om-more"));
    }

    @Test
    void unMessageNouveauSousLesYeuxSeRedemandeAilleursIlMarqueLeCanal() {
        inChannel();
        sent.clear();
        shadow.accept(PhoneShadowStatePacket.fresh("quai").body());
        assertEquals(1, sent.size());
        press(shadow, "om-back");
        home("Corbeau", new Entry("quai", "quai", false));
        assertFalse(button(shadow, "om-row-0").lit());
        sent.clear();
        shadow.accept(PhoneShadowStatePacket.fresh("quai").body());
        assertTrue(sent.isEmpty());
        assertTrue(button(shadow, "om-row-0").lit());
    }

    @Test
    void quitterSeConfirme() {
        inChannel();
        sent.clear();
        press(shadow, "om-leave");
        assertTrue(sent.isEmpty());
        press(shadow, "ask-1");
        assertEquals(Action.LEAVE, last().action());
        outcome(Action.LEAVE, Issue.OK, null);
        assertEquals(PhoneFallbackShadow.View.HOME, shadow.view());
        assertTrue(words(shadow).contains("shadow.left"));
        assertNull(button(shadow, "om-row-0"));
    }

    @Test
    void unMessageRetireDisparaitEtUnCanalFermeRamene() {
        Line a = line("Renard", "à retirer");
        inChannel(a);
        shadow.accept(PhoneShadowStatePacket.removed("quai", a.id()).body());
        assertFalse(words(shadow).contains("à retirer"));
        shadow.accept(PhoneShadowStatePacket.closed("quai").body());
        assertEquals(PhoneFallbackShadow.View.HOME, shadow.view());
        assertTrue(words(shadow).contains("shadow.closed"));
    }

    @Test
    void nEtantPlusMembreOnRevientAuxCanaux() {
        inChannel();
        sent.clear();
        channel(Issue.NOT_MEMBER, null);
        assertEquals(PhoneFallbackShadow.View.HOME, shadow.view());
        assertEquals("", last().channel());
        assertTrue(words(shadow).contains("shadow.not_member"));
    }

    @Test
    void leSilenceDUnGesteSeDit() {
        inChannel();
        type("om-input", "allô");
        press(shadow, "om-send");
        screen.now += PhoneFallbackApp.WAIT_MS;
        shadow.tick();
        assertTrue(words(shadow).contains("shadow.no_reply"));
        assertTrue(button(shadow, "om-send").active());
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 360", "1920, 1080"})
    void leChampDuCanalTientAuDessusDesBoutons(int w, int h) {
        inChannel(line("Renard", "bonjour"));
        Rect inner = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(w, h), PhoneFallbackStoreTest.LH);
        PhoneFallbackSheet.Layout layout = shadow.sheet().place(inner, PhoneFallbackStoreTest.LH,
                PhoneFallbackStoreTest.WIDTH, 0);
        Rect input = layout.placed().stream().filter(p -> p instanceof PhoneFallbackSheet.Input).findFirst()
                .orElseThrow().rect();
        assertTrue(input.y() >= layout.body().y() + layout.body().height(), "sous le corps");
        for (PhoneFallbackSheet.Placed p : layout.placed()) {
            Rect r = p.rect();
            assertTrue(r.y() >= inner.y() && r.y() + r.height() <= inner.y() + inner.height(), "dans le cadre : " + p);
            if (p instanceof PhoneFallbackSheet.Press b && b.button().id().equals("om-send")) {
                assertTrue(r.y() >= input.y() + input.height(), "le bouton sous le champ");
            }
        }
        assertTrue(layout.body().height() > 0);
    }
}
