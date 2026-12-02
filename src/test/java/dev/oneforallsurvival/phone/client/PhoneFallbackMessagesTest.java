package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Chat;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Line;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Lot T3, tâche 10 : l'application Messages du repli sans Minecraft (bulles à la ligne, défilement, ce que le champ peut
 * envoyer, mise en page des écrans) et le JSON passé à la page.
 */
class PhoneFallbackMessagesTest {

    /** Une police à chasse fixe : 6 px par unité UTF-16. */
    private static final ToIntFunction<String> W = s -> s.length() * 6;
    private static final int LH = 9;

    // ---------------------------------------------------------------------------------------------
    // Saisie et limites
    // ---------------------------------------------------------------------------------------------

    @Test
    void ceQueLeChampPeutEnvoyer() {
        assertFalse(PhoneFallbackMessages.canSend(null));
        assertFalse(PhoneFallbackMessages.canSend(""));
        assertFalse(PhoneFallbackMessages.canSend("   \n "));
        assertTrue(PhoneFallbackMessages.canSend("a"));
        assertTrue(PhoneFallbackMessages.canSend("a".repeat(MessageRules.MAX_TEXT)));
        assertFalse(PhoneFallbackMessages.canSend("a".repeat(MessageRules.MAX_TEXT + 1)));
        assertEquals(280, MessageRules.MAX_TEXT, "la page et le repli bornent comme le serveur");
    }

    @Test
    void laLimiteCoupeSansCouperUnCaractere() {
        assertEquals("", PhoneFallbackMessages.limit(null));
        assertEquals("abc", PhoneFallbackMessages.limit("abc"));
        assertEquals(MessageRules.MAX_TEXT, PhoneFallbackMessages.limit("a".repeat(900)).length());
        String emoji = "a".repeat(MessageRules.MAX_TEXT - 1) + "😀";
        assertEquals("a".repeat(MessageRules.MAX_TEXT - 1), PhoneFallbackMessages.limit(emoji));
    }

    // ---------------------------------------------------------------------------------------------
    // Bulles
    // ---------------------------------------------------------------------------------------------

    @Test
    void leTexteSeMetALaLigneEntreLesMots() {
        assertEquals(List.of("bonjour le", "monde"), PhoneFallbackMessages.wrap("bonjour le monde", 60, W));
        assertEquals(List.of("a", "b"), PhoneFallbackMessages.wrap("a\nb", 60, W));
        assertEquals(List.of(""), PhoneFallbackMessages.wrap("", 60, W));
    }

    @Test
    void unMotTropLongEstCoupeEtAucuneLigneNeDepasse() {
        List<String> lines = PhoneFallbackMessages.wrap("x".repeat(100) + " fin", 60, W);
        assertTrue(lines.size() >= 3, lines.toString());
        for (String l : lines) {
            assertTrue(W.applyAsInt(l) <= 60, "ligne trop large : " + l.length());
        }
        assertEquals("x".repeat(100) + "fin", String.join("", lines).replace(" ", ""));
    }

    @Test
    void unMessageDe280CaracteresTientEnBulles() {
        Line l = new Line(UUID.randomUUID(), true, "mot ".repeat(70).strip(), 1L, true);
        List<PhoneFallbackMessages.Bubble> b = PhoneFallbackMessages.bubbles(List.of(l), 100, W);
        assertEquals(1, b.size());
        assertTrue(b.get(0).out() && b.get(0).undelivered());
        int room = Math.round(100 * PhoneFallbackMessages.BUBBLE_SHARE) - 4;
        for (String line : b.get(0).lines()) {
            assertTrue(W.applyAsInt(line) <= room, line);
        }
        // Les lignes, plus celle de « Non distribué », plus la marge.
        assertEquals((b.get(0).lines().size() + 1) * LH + 2 * PhoneFallbackMessages.BUBBLE_PAD, b.get(0).height(LH));
    }

