package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RouletteWheelTest {

    private static final int TICKS = 240;

    @Test
    void lOrdreEstCeluiDUneRouletteEuropeenne() {
        int[] attendu = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14,
                31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
        int[] vu = new int[37];
        Set<Integer> distincts = new HashSet<>();
        for (int i = 0; i < 37; i++) {
            vu[i] = RouletteWheel.numberAt(i);
            distincts.add(vu[i]);
            assertEquals(i, RouletteWheel.slot(vu[i]));
        }
        assertArrayEquals(attendu, vu);
        assertEquals(37, distincts.size());
        assertEquals(0D, RouletteWheel.pocketAngle(0), 0D);
    }

    @Test
    void laBilleFinitToujoursSurLeNumeroTirePourToutNumeroEtToutesLesGraines() {
        SplittableRandom graines = new SplittableRandom(7);
        int essais = 0;
        for (int numero = 0; numero < 37; numero++) {
            for (int g = 0; g < 300; g++) {
                int graine = g == 0 ? 0 : graines.nextInt();
                RouletteWheel.Spin lancer = new RouletteWheel.Spin(numero, graine, TICKS);
                for (double age : new double[] {TICKS * RouletteWheel.LAND, TICKS * 0.9D, TICKS - 0.5D, TICKS, TICKS + 5000D}) {
                    RouletteWheel.Pose p = lancer.at(age);
                    assertTrue(p.landed(), "posée à " + age);
                    assertEquals(numero, RouletteWheel.numberUnder(p.ball(), p.wheel()),
                            "numéro " + numero + " graine " + graine + " âge " + age);
                    assertEquals(RouletteWheel.POCKET_RADIUS, p.radius(), 1e-9);
                    double ecart = RouletteWheel.normalize(p.ball() - p.wheel() - RouletteWheel.pocketAngle(numero) + Math.PI);
                    assertEquals(Math.PI, ecart, 1e-6, "au centre de la case");
                }
                essais++;
            }
        }
        assertEquals(37 * 300, essais);
    }

    @Test
    void leMouvementEstContinuEtLaBilleTourneALEnvers() {
        for (int g = 0; g < 200; g++) {
            RouletteWheel.Spin lancer = new RouletteWheel.Spin(g % 37, g * 977, TICKS);
            RouletteWheel.Pose avant = lancer.at(0);
            for (double age = 0.25D; age <= TICKS; age += 0.25D) {
                RouletteWheel.Pose p = lancer.at(age);
                assertTrue(Math.abs(signe(p.ball() - avant.ball())) < 0.4D, "bille sans saut, graine " + g + " âge " + age);
                assertTrue(Math.abs(p.radius() - avant.radius()) < 0.3D, "rayon sans saut");
                assertTrue(Math.abs(p.height() - avant.height()) < 0.4D, "hauteur sans saut");
                assertTrue(signe(p.wheel() - avant.wheel()) >= -1e-9, "la roue tourne toujours dans le même sens");
                avant = p;
            }
            // Au début, la roue tourne dans un sens et la bille dans l'autre.
            assertTrue(signe(lancer.at(1).wheel() - lancer.at(0).wheel()) > 0);
            assertTrue(signe(lancer.at(1).ball() - lancer.at(0).ball()) < 0);
            // La roue ralentit puis s'arrête.
            double debut = signe(lancer.at(2).wheel() - lancer.at(1).wheel());
            double milieu = signe(lancer.at(TICKS / 2 + 1).wheel() - lancer.at(TICKS / 2).wheel());
            double fin = signe(lancer.at(TICKS).wheel() - lancer.at(TICKS - 1).wheel());
            assertTrue(debut > milieu && milieu > fin && fin >= 0 && fin < 0.01D, debut + " " + milieu + " " + fin);
            assertEquals(lancer.at(TICKS).wheel(), lancer.at(TICKS + 1000).wheel(), 0D);
        }
    }

    @Test
    void surLaPisteLaBilleResteVisiblementAContresensDeLaRoue() {
        for (int g = 0; g < 2000; g++) {
            RouletteWheel.Spin lancer = new RouletteWheel.Spin(g % 37, g * 31 + 5, TICKS);
            for (int age = 0; age < TICKS * RouletteWheel.DESCEND; age++) {
                double degres = Math.toDegrees(signe(lancer.at(age + 1).ball() - lancer.at(age).ball()));
                assertTrue(degres < -3D, "vue de la salle, la bille recule d'au moins 3 degrés par tic : graine " + g
                        + " âge " + age + ", " + degres);
            }
        }
    }

    @Test
    void laBilleToucheUnOuDeuxDeflecteurs() {
        Set<Integer> nombres = new HashSet<>();
        for (int g = 0; g < 500; g++) {
            RouletteWheel.Spin lancer = new RouletteWheel.Spin(g % 37, g * 7919 + 3, TICKS);
            double[] chocs = lancer.touchTicks();
            nombres.add(chocs.length);
            for (double t : chocs) {
                RouletteWheel.Pose p = lancer.at(t);
                double pas = RouletteWheel.TWO_PI / RouletteWheel.DEFLECTORS;
                double reste = RouletteWheel.normalize(p.ball()) % pas;
                assertTrue(Math.min(reste, pas - reste) < 1e-6, "sur un déflecteur, graine " + g);
                assertTrue(t < TICKS * RouletteWheel.LAND);
            }
            assertTrue(Math.abs(lancer.at(chocs[0]).radius() - RouletteWheel.DEFLECTOR_RADIUS) < 0.05D);
        }
        assertEquals(Set.of(1, 2), nombres);
    }

    @Test
    void deuxJeuxCalculentLeMemeMouvement() {
        RouletteWheel.Spin a = new RouletteWheel.Spin(17, 123456, TICKS);
        RouletteWheel.Spin b = new RouletteWheel.Spin(17, 123456, TICKS);
        for (double age = 0; age <= TICKS; age += 1.5D) {
            assertEquals(a.at(age), b.at(age));
        }
    }

    private static double signe(double delta) {
        double d = RouletteWheel.normalize(delta);
        return d > Math.PI ? d - RouletteWheel.TWO_PI : d;
    }
}
