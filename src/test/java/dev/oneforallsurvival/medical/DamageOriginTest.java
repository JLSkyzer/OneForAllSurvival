package dev.oneforallsurvival.medical;

import static dev.oneforallsurvival.medical.DamageOrigin.ALWAYS_LETHAL;
import static dev.oneforallsurvival.medical.DamageOrigin.PLAYER;
import static dev.oneforallsurvival.medical.DamageOrigin.WORLD;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.oneforallsurvival.medical.DamageOrigin.Author;
import dev.oneforallsurvival.medical.DamageOrigin.Delivery;
import org.junit.jupiter.api.Test;

/** La table de décision de {@link DamageOrigin} (Q2 du lot M2) : la lecture des vraies entités est dans les GameTests. */
class DamageOriginTest {

    @Test
    void unCoupDirectDUnVraiJoueurMetATerre() {
        assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.DIRECT));
    }

    @Test
    void uneFlecheDUnJoueurCompteCommeLui() {
        assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.PROJECTILE));
    }

    @Test
    void uneTntAlluméeParUnJoueurCompteCommeLui() {
        assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.PRIMED_TNT));
    }

    @Test
    void uneTntSansAuteurEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.NONE, Delivery.PRIMED_TNT));
    }

    @Test
    void uneFlecheDeSquelettePeEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.MOB, Delivery.PROJECTILE));
    }

    @Test
    void saPropreFlecheOuSaPropreTntEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.VICTIM, Delivery.PROJECTILE));
        assertEquals(WORLD, DamageOrigin.decide(false, Author.VICTIM, Delivery.PRIMED_TNT));
    }

    @Test
    void unDeployeurEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.FAKE_PLAYER, Delivery.DIRECT));
    }

    @Test
    void unLoupApprivoiseEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.MOB, Delivery.DIRECT));
    }

    @Test
    void unAutreChemin_FeuLaveClotureEstLeMonde() {
        assertEquals(WORLD, DamageOrigin.decide(false, Author.NONE, Delivery.OTHER));
        assertEquals(WORLD, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.OTHER));
    }

    @Test
    void leVideEtKillTuentToujoursQuiQueSoitLAuteur() {
        for (Author a : Author.values()) {
            for (Delivery d : Delivery.values()) {
                assertEquals(ALWAYS_LETHAL, DamageOrigin.decide(true, a, d), a + " " + d);
            }
        }
    }
}