    @Test
    void laHauteurEtLeDefilementSontBornes() {
        Line a = new Line(UUID.randomUUID(), false, "un", 1L, false);
        Line b = new Line(UUID.randomUUID(), true, "deux", 2L, false);
        List<PhoneFallbackMessages.Bubble> bubbles = PhoneFallbackMessages.bubbles(List.of(a, b), 100, W);
        int h = 2 * (LH + 2 * PhoneFallbackMessages.BUBBLE_PAD) + PhoneFallbackMessages.BUBBLE_GAP;
        assertEquals(h, PhoneFallbackMessages.contentHeight(bubbles, LH));
        assertEquals(0, PhoneFallbackMessages.contentHeight(List.of(), LH));
        // Un fil qui tient ne défile pas ; un fil long défile jusqu'à son haut, pas au-delà ni sous le bas.
        assertEquals(0, PhoneFallbackMessages.clampScroll(50, h, h + 10));
        assertEquals(30, PhoneFallbackMessages.clampScroll(500, 100, 70));
        assertEquals(0, PhoneFallbackMessages.clampScroll(-4, 100, 70));
    }

    @Test
    void leTitreEstLeNomOuLeNumeroLisible() {
        assertEquals("Maman", PhoneFallbackMessages.title("Maman", "0612345678"));
        assertEquals("06 12 34 56 78", PhoneFallbackMessages.title("", "0612345678"));
    }

    // ---------------------------------------------------------------------------------------------
    // Mise en page
    // ---------------------------------------------------------------------------------------------

    private static Rect inner(int w, int h) {
        Rect frame = PhoneFrameLayout.fit(w, h);
        return PhoneFallbackLayout.inner(frame, LH);
    }

    private static void dedans(Rect r, Rect zone, String quoi) {
        assertTrue(r.x() >= zone.x() && r.y() >= zone.y() && r.x() + r.width() <= zone.x() + zone.width()
                && r.y() + r.height() <= zone.y() + zone.height(), quoi + " hors de la zone : " + r + " / " + zone);
        assertTrue(r.width() > 0 && r.height() > 0, quoi + " vide");
    }

