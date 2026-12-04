package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.button;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.field;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.key;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.press;
import static dev.oneforallsurvival.phone.client.PhoneFallbackStoreTest.words;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Art;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Words;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Issue;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Post;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Écho au repli (lot T5, tâche 13) : règles sans écran. */
class PhoneFallbackEchoTest {

    /** Une galerie et des images de papier. */
    static final class Images implements PhoneFallbackEcho.Pictures {
        final List<PhotoRef> gallery = new ArrayList<>();
        final Set<UUID> thumbs = new HashSet<>();
        final Set<UUID> images = new HashSet<>();
        final Set<UUID> lost = new HashSet<>();
        final Set<UUID> lostThumbs = new HashSet<>();
        final List<UUID> retried = new ArrayList<>();
        boolean loaded;
        int asked;

        @Override public List<PhotoRef> gallery() { return gallery; }
        @Override public boolean galleryLoaded() { return loaded; }
        @Override public void askGallery() { asked++; }
        @Override public boolean hasThumb(UUID photo) { return thumbs.contains(photo); }
        @Override public boolean thumbMissing(UUID photo) { return lostThumbs.contains(photo); }
        @Override public boolean hasImage(UUID photo) { return images.contains(photo); }
        @Override public boolean missing(UUID photo) { return lost.contains(photo); }
        @Override public boolean removed(UUID photo) { return false; }
        @Override public void retry(UUID photo) { retried.add(photo); }
    }

    private final PhoneFallbackStoreTest.Ecran screen = new PhoneFallbackStoreTest.Ecran();
    private final Images images = new Images();
    private final List<PhoneEchoActionPacket> sent = new ArrayList<>();
    private final PhoneFallbackEcho echo = new PhoneFallbackEcho(screen, sent::add, images, () -> 20);

    private PhoneEchoActionPacket last() {
        return sent.get(sent.size() - 1);
    }

    private Post post(String text, UUID photo, boolean thumb, boolean liked, boolean mine) {
        return new Post(UUID.randomUUID(), "Maëlle", false, text, photo, thumb, screen.serverNow() - 5 * 60_000L, 2,
                liked, mine);
    }

    private void page(EchoService.Feed feed, UUID before, Issue issue, boolean official, int unread, Post... posts) {
        echo.accept(PhoneEchoStatePacket.page(feed, before, issue, official, unread, List.of(posts)).body());
    }

    private void outcome(Action action, Issue issue, UUID post, Post view) {
        echo.accept(PhoneEchoStatePacket.outcome(action, issue, post, view).body());
    }

    @Test
    void ouvertureDemandeLeFilEtLeServeurSeTaisantLEcranLeDit() {
        echo.enter();
        assertEquals(Action.PAGE, last().action());
        assertEquals(EchoService.Feed.ALL, last().feed());
        assertNull(last().target());
        assertTrue(words(echo).contains("loading"));
        screen.now += PhoneFallbackApp.WAIT_MS;
        echo.tick();
        assertTrue(words(echo).contains("silent"));
    }

