package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.MarkerRules.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class MarkerRulesTest {

    private static final Vec3 ORIGIN = new Vec3(0, 64, 0);

    @Test
    void lesQuatrePointsCardinauxSontAuMilieuDeLeurSecteur() {
        assertEquals(Direction.NORTH, MarkerRules.sector(0, -10));
        assertEquals(Direction.EAST, MarkerRules.sector(10, 0));
        assertEquals(Direction.SOUTH, MarkerRules.sector(0, 10));
        assertEquals(Direction.WEST, MarkerRules.sector(-10, 0));
    }

    @Test
    void lesDiagonalesSontLesSecteursIntermediaires() {
        assertEquals(Direction.NORTH_EAST, MarkerRules.sector(10, -10));
        assertEquals(Direction.SOUTH_EAST, MarkerRules.sector(10, 10));
        assertEquals(Direction.SOUTH_WEST, MarkerRules.sector(-10, 10));
        assertEquals(Direction.NORTH_WEST, MarkerRules.sector(-10, -10));
    }

    @Test
    void lesBornesAVingtDeuxDegresEtDemiTombentDansLeSecteurSuivant() {
        double t = Math.tan(Math.toRadians(22.5));
        // Juste en deçà de 22,5 degrés depuis le nord : encore nord ; juste au-delà : nord-est.
        assertEquals(Direction.NORTH, MarkerRules.sector((t - 1e-6) * 100, -100));
        assertEquals(Direction.NORTH_EAST, MarkerRules.sector((t + 1e-6) * 100, -100));
        // Même frontière de l'autre côté du nord : nord-ouest au-delà.
        assertEquals(Direction.NORTH, MarkerRules.sector(-(t - 1e-6) * 100, -100));
        assertEquals(Direction.NORTH_WEST, MarkerRules.sector(-(t + 1e-6) * 100, -100));
        // 67,5 degrés : entre nord-est et est.
        double t2 = Math.tan(Math.toRadians(67.5));
        assertEquals(Direction.NORTH_EAST, MarkerRules.sector((t2 - 1e-6) * 100, -100));
        assertEquals(Direction.EAST, MarkerRules.sector((t2 + 1e-6) * 100, -100));
    }

    @Test
    void auDessusOuSurPlaceLeNordParDefaut() {
        assertEquals(Direction.NORTH, MarkerRules.sector(0, 0));
        assertEquals(Direction.NORTH, MarkerRules.direction(ORIGIN, new Vec3(0, 90, 0)));
    }

    @Test
    void laDistanceEstArrondieAuBlocLePlusProche() {
        assertEquals(42, MarkerRules.distance(ORIGIN, new Vec3(42.4, 64, 0)));
        assertEquals(43, MarkerRules.distance(ORIGIN, new Vec3(42.5, 64, 0)));
        assertEquals(0, MarkerRules.distance(ORIGIN, new Vec3(0.4, 64, 0)));
        assertEquals(5, MarkerRules.distance(ORIGIN, new Vec3(3, 68, 0)));
    }

    @Test
    void autreMondeNeDonneNiDistanceNiDirection() {
        TranslatableContents c = (TranslatableContents) MarkerRules.describe(ORIGIN, new Vec3(900, 64, 0), false)
                .getContents();
        assertEquals("message.oneforallsurvival.downed.where.other_world", c.getKey());
        assertEquals(0, c.getArgs().length);
    }

    @Test
    void laPhraseNommeLaDistanceEtLaDirection() {
        Component phrase = MarkerRules.describe(ORIGIN, new Vec3(30, 64, -30), true);
        TranslatableContents c = (TranslatableContents) phrase.getContents();
        assertEquals("message.oneforallsurvival.downed.where.many", c.getKey());
        assertEquals(42, c.getArgs()[0]);
        TranslatableContents dir = (TranslatableContents) ((Component) c.getArgs()[1]).getContents();
        assertEquals("message.oneforallsurvival.downed.dir.ne", dir.getKey());
    }

    @Test
    void unSeulBlocSeDitAuSingulier() {
        TranslatableContents c = (TranslatableContents) MarkerRules.describe(ORIGIN, new Vec3(1, 64, 0), true)
                .getContents();
        assertTrue(c.getKey().endsWith("where.one"), c.getKey());
    }
}
