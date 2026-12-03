package dev.oneforallsurvival.phone.photo.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Qui demander au serveur, et quand (lot T4, tâche 6) : trois en route au plus, rien de déjà reçu, délai de grâce. */
class PhotoFetcherTest {

    private static List<UUID> ids(int n) {
        List<UUID> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            out.add(new UUID(0L, i));
        }
        return out;
    }

    @Test
    void troisEnRouteAuPlusLesAutresAttendent() {
        PhotoFetcher f = new PhotoFetcher();
        List<UUID> voulues = ids(8);
        f.want(voulues);
        assertEquals(voulues.subList(0, 3), f.next(p -> false, 0));
        assertEquals(3, f.inFlight());
        assertTrue(f.next(p -> false, 10).isEmpty(), "pas de place");
        f.done(voulues.get(0));
        Set<UUID> recues = new HashSet<>(List.of(voulues.get(0)));
        assertEquals(List.of(voulues.get(3)), f.next(recues::contains, 20));
        assertEquals(3, f.inFlight());
    }

    @Test
    void laQuatriemeDemandeNeDepasseJamaisLaFileDuServeur() {
        assertTrue(PhotoFetcher.MAX_IN_FLIGHT < 4, "la file du serveur est de 4 : une de plus passerait pour « introuvable »");
    }

    @Test
    void ceQuiEstDejaRecuIntrouvableOuRetireNeSeDemandePas() {
        PhotoFetcher f = new PhotoFetcher();
        List<UUID> voulues = ids(5);
        f.want(voulues);
        Set<UUID> deja = new HashSet<>(List.of(voulues.get(0), voulues.get(2)));
        assertEquals(List.of(voulues.get(1), voulues.get(3), voulues.get(4)), f.next(deja::contains, 0));
    }

    @Test
    void uneDemandeEnRouteNeSeRepasPas() {
        PhotoFetcher f = new PhotoFetcher();
        f.want(ids(2));
        assertEquals(2, f.next(p -> false, 0).size());
        f.want(ids(2));
        assertTrue(f.next(p -> false, 5).isEmpty());
    }

    @Test
    void uneDemandeSansReponseSeRefaitApresLeDelai() {
        PhotoFetcher f = new PhotoFetcher();
        f.want(ids(1));
        assertEquals(1, f.next(p -> false, 1000).size());
        assertTrue(f.next(p -> false, 1000 + PhotoFetcher.TIMEOUT_MILLIS - 1).isEmpty());
        assertEquals(1, f.next(p -> false, 1000 + PhotoFetcher.TIMEOUT_MILLIS).size());
    }

    @Test
    void laListeVoulueRemplaceLaPrecedenteEtOubliTout() {
        PhotoFetcher f = new PhotoFetcher();
        List<UUID> a = ids(2);
        f.want(a);
        assertTrue(f.isWanted(a.get(0)));
        f.want(List.of());
        assertFalse(f.isWanted(a.get(0)));
        assertTrue(f.next(p -> false, 0).isEmpty());
        f.want(a);
        f.next(p -> false, 0);
        f.reset();
        assertEquals(0, f.inFlight());
        assertFalse(f.isWanted(a.get(1)));
    }

    @Test
    void uneReponseHorsListeLibereQuandMeme() {
        PhotoFetcher f = new PhotoFetcher(1);
        List<UUID> a = ids(2);
        f.want(a);
        assertEquals(1, f.next(p -> false, 0).size());
        f.want(List.of(a.get(1)));
        f.done(a.get(0));
        assertEquals(List.of(a.get(1)), f.next(p -> false, 1));
    }

    @Test
    void lesPlacesPrisesAilleursSontDeduites() {
        PhotoFetcher f = new PhotoFetcher();
        List<UUID> a = ids(4);
        f.want(a);
        assertEquals(1, f.next(p -> false, 0, 2).size(), "deux places prises par les vignettes : une seule reste");
        assertTrue(f.next(p -> false, 1, 3).isEmpty());
        assertEquals(2, f.next(p -> false, 2, 0).size());
    }
}