    private static boolean chevauche(Rect a, Rect b) {
        return a.x() < b.x() + b.width() && b.x() < a.x() + a.width() && a.y() < b.y() + b.height()
                && b.y() < a.y() + a.height();
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void leFilTientDansLeCadreSansChevaucher(int w, int h) {
        Rect zone = inner(w, h);
        for (boolean resend : new boolean[] {false, true}) {
            PhoneFallbackLayout.ThreadScreen t = PhoneFallbackLayout.thread(zone, LH, resend);
            List<Rect> boutons = new java.util.ArrayList<>(List.of(t.input(), t.send(), t.back(), t.delete()));
            if (resend) {
                assertTrue(t.resend() != null);
                boutons.add(t.resend());
            } else {
                assertTrue(t.resend() == null);
            }
            for (Rect r : boutons) {
                dedans(r, zone, "bouton du fil");
                assertTrue(r.height() >= PhoneFallbackLayout.MIN_ROW, "trop bas : " + r);
                assertFalse(chevauche(r, t.bubbles()), "sur les bulles : " + r);
            }
            for (int i = 0; i < boutons.size(); i++) {
                for (int j = i + 1; j < boutons.size(); j++) {
                    assertFalse(chevauche(boutons.get(i), boutons.get(j)), "boutons superposés : " + boutons.get(i)
                            + " / " + boutons.get(j));
                }
            }
            assertTrue(t.bubbles().height() >= 4 * LH, "zone des bulles trop basse à " + w + " x " + h + " : "
                    + t.bubbles());
            assertTrue(t.noteY() + LH <= t.input().y(), "mot sur le champ");
            assertTrue(t.titleY() + LH <= t.bubbles().y(), "titre sur les bulles");
        }
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void laListeEtLaNouvelleConversationTiennentDansLeCadre(int w, int h) {
        Rect zone = inner(w, h);
        PhoneFallbackLayout.NewMessage n = PhoneFallbackLayout.newMessage(zone, LH);
        for (Rect r : List.of(n.number(), n.write(), n.back())) {
            dedans(r, zone, "nouvelle conversation");
        }
        assertFalse(chevauche(n.number(), n.write()) || chevauche(n.write(), n.back()));
        // Cinquante conversations (le maximum d'une carte) : la liste défile à toutes les tailles.
        List<String> ids = java.util.stream.IntStream.range(0, MessageRules.MAX_CONVERSATIONS)
                .mapToObj(i -> "c" + i).toList();
        PhoneFallbackLayout.SimSheet s = PhoneFallbackLayout.messageSheet(zone, LH, ids, 0);
        dedans(s.remove(), zone, "Nouveau");
        dedans(s.back(), zone, "Retour");
        assertTrue(s.rows().size() >= 1, "au moins une conversation visible");
        for (Rect r : s.rows().values()) {
            dedans(r, zone, "conversation");
            assertFalse(chevauche(r, s.remove()) || chevauche(r, s.back()), "conversation sur un bouton");
        }
        assertTrue(s.maxScroll() > 0 || s.rows().size() == ids.size(),
                "la liste défile, ou tout tient (50 conversations) : " + s.rows().size());
        assertEquals(zone.y() + PhoneFallbackLayout.MESSAGE_TEXT_LINES * (LH + 1), s.remove().y());
    }

    /** « Nouvelle conversation » offre aussi les contacts du carnet, qui défilent, sans toucher les autres boutons. */
    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void laNouvelleConversationListeLesContactsDuCarnet(int w, int h) {
        Rect zone = inner(w, h);
        List<String> ids = java.util.stream.IntStream.range(0, dev.oneforallsurvival.phone.call.ContactRules.MAX_CONTACTS)
                .mapToObj(i -> "msg-contact-" + i).toList();
        PhoneFallbackLayout.NewMessage n = PhoneFallbackLayout.newMessage(zone, LH, ids, 0);
        assertTrue(n.rows().size() >= 1, "au moins un contact visible à " + w + " x " + h);
        assertTrue(n.maxScroll() > 0, "cent contacts : la liste défile");
        for (Rect r : n.rows().values()) {
            dedans(r, zone, "contact");
            assertFalse(chevauche(r, n.number()) || chevauche(r, n.write()) || chevauche(r, n.back()),
                    "contact sur un bouton");
            assertTrue(r.y() >= n.noteY() + LH, "contact sur le mot de l'issue");
        }
        PhoneFallbackLayout.NewMessage bas = PhoneFallbackLayout.newMessage(zone, LH, ids, 100_000);
        assertEquals(n.maxScroll(), bas.scroll(), "le défilement est ramené au bas de la liste");
        assertTrue(bas.rows().containsKey(ids.get(ids.size() - 1)), "le dernier contact se voit en bas");
        assertTrue(PhoneFallbackLayout.newMessage(zone, LH).rows().isEmpty(), "sans carnet, aucune ligne");
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void lAccueilMontreMessagesEntreTelephoneEtAntenne(int w, int h) {
        Rect zone = inner(w, h);
        PhoneFallbackLayout.Home home = PhoneFallbackLayout.home(zone, true, true);
        dedans(home.messages(), zone, "Messages");
        assertTrue(home.messages().y() + home.messages().height() < home.phone().y(), "Messages sur Téléphone");
        assertTrue(home.antenna().y() + home.antenna().height() < home.messages().y(), "Antenne sur Messages");
        assertTrue(PhoneFallbackLayout.home(zone, false, false).antenna() == null);
    }

    // ---------------------------------------------------------------------------------------------
    // JSON de la page
    // ---------------------------------------------------------------------------------------------

    @Test
    void laPageRecoitLesQuatreGenresTelsQuePosesParLeServeur() {
        Chat chat = new Chat("0612345678", "Maman", "Salut", 5L, true, false, 3);
        JsonObject list = PhoneMessageJson.toJson(PhoneMessageStatePacket.list(List.of(chat)), null);
        assertEquals("LIST", list.get("kind").getAsString());
        JsonObject c = list.getAsJsonArray("chats").get(0).getAsJsonObject();
        assertEquals("0612345678", c.get("number").getAsString());
        assertEquals("Maman", c.get("name").getAsString());
        assertEquals("Salut", c.get("preview").getAsString());
        assertEquals(5L, c.get("at").getAsLong());
        assertTrue(c.get("out").getAsBoolean());
        assertFalse(c.get("undelivered").getAsBoolean());
        assertEquals(3, c.get("unread").getAsInt());
        assertEquals(6, PhoneMessageJson.unread(PhoneMessageStatePacket.list(List.of(chat, chat))));

        UUID id = UUID.randomUUID();
        JsonObject thread = PhoneMessageJson.toJson(PhoneMessageStatePacket.thread("0612345678", "Maman",
                List.of(new Line(id, false, "Coucou <b>gras</b>", 9L, true))), null);
        assertEquals("THREAD", thread.get("kind").getAsString());
        JsonObject l = thread.getAsJsonArray("lines").get(0).getAsJsonObject();
        assertEquals(id.toString(), l.get("id").getAsString());
        assertEquals("Coucou <b>gras</b>", l.get("text").getAsString(), "le texte reste tel quel : la page n'écrit que du texte");
        assertTrue(l.get("undelivered").getAsBoolean());

        JsonObject out = PhoneMessageJson.toJson(PhoneMessageStatePacket.outcome("0612345678",
                new dev.oneforallsurvival.phone.message.MessageService.Send(
                        dev.oneforallsurvival.phone.message.MessageService.Outcome.UNDELIVERED, null)), "Hors de portée");
        assertEquals("OUTCOME", out.get("kind").getAsString());
        assertEquals("UNDELIVERED", out.get("outcome").getAsString());
        assertEquals("Hors de portée", out.get("message").getAsString());

        JsonObject typing = PhoneMessageJson.toJson(PhoneMessageStatePacket.typing("0612345678", "Maman"), null);
        assertEquals("TYPING", typing.get("kind").getAsString());
        assertEquals("Maman", typing.get("name").getAsString());
    }

    // ---------------------------------------------------------------------------------------------
    // Photos (lot T4, tâche 7)
    // ---------------------------------------------------------------------------------------------

    @Test
    void uneBulleDePhotoDitPhotoPuisLaLegendeEtSOuvre() {
        UUID photo = UUID.randomUUID();
        Line seule = new Line(UUID.randomUUID(), true, "", 5L, false, photo, false);
        Line legendee = new Line(UUID.randomUUID(), false, "regarde le phare", 6L, false, photo, false);
        Line retiree = new Line(UUID.randomUUID(), false, "", 7L, false, photo, true);
        Line simple = new Line(UUID.randomUUID(), false, "salut", 8L, false);
        List<PhoneFallbackMessages.Bubble> b = PhoneFallbackMessages.bubbles(List.of(seule, legendee, retiree, simple),
                200, W, "[Photo]", "[Photo retirée]");
        assertEquals(List.of("[Photo]"), b.get(0).lines());
        assertEquals(photo, b.get(0).photo());
        assertEquals(5L, b.get(0).atMillis());
        assertTrue(b.get(0).openable());
        assertEquals(List.of("[Photo]", "regarde le phare"), b.get(1).lines());
        assertEquals(List.of("[Photo retirée]"), b.get(2).lines());
        assertFalse(b.get(2).openable(), "une photo retirée ne s'ouvre pas");
        assertEquals(null, b.get(3).photo());
        assertFalse(b.get(3).openable());
        // La hauteur compte la ligne « [Photo] » comme une ligne de texte.
        assertEquals(2 * LH + 2 * PhoneFallbackMessages.BUBBLE_PAD, b.get(1).height(LH));
        // Sans les mots de la langue, ceux d'origine.
        assertEquals(List.of("[Photo]"), PhoneFallbackMessages.bubbles(List.of(seule), 200, W).get(0).lines());
    }

    @Test
    void leJsonDeLaPageDitLaPhotoDUneLigneEtDUneConversation() {
        UUID photo = UUID.randomUUID();
        PhoneMessageStatePacket fil = PhoneMessageStatePacket.thread("0612345678", "Maman", List.of(
                new Line(UUID.randomUUID(), true, "", 5L, false, photo, false),
                new Line(UUID.randomUUID(), false, "x", 6L, false, photo, true),
                new Line(UUID.randomUUID(), false, "y", 7L, false)));
        JsonObject json = PhoneMessageJson.toJson(fil, "");
        com.google.gson.JsonArray lignes = json.getAsJsonArray("lines");
        assertEquals(photo.toString(), lignes.get(0).getAsJsonObject().get("photo").getAsString());
        assertFalse(lignes.get(0).getAsJsonObject().get("photoGone").getAsBoolean());
        assertTrue(lignes.get(1).getAsJsonObject().get("photoGone").getAsBoolean());
        assertEquals("", lignes.get(2).getAsJsonObject().get("photo").getAsString());
        PhoneMessageStatePacket liste = PhoneMessageStatePacket.list(List.of(
                new Chat("0612345678", "", "", 9L, true, false, 0, true)));
        assertTrue(PhoneMessageJson.toJson(liste, "").getAsJsonArray("chats").get(0).getAsJsonObject().get("photo")
                .getAsBoolean());
    }
}
