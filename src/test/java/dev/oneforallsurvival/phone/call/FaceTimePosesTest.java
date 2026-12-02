package dev.oneforallsurvival.phone.call;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.FaceTimePoses.Key;
import dev.oneforallsurvival.phone.call.FaceTimePoses.Pose;
import dev.oneforallsurvival.phone.call.FaceTimePoses.Sent;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le relevé de pose d'un appel en FaceTime (lot T4, tâche 8) : la pose lue, et ce qui est dû à chaque tic. */
class FaceTimePosesTest {

    private static final UUID MONTRE = new UUID(1, 1);
    private static final UUID AUTRE = new UUID(2, 2);
    private static final Key CLE = new Key(7, MONTRE);

    @Test
    void leLacetEstRelatifAuCorps() {
        assertEquals(new Pose(0, 0, false), FaceTimePoses.read(90f, 90f, 0f, false), "tête dans l'axe du corps");
        assertEquals(new Pose(30, 0, false), FaceTimePoses.read(90f, 120f, 0f, false));
        assertEquals(new Pose(-30, 0, false), FaceTimePoses.read(90f, 60f, 0f, false));
    }

    @Test
    void leLacetPasseParLeTourDeCadran() {
        assertEquals(new Pose(20, 0, false), FaceTimePoses.read(170f, 190f, 0f, false), "170 -> 190 = +20, pas +20 - 360");
        assertEquals(new Pose(-20, 0, false), FaceTimePoses.read(-170f, -190f, 0f, false));
        assertEquals(new Pose(10, 0, false), FaceTimePoses.read(3_590f, 3_600f, 0f, false), "angles cumulés du jeu");
    }

    @Test
    void leLacetEtLeTangageSontLimites() {
        assertEquals(FaceTimePoses.MAX_RELATIVE_YAW, FaceTimePoses.read(0f, 170f, 0f, false).yaw());
        assertEquals(-FaceTimePoses.MAX_RELATIVE_YAW, FaceTimePoses.read(0f, -170f, 0f, false).yaw());
        assertEquals(90, FaceTimePoses.read(0f, 0f, 400f, false).pitch());
        assertEquals(-90, FaceTimePoses.read(0f, 0f, -400f, false).pitch());
        assertEquals(new Pose(0, 0, true), FaceTimePoses.read(Float.NaN, 10f, Float.NaN, true), "pas un nombre : 0");
        assertEquals(new Pose(0, 0, false), FaceTimePoses.read(0f, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, false));
    }

    @Test
    void laPoseEstArrondieAuDegre() {
        assertEquals(new Pose(13, -8, true), FaceTimePoses.read(0f, 12.6f, -7.6f, true));
        assertEquals(FaceTimePoses.read(0f, 12.6f, 0f, false), FaceTimePoses.read(0f, 13.4f, 0f, false),
                "deux lectures au même degré sont la même pose : rien ne repart");
    }

    @Test
    void leProfilNePartQuUneFoisParCamera() {
        Sent sent = new Sent();
        assertTrue(sent.needsProfile(CLE));
        assertFalse(sent.needsProfile(CLE));
        assertFalse(sent.needsProfile(CLE));
        assertTrue(sent.needsProfile(new Key(7, AUTRE)), "l'autre bout a son propre profil");
        assertTrue(sent.needsProfile(new Key(8, MONTRE)), "un autre appel aussi");
    }

    @Test
    void laCameraRallumeeRenvoieSonProfil() {
        Sent sent = new Sent();
        Set<Key> vivants = Set.of(CLE);
        assertTrue(sent.needsProfile(CLE));
        sent.retainOnly(vivants);
        assertFalse(sent.needsProfile(CLE), "la caméra est restée allumée");
        sent.retainOnly(Set.of());
        assertEquals(0, sent.size(), "caméra éteinte : tout est oublié");
        assertTrue(sent.needsProfile(CLE), "rallumée : le profil repart");
    }

    @Test
    void laPremierePoseDoitPartirPuisSeulementUnChangement() {
        Sent sent = new Sent();
        Pose face = new Pose(0, 0, false);
        assertEquals(Optional.of(face), sent.due(CLE, face, 100L, 2), "la première part");
        assertEquals(Optional.empty(), sent.due(CLE, face, 102L, 2), "inchangée : rien");
        assertEquals(Optional.empty(), sent.due(CLE, face, 500L, 2), "inchangée, même longtemps après : rien");
        Pose tournee = new Pose(20, 0, false);
        assertEquals(Optional.of(tournee), sent.due(CLE, tournee, 502L, 2), "changée, période passée : part");
    }

    @Test
    void uneChangementAttendLaPeriode() {
        Sent sent = new Sent();
        sent.due(CLE, new Pose(0, 0, false), 100L, 2);
        Pose tournee = new Pose(20, 0, false);
        assertEquals(Optional.empty(), sent.due(CLE, tournee, 101L, 2), "moins d'une période depuis le dernier envoi");
        assertEquals(Optional.of(tournee), sent.due(CLE, tournee, 102L, 2), "à la période exacte");
        assertEquals(Optional.empty(), sent.due(CLE, tournee, 103L, 2), "déjà envoyée");
        Pose parle = new Pose(20, 0, true);
        assertEquals(Optional.of(parle), sent.due(CLE, parle, 104L, 2), "« parle » est un changement");
    }

    @Test
    void chaqueJoueurMontreEstSuiviApart() {
        Sent sent = new Sent();
        Pose face = new Pose(0, 0, false);
        assertTrue(sent.due(CLE, face, 10L, 2).isPresent());
        assertTrue(sent.due(new Key(7, AUTRE), face, 10L, 2).isPresent(), "l'autre bout de l'appel a son suivi");
        assertTrue(sent.due(new Key(9, MONTRE), face, 10L, 2).isPresent(), "un autre appel aussi");
    }

    @Test
    void lAppelFiniOubliePosesEtProfils() {
        Sent sent = new Sent();
        sent.needsProfile(CLE);
        sent.due(CLE, new Pose(1, 2, false), 5L, 2);
        sent.needsProfile(new Key(8, AUTRE));
        sent.retainOnly(Set.of(new Key(8, AUTRE)));
        assertTrue(sent.due(CLE, new Pose(1, 2, false), 6L, 2).isPresent(), "oublié : la pose repart");
        assertFalse(sent.needsProfile(new Key(8, AUTRE)), "l'autre appel garde son profil envoyé");
    }

    @Test
    void laCleNeMontrePasLeJoueur() {
        assertFalse(CLE.toString().contains(MONTRE.toString()), CLE.toString());
        assertTrue(CLE.toString().contains("7"));
    }
}
