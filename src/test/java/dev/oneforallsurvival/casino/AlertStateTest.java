package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AlertStateTest {

    private static final long TEN_MIN = 10L * 60_000L;

    @Test
    void laPremiereAlertePartTout_de_suite() {
        AlertState state = new AlertState();
        AlertState.Step step = state.onShortage(1_000L, 500L);
        assertEquals(AlertState.Kind.FIRST, step.kind());
        assertTrue(state.isShort());
    }

    @Test
    void dixRefusDeSuiteDonnentUneAlertePuisUnRappelGroupe() {
        AlertState state = new AlertState();
        long t = 0L;
        int messages = 0;
        for (int i = 0; i < 10; i++) {
            if (state.onShortage(t, 100L).kind() != AlertState.Kind.NONE) {
                messages++;
            }
            t += 1_000L;
        }
        assertEquals(1, messages, "une seule alerte pour dix refus");
        assertEquals(AlertState.Kind.NONE, state.onTick(t, TEN_MIN).kind(), "pas de rappel avant le délai");
        AlertState.Step reminder = state.onTick(TEN_MIN, TEN_MIN);
        assertEquals(AlertState.Kind.REMINDER, reminder.kind());
        assertEquals(9, reminder.grouped(), "les neuf refus tus sont regroupés");
        assertEquals(AlertState.Kind.NONE, state.onTick(TEN_MIN * 3, TEN_MIN).kind(), "rien de neuf : pas de rappel");
    }

    @Test
    void pasDeRappelSansNouvelEvenement() {
        AlertState state = new AlertState();
        state.onShortage(0L, 100L);
        assertEquals(AlertState.Kind.NONE, state.onTick(TEN_MIN * 5, TEN_MIN).kind());
    }

    @Test
    void laTresorerieRetabilieEstAnnonceeUneFois() {
        AlertState state = new AlertState();
        state.onShortage(0L, 700L);
        assertEquals(700L, state.refusedNeed());
        assertEquals(AlertState.Kind.RECOVERED, state.onRecovered().kind());
        assertFalse(state.isShort());
        assertEquals(0L, state.refusedNeed());
        assertEquals(AlertState.Kind.NONE, state.onRecovered().kind());
    }

    @Test
    void uneNouvelleAlerteApresRetablissementPartDeNouveau() {
        AlertState state = new AlertState();
        state.onShortage(0L, 100L);
        state.onRecovered();
        assertEquals(AlertState.Kind.FIRST, state.onShortage(5L, 100L).kind());
    }

    @Test
    void lePlusGrandBesoinEstRetenu() {
        AlertState state = new AlertState();
        state.onShortage(0L, 300L);
        state.onShortage(1L, 900L);
        state.onShortage(2L, 100L);
        assertEquals(900L, state.refusedNeed());
    }

    @Test
    void sauvegardeEtChargement() {
        AlertState state = new AlertState();
        state.onShortage(42L, 700L);
        state.onShortage(43L, 800L);
        AlertState back = AlertState.load(state.save());
        assertTrue(back.isShort());
        assertEquals(800L, back.refusedNeed());
        assertEquals(1, back.suppressed());
    }
}