    @Test
    void lesTroisFilsOntLeursMotsEtLaPastilleDesMentions() {
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 3);
        assertTrue(words(echo).contains("echo.none.all"));
        assertEquals("echo.tab.mentions_count", key(button(echo, "ec-tab-mentions").label()));
        press(echo, "ec-tab-mentions");
        assertEquals(EchoService.Feed.MENTIONS, last().feed());
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("d'un onglet quitté", null, false, false, false));
        assertTrue(words(echo).contains("loading"), "la réponse d'un onglet quitté est ignorée");
        page(EchoService.Feed.MENTIONS, null, Issue.OK, false, 0);
        assertTrue(words(echo).contains("echo.none.mentions"));
        press(echo, "ec-tab-mine");
        page(EchoService.Feed.MINE, null, Issue.OK, false, 0);
        assertTrue(words(echo).contains("echo.none.mine"));
    }

    @Test
    void unTexteDeJoueurEstMontreTelQuelEtAucunIdentifiantNeParait() {
        UUID photo = UUID.randomUUID();
        Post p = post("<b>salut</b> %s", photo, true, false, false);
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, p);
        assertTrue(words(echo).contains("<b>salut</b> %s"));
        String all = echo.sheet().toString();
        assertFalse(all.contains(p.id().toString()));
        assertFalse(all.contains(photo.toString()));
    }

    @Test
    void unSeulJAimeEnRouteEtLeServeurFaitFoi() {
        Post p = post("a", null, false, false, false);
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, p);
        sent.clear();
        press(echo, "ec-like-0");
        press(echo, "ec-like-0");
        assertEquals(1, sent.size(), "un second toucher ne part pas");
        assertEquals(Action.LIKE, last().action());
        assertEquals(p.id(), last().target());
        assertFalse(button(echo, "ec-like-0").lit(), "rien n'est compté avant la réponse");
        Post liked = new Post(p.id(), p.name(), false, "a", null, false, p.atMinute(), 3, true, false);
        outcome(Action.LIKE, Issue.OK, p.id(), liked);
        assertTrue(button(echo, "ec-like-0").lit());
        press(echo, "ec-like-0");
        assertEquals(Action.UNLIKE, last().action());
        outcome(Action.UNLIKE, Issue.SUSPENDED, p.id(), null);
        assertTrue(words(echo).contains("echo.suspended"));
    }

    @Test
    void supprimerSeConfirmeEtLeRefusSeDit() {
        Post mine = post("à moi", null, false, false, true);
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, mine, post("à elle", null, false, false, false));
        assertNull(button(echo, "ec-del-1"));
        sent.clear();
        press(echo, "ec-del-0");
        assertTrue(sent.isEmpty());
        assertTrue(words(echo).contains("echo.delete_text"));
        press(echo, "ask-1");
        assertEquals(Action.DELETE, last().action());
        assertEquals(mine.id(), last().target());
        outcome(Action.DELETE, Issue.OK, mine.id(), null);
        assertFalse(words(echo).contains("à moi"));
        assertTrue(words(echo).contains("echo.deleted"));
    }

    @Test
    void publicationsPrecedentesSeulementSiLaPageEstPleine() {
        echo.enter();
        List<Post> full = new ArrayList<>();
        for (int i = 0; i < EchoService.PAGE_MAX; i++) {
            full.add(post("n" + i, null, false, false, false));
        }
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, full.toArray(Post[]::new));
        press(echo, "ec-more");
        UUID before = full.get(full.size() - 1).id();
        assertEquals(before, last().target());
        page(EchoService.Feed.ALL, before, Issue.OK, false, 0, post("ancienne", null, false, false, false));
        assertTrue(words(echo).contains("n0"));
        assertTrue(words(echo).contains("ancienne"));
        assertNull(button(echo, "ec-more"));
    }

    @Test
    void sansReseauLaDernierePageReste() {
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("gardée", null, false, false, false));
        echo.reach();
        page(EchoService.Feed.ALL, null, Issue.NO_NETWORK, false, 0);
        assertTrue(words(echo).contains("gardée"));
        assertTrue(words(echo).contains("issue.no_network"));
    }

    @Test
    void unRefusGardeLeBrouillonEtUneReussiteLEfface() {
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0);
        press(echo, "ec-new");
        sent.clear();
        press(echo, "ec-send");
        assertTrue(sent.isEmpty(), "rien à publier");
        assertTrue(words(echo).contains("echo.empty"));
        field(echo, "ec-input").change().accept("x".repeat(21));
        press(echo, "ec-send");
        assertTrue(sent.isEmpty());
        assertTrue(words(echo).contains("echo.too_long"));
        field(echo, "ec-input").change().accept("bonjour");
        assertNull(button(echo, "ec-official"), "sans le droit, pas d'interrupteur");
        press(echo, "ec-send");
        assertEquals(Action.POST, last().action());
        assertEquals("bonjour", last().text());
        assertFalse(last().official());
        assertFalse(button(echo, "ec-send").active(), "une publication à la fois");
        outcome(Action.POST, Issue.TOO_FAST, null, null);
        assertTrue(words(echo).contains("echo.too_fast"));
        press(echo, "ask-0");
        assertEquals("bonjour", field(echo, "ec-input").value());
        press(echo, "ec-send");
        sent.clear();
        outcome(Action.POST, Issue.OK, UUID.randomUUID(), null);
        assertNull(field(echo, "ec-input"));
        assertEquals(Action.PAGE, last().action());
        press(echo, "ec-new");
        assertEquals("", field(echo, "ec-input").value());
    }

    @Test
    void apresUnePublicationAvecPhotoLeFilSeRedemandeTantQueLaVignetteNEstPasFaite() {
        UUID photo = UUID.randomUUID();
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0);
        echo.publish(photo);
        press(echo, "ec-send");
        outcome(Action.POST, Issue.OK, UUID.randomUUID(), null);
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("", photo, false, false, true));
        sent.clear();
        screen.now += 1500;
        echo.tick();
        assertEquals(1, sent.size(), "la vignette se fait après la publication : on redemande");
        assertEquals(Action.PAGE, last().action());
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("", photo, true, false, true));
        assertEquals(List.of(photo), echo.thumbsWanted(List.of("ec-photo-0")));
        sent.clear();
        screen.now += 60_000;
        echo.tick();
        assertTrue(sent.isEmpty(), "arrivée : on ne redemande plus");
    }

    @Test
    void uneVignetteQuiNeVientPasNEstPasRedemandeeSansFin() {
        UUID photo = UUID.randomUUID();
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0);
        echo.publish(photo);
        press(echo, "ec-send");
        outcome(Action.POST, Issue.OK, UUID.randomUUID(), null);
        sent.clear();
        for (int i = 0; i < 10; i++) {
            page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("", photo, false, false, true));
            screen.now += 1500;
            echo.tick();
        }
        assertEquals(PhoneFallbackEcho.THUMB_TRIES, sent.size());
    }

    @Test
    void sansReponseLaPublicationLeDitEtLeBrouillonReste() {
        echo.enter();
        press(echo, "ec-new");
        field(echo, "ec-input").change().accept("là ?");
        press(echo, "ec-send");
        screen.now += PhoneFallbackApp.WAIT_MS;
        echo.tick();
        assertTrue(words(echo).contains("echo.no_reply"));
        assertTrue(button(echo, "ec-send").active());
        assertEquals("là ?", field(echo, "ec-input").value());
    }

    @Test
    void unePhotoDeLaGalerieSeChoisitEtLaMairiePublieEnSonNom() {
        PhotoRef recent = new PhotoRef(UUID.randomUUID(), 2_000L, false);
        PhotoRef old = new PhotoRef(UUID.randomUUID(), 1_000L, false);
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, true, 0);
        press(echo, "ec-new");
        press(echo, "ec-pick");
        assertEquals(1, images.asked);
        assertTrue(words(echo).contains("loading"));
        images.loaded = true;
        assertTrue(words(echo).contains("echo.no_photo"));
        images.gallery.add(recent);
        images.gallery.add(old);
        assertEquals(List.of(recent.id()), echo.imagesWanted());
        press(echo, "ec-pick-next");
        assertEquals(List.of(old.id()), echo.imagesWanted());
        assertFalse(button(echo, "ec-pick-next").active());
        press(echo, "ec-pick-use");
        assertTrue(echo.sheet().body().stream().anyMatch(b -> b instanceof Art a && a.id().equals("ec-attached")));
        press(echo, "ec-official");
        press(echo, "ec-send");
        assertEquals(old.id(), last().photo());
        assertTrue(last().official());
        assertEquals("", last().text(), "une photo seule se publie");
    }

    @Test
    void seulesLesVignettesVuesEtFaitesSontDemandees() {
        UUID made = UUID.randomUUID();
        UUID notMade = UUID.randomUUID();
        UUID unseen = UUID.randomUUID();
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, post("a", made, true, false, false),
                post("b", notMade, false, false, false), post("c", unseen, true, false, false));
        assertEquals(List.of(made), echo.thumbsWanted(List.of("ec-photo-0", "ec-photo-1")));
        assertEquals("loading", key(echo.shot("ec-photo-0").note()));
        assertEquals("echo.photo_tap", key(echo.shot("ec-photo-1").note()));
        images.thumbs.add(made);
        assertTrue(echo.thumbsWanted(List.of("ec-photo-0")).isEmpty());
        assertNull(echo.shot("ec-photo-0").note());
        assertTrue(echo.imagesWanted().isEmpty(), "pas d'image entière sans qu'on l'ouvre");
    }

    @Test
    void laPhotoSOuvreEnEntierPuisSeRetireSousLesYeux() {
        UUID photo = UUID.randomUUID();
        Post p = post("a", photo, true, false, false);
        echo.enter();
        page(EchoService.Feed.ALL, null, Issue.OK, false, 0, p);
        ((Art) echo.sheet().body().stream().filter(b -> b instanceof Art).findFirst().orElseThrow()).press().run();
        assertEquals(List.of(photo), echo.imagesWanted());
        assertTrue(images.retried.contains(photo));
        echo.accept(PhoneEchoStatePacket.photoRemoved(p.id()).body());
        assertEquals("echo.photo_removed", key(echo.shot("ec-full").note()));
        assertTrue(echo.imagesWanted().isEmpty());
        echo.accept(PhoneEchoStatePacket.removed(p.id()).body());
        assertNull(echo.shot("ec-full"));
        assertNotNull(button(echo, "ec-new"), "retour au fil");
        assertTrue(words(echo).contains("echo.no_such_post"));
    }

    @Test
    void uneMentionSousLesYeuxSeRedemande() {
        echo.enter();
        press(echo, "ec-tab-mentions");
        page(EchoService.Feed.MENTIONS, null, Issue.OK, false, 0);
        sent.clear();
        echo.accept(PhoneEchoStatePacket.badge(1).body());
        assertEquals(1, sent.size());
        press(echo, "ec-new");
        sent.clear();
        echo.accept(PhoneEchoStatePacket.badge(2).body());
        assertTrue(sent.isEmpty(), "pas pendant la rédaction");
    }

    @Test
    void publierDepuisPhotosOuvreLaRedactionAvecLaPhoto() {
        UUID photo = UUID.randomUUID();
        echo.enter();
        echo.publish(photo);
        assertNotNull(field(echo, "ec-input"));
        assertEquals(List.of(photo), echo.imagesWanted());
        press(echo, "ec-unpick");
        assertTrue(echo.imagesWanted().isEmpty());
    }

    @Test
    void quitterFermeLaPhotoEtLaRedactionMaisGardeLeBrouillon() {
        echo.enter();
        press(echo, "ec-new");
        field(echo, "ec-input").change().accept("à finir");
        echo.leave();
        echo.enter();
        assertNull(field(echo, "ec-input"));
        press(echo, "ec-new");
        assertEquals("à finir", field(echo, "ec-input").value());
        press(echo, "ec-cancel");
        press(echo, "ec-new");
        assertEquals("", field(echo, "ec-input").value(), "Annuler efface");
    }
}
