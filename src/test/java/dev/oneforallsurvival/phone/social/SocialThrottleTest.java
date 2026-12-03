package dev.oneforallsurvival.phone.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le frein des gestes sociaux : fenêtre glissante par clé, mémoire bornée. Règle pure, sans monde. */
class SocialThrottleTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    @Test
    void laBorneEstExacte() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertTrue(t.allow(A, 0, 3));
        assertTrue(t.allow(A, 10, 3));
        assertTrue(t.allow(A, 20, 3));
        assertFalse(t.allow(A, 30, 3), "la quatrième dans la fenêtre est refusée");
        assertFalse(t.allow(A, 999, 3));
    }

    @Test
    void laFenetreGlisse() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertTrue(t.allow(A, 0, 2));
        assertTrue(t.allow(A, 500, 2));
        assertFalse(t.allow(A, 600, 2));
        // La première sort de la fenêtre à 1 000 : une place revient, pas deux.
        assertTrue(t.allow(A, 1_000, 2));
        assertFalse(t.allow(A, 1_001, 2));
        assertTrue(t.allow(A, 1_500, 2));
    }

    @Test
    void unGesteRefuseNeCompteJamais() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertTrue(t.allow(A, 0, 1));
        for (int i = 1; i < 500; i++) {
            assertFalse(t.allow(A, i, 1));
        }
        // Les 499 refus n'ont rien prolongé : à 1 000 la place est revenue.
        assertTrue(t.allow(A, 1_000, 1));
        assertEquals(1, t.count(A, 1_000));
    }

    @Test
    void lesClesSontIndependantes() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertTrue(t.allow(A, 0, 1));
        assertFalse(t.allow(A, 1, 1));
        assertTrue(t.allow(B, 1, 1));
    }

    @Test
    void uneLimiteNulleOuNegativeRefuseTout() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertFalse(t.allow(A, 0, 0));
        assertFalse(t.allow(A, 0, -5));
        assertEquals(0, t.tracked(), "un refus n'ouvre aucune entrée");
    }

    @Test
    void uneLimiteReduiteEnCoursDeRouteSApplique() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        for (int i = 0; i < 5; i++) {
            assertTrue(t.allow(A, i, 5));
        }
        assertFalse(t.allow(A, 10, 2), "cinq déjà comptés, la nouvelle limite est 2");
        assertEquals(5, t.count(A, 10));
    }

    @Test
    void uneHorlogeQuiReculeOubliePlutotQueBloquer() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        assertTrue(t.allow(A, 10_000, 1));
        assertFalse(t.allow(A, 10_500, 1));
        // L'horloge revient bien avant le dernier geste : il est tenu pour périmé, jamais bloquant pour toujours.
        assertTrue(t.allow(A, 50, 1));
    }

    @Test
    void lePurgeOublieLesCleSorties() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        t.allow(A, 0, 3);
        t.allow(B, 900, 3);
        assertEquals(2, t.tracked());
        t.purge(1_000);
        assertEquals(1, t.tracked(), "A est sortie de la fenêtre, B y est encore");
        t.purge(2_000);
        assertEquals(0, t.tracked());
    }

    @Test
    void oublierUneCleLaRemetAZero() {
        SocialThrottle<UUID> t = new SocialThrottle<>(1_000, 100);
        t.allow(A, 0, 1);
        assertFalse(t.allow(A, 1, 1));
        t.forget(A);
        assertTrue(t.allow(A, 2, 1));
        t.clear();
        assertEquals(0, t.tracked());
    }

    @Test
    void laMemoireResteBorneSousDixMilleCles() {
        SocialThrottle<UUID> t = new SocialThrottle<>(60_000, 1_000);
        for (int i = 0; i < 10_000; i++) {
            assertTrue(t.allow(new UUID(7, i), i, 6));
            assertTrue(t.tracked() <= 1_000, "entrées gardées : " + t.tracked());
        }
        assertEquals(1_000, t.tracked());
        // Ce qui reste est le plus récent : la dernière clé est encore freinée, la toute première est oubliée.
        for (int i = 0; i < 6; i++) {
            t.allow(new UUID(7, 9_999), 20_000 + i, 6);
        }
        assertFalse(t.allow(new UUID(7, 9_999), 20_010, 6));
        assertEquals(0, t.count(new UUID(7, 0), 20_010));
    }

    @Test
    void parClePeutEtreUnTexte() {
        SocialThrottle<String> t = new SocialThrottle<>(1_000, 10);
        assertTrue(t.allow("phone-1", 0, 1));
        assertFalse(t.allow("phone-1", 1, 1));
    }
}
