package dev.oneforallsurvival.medical;

import static dev.oneforallsurvival.medical.DamageOrigin.ALWAYS_LETHAL;
import static dev.oneforallsurvival.medical.DamageOrigin.MOB;
import static dev.oneforallsurvival.medical.DamageOrigin.PLAYER;
import static dev.oneforallsurvival.medical.DamageOrigin.WORLD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.DamageOrigin.Author;
import dev.oneforallsurvival.medical.DamageOrigin.Delivery;
import org.junit.jupiter.api.Test;

/**
 * La table de décision de {@link DamageOrigin} (Q2 du lot M2) : la lecture des vraies entités est dans les GameTests. Les
 * tests à trois faits décrivent le monde sans le KO par les mobs ; ceux à quatre faits, avec.
 */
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

    // --- Le KO par les mobs (19/12/2026) : décision à quatre faits, le dernier dit si la règle s'applique ici ---

    @Test
    void unMobMetATerreQuandLaReglePorteIci() {
        for (Delivery d : Delivery.values()) {
            assertEquals(MOB, DamageOrigin.decide(false, Author.MOB, d, true), "mob " + d);
        }
    }

    @Test
    void unMobNeMetPasATerreQuandLaRegleNePortePasIci() {
        for (Delivery d : Delivery.values()) {
            assertEquals(WORLD, DamageOrigin.decide(false, Author.MOB, d, false), "mob " + d);
        }
    }

    @Test
    void sansMobLeMondeResteLeMondeMemeQuandLaReglePorteIci() {
        for (Delivery d : Delivery.values()) {
            assertEquals(WORLD, DamageOrigin.decide(false, Author.NONE, d, true), "sans auteur " + d);
            assertEquals(WORLD, DamageOrigin.decide(false, Author.OTHER, d, true), "autre entité " + d);
            assertEquals(WORLD, DamageOrigin.decide(false, Author.VICTIM, d, true), "soi-même " + d);
            assertEquals(WORLD, DamageOrigin.decide(false, Author.FAKE_PLAYER, d, true), "déployeur " + d);
        }
    }

    @Test
    void unVraiJoueurMetATerrePartoutQuelQueSoitLeReglageDesMobs() {
        for (boolean mobs : new boolean[] {true, false}) {
            assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.DIRECT, mobs));
            assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.PROJECTILE, mobs));
            assertEquals(PLAYER, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.PRIMED_TNT, mobs));
            assertEquals(WORLD, DamageOrigin.decide(false, Author.REAL_PLAYER, Delivery.OTHER, mobs));
        }
    }

    @Test
    void leVideEtKillTuentToujoursMemeParUnMob() {
        for (Author a : Author.values()) {
            for (Delivery d : Delivery.values()) {
                assertEquals(ALWAYS_LETHAL, DamageOrigin.decide(true, a, d, true), a + " " + d);
            }
        }
    }

    @Test
    void seulsLOverworldEtLeNetherLaissentUnMobMettreATerre() {
        assertTrue(DamageOrigin.mobKnockoutDimension("minecraft:overworld"));
        assertTrue(DamageOrigin.mobKnockoutDimension("minecraft:the_nether"));
        assertFalse(DamageOrigin.mobKnockoutDimension("minecraft:the_end"));
        assertFalse(DamageOrigin.mobKnockoutDimension("oneforallsurvival:overworld"));
        assertFalse(DamageOrigin.mobKnockoutDimension("minecraft:overworld_caves"));
        assertFalse(DamageOrigin.mobKnockoutDimension(""));
        assertFalse(DamageOrigin.mobKnockoutDimension(null));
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
