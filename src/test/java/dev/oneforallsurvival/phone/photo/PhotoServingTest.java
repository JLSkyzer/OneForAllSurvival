package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoServing.Step;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La file des images servies (lot T4, tâche 4) : un morceau par appel, une image à la fois, file bornée, retrait. */
class PhotoServingTest {

    private static final int CHUNK = PhotoRules.CHUNK_BYTES;
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private final PhotoServing serving = new PhotoServing();

    private static byte[] image(int n, int graine) {
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) (i * 7 + graine);
        }
        return out;
    }

    /** Tout ce qui sort pour ce joueur, un pas par appel. */
    private List<Step> drain(UUID player) {
        List<Step> out = new ArrayList<>();
        Optional<Step> step;
        while ((step = serving.next(player)).isPresent()) {
            out.add(step.get());
        }
        return out;
    }

    private static byte[] reassemble(List<Step> steps) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Step s : steps) {
            out.write(s.data(), 0, s.data().length);
        }
        return out.toByteArray();
    }

    @Test
    void uneImageSortEnMorceauxDansLOrdreUnParAppel() {
        UUID photo = UUID.randomUUID();
        byte[] image = image(CHUNK * 2 + 500, 3);
        assertTrue(serving.request(ALICE, photo));
        assertTrue(serving.next(ALICE).isEmpty(), "pas lue : rien ne part");
        serving.deliver(ALICE, photo, image);
        Step un = serving.next(ALICE).orElseThrow();
        assertEquals(0, un.index());
        assertEquals(3, un.total());
        assertEquals(CHUNK, un.data().length);
        List<Step> reste = drain(ALICE);
        assertEquals(2, reste.size());
        assertEquals(1, reste.get(0).index());
        assertEquals(2, reste.get(1).index());
        assertEquals(500, reste.get(1).data().length);
        List<Step> tout = new ArrayList<>(List.of(un));
        tout.addAll(reste);
        assertArrayEquals(image, reassemble(tout));
        assertEquals(0, serving.queued(ALICE));
        assertEquals(0, serving.heldBytes());
        assertTrue(serving.servedTo(ALICE, photo));
        assertFalse(serving.servedTo(BOB, photo));
    }

    @Test
    void uneSeuleImageEstServieALaFoisDansLOrdreDesDemandes() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        byte[] ia = image(CHUNK + 100, 1);
        byte[] ib = image(CHUNK + 200, 2);
        serving.request(ALICE, a);
        serving.request(ALICE, b);
        // La seconde est lue avant la première : elle n'est pas servie pour autant.
        serving.deliver(ALICE, b, ib);
        assertTrue(serving.next(ALICE).isEmpty(), "la première n'est pas lue : la seconde attend");
        serving.deliver(ALICE, a, ia);
        List<Step> steps = drain(ALICE);
        assertEquals(4, steps.size());
        assertEquals(List.of(a, a, b, b), steps.stream().map(Step::photo).toList(), "les morceaux ne se mêlent pas");
        assertArrayEquals(ia, reassemble(steps.subList(0, 2)));
        assertArrayEquals(ib, reassemble(steps.subList(2, 4)));
    }

    @Test
    void laFileEstBorneeEtUneDemandeDejaEnAttenteNeSeDoublePas() {
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < PhotoServing.MAX_QUEUE; i++) {
            UUID p = UUID.randomUUID();
            photos.add(p);
            assertTrue(serving.request(ALICE, p));
        }
        assertFalse(serving.request(ALICE, UUID.randomUUID()), "la cinquième est refusée");
        assertEquals(PhotoServing.MAX_QUEUE, serving.queued(ALICE));
        assertTrue(serving.request(ALICE, photos.get(0)), "déjà en attente : acceptée sans être doublée");
        assertEquals(PhotoServing.MAX_QUEUE, serving.queued(ALICE));
        // La file d'un autre joueur est la sienne.
        assertTrue(serving.request(BOB, UUID.randomUUID()));
        // Une place se libère quand une image est finie.
        serving.deliver(ALICE, photos.get(0), image(10, 1));
        serving.next(ALICE);
        assertTrue(serving.request(ALICE, UUID.randomUUID()));
    }

    /** Lot T5 : la vignette et l'image entière d'une même photo sont deux demandes, jamais l'une pour l'autre. */
    @Test
    void laVignetteEtLImageDUneMemePhotoNeSeConfondentPas() {
        PhotoServing file = new PhotoServing();
        UUID joueur = UUID.randomUUID();
        UUID photo = UUID.randomUUID();
        assertTrue(file.request(joueur, photo, true));
        assertTrue(file.request(joueur, photo));
        assertEquals(2, file.queued(joueur));
        file.deliver(joueur, photo, new byte[] {9, 9});
        assertTrue(file.next(joueur).isEmpty(), "la vignette, demandée d'abord, attend sa propre lecture");
        file.deliver(joueur, photo, true, new byte[] {1});
        PhotoServing.Step vignette = file.next(joueur).orElseThrow();
        assertTrue(vignette.thumb());
        assertEquals(1, vignette.data().length);
        PhotoServing.Step image = file.next(joueur).orElseThrow();
        assertTrue(!image.thumb());
        assertEquals(2, image.data().length);
    }

    @Test
    void uneImageIntrouvableRepondIntrouvableEtLibereLaFile() {
        UUID photo = UUID.randomUUID();
        serving.request(ALICE, photo);
        serving.deliver(ALICE, photo, null);
        Step s = serving.next(ALICE).orElseThrow();
        assertTrue(s.missing());
        assertEquals(photo, s.photo());
        assertEquals(0, serving.queued(ALICE));
        assertFalse(serving.servedTo(ALICE, photo));
        // Une lecture vide dit la même chose.
        serving.request(ALICE, photo);
        serving.deliver(ALICE, photo, new byte[0]);
        assertTrue(serving.next(ALICE).orElseThrow().missing());
    }

    @Test
    void uneLectureSansDemandeOuDejaRendueNeFaitRien() {
        UUID photo = UUID.randomUUID();
        serving.deliver(ALICE, photo, image(10, 1));
        assertEquals(0, serving.queued(ALICE));
        assertEquals(0, serving.heldBytes());
        serving.request(ALICE, photo);
        serving.deliver(ALICE, photo, image(10, 1));
        serving.deliver(ALICE, photo, image(99, 2));
        assertEquals(10, serving.heldBytes(), "la seconde lecture ne remplace pas la première");
    }

    @Test
    void unRetraitJetteLesDemandesEtOubliePartout() {
        UUID photo = UUID.randomUUID();
        UUID autre = UUID.randomUUID();
        serving.request(ALICE, photo);
        serving.request(ALICE, autre);
        serving.request(BOB, photo);
        serving.deliver(ALICE, photo, image(CHUNK + 10, 1));
        serving.next(ALICE);
        serving.deliver(BOB, photo, image(10, 1));
        serving.next(BOB);
        assertTrue(serving.servedTo(BOB, photo));
        serving.cancel(photo);
        assertEquals(1, serving.queued(ALICE), "seule l'autre photo reste");
        assertEquals(0, serving.queued(BOB));
        assertFalse(serving.servedTo(BOB, photo));
        // La lecture qui arrive après le retrait ne ressuscite rien.
        serving.deliver(ALICE, photo, image(10, 1));
        assertEquals(0, serving.heldBytes());
    }

    @Test
    void unDepartOubliePlusDeLaFileEtLesPhotosRecues() {
        UUID photo = UUID.randomUUID();
        serving.request(ALICE, photo);
        serving.deliver(ALICE, photo, image(10, 1));
        serving.next(ALICE);
        serving.request(ALICE, UUID.randomUUID());
        serving.drop(ALICE);
        assertEquals(0, serving.queued(ALICE));
        assertFalse(serving.servedTo(ALICE, photo));
        assertEquals(Set.of(), serving.players());
    }

    @Test
    void lesPhotosRecuesSontBorneesEtLaPlusAncienneEstOubliee() {
        UUID premiere = null;
        for (int i = 0; i < PhotoServing.MAX_SERVED + 5; i++) {
            UUID p = UUID.randomUUID();
            if (i == 0) {
                premiere = p;
            }
            serving.request(ALICE, p);
            serving.deliver(ALICE, p, image(10, i));
            serving.next(ALICE);
        }
        assertFalse(serving.servedTo(ALICE, premiere), "la plus ancienne est oubliée");
    }

    @Test
    void leDescriptifDUnPasNeMontreAucunOctetNiIdentifiant() {
        UUID photo = UUID.randomUUID();
        serving.request(ALICE, photo);
        serving.deliver(ALICE, photo, image(100, 5));
        String texte = serving.next(ALICE).orElseThrow().toString();
        assertFalse(texte.contains(photo.toString()), texte);
        assertTrue(texte.contains("1/1"), texte);
    }
}
