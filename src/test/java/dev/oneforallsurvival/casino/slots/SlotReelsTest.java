package dev.oneforallsurvival.casino.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** Les rouleaux : la bande, le choix de la case d'arrêt et le mouvement calculé à rebours. */
class SlotReelsTest {

    @Test
    void chaqueSymboleFigureSurLaBande() {
        for (SlotSymbol symbol : SlotSymbol.values()) {
            boolean found = false;
            for (SlotSymbol s : SlotReels.STRIP) {
                found |= s == symbol;
            }
            assertTrue(found, symbol + " doit figurer sur la bande");
        }
    }

    @Test
    void laCaseChoisieMontreLeSymboleTire() {
        Random random = new Random(3);
        for (SlotSymbol symbol : SlotSymbol.values()) {
            for (int i = 0; i < 50; i++) {
                int stop = SlotReels.stopFor(symbol, random::nextInt);
                assertTrue(stop >= 0 && stop < SlotReels.length());
                assertEquals(symbol, SlotReels.symbolAt(stop));
            }
        }
    }

    @Test
    void leTourneEstToujoursPoseSurLaCaseTireeALArret() {
        for (int stop = 0; stop < SlotReels.length(); stop++) {
            for (int spin : new int[] {40, 80, 200}) {
                for (int reel = 0; reel < SlotReels.REELS; reel++) {
                    int stopTick = SlotReels.stopTick(reel, spin);
                    assertEquals(stop, SlotReels.position(stop, stopTick, stopTick), 0.0F, "à l'arrêt exact");
                    assertEquals(stop, SlotReels.position(stop, stopTick + 1, stopTick), 0.0F, "après l'arrêt");
                    assertEquals(stop, SlotReels.position(stop, stopTick + 500, stopTick), 0.0F, "longtemps après");
                    // et le symbole montré par la case la plus proche est le symbole tiré
                    float at = SlotReels.position(stop, stopTick, stopTick);
                    assertEquals(SlotReels.symbolAt(stop), SlotReels.symbolAt(Math.round(at)));
                }
            }
        }
    }

    @Test
    void lesRouleauxSArretentUnAUnDansLOrdre() {
        int spin = 80;
        assertEquals(40, SlotReels.stopTick(0, spin));
        assertEquals(60, SlotReels.stopTick(1, spin));
        assertEquals(80, SlotReels.stopTick(2, spin));
    }

    @Test
    void leMouvementAvanceSansSautEtFreineAvantLArret() {
        int stopTick = 60;
        float previous = SlotReels.position(5, 0, stopTick);
        float maxStep = 0F;
        for (int tick = 1; tick <= stopTick; tick++) {
            float now = SlotReels.position(5, tick, stopTick);
            assertTrue(now >= previous, "la position n'avance que dans un sens");
            maxStep = Math.max(maxStep, now - previous);
            previous = now;
        }
        assertEquals(SlotReels.SPEED, maxStep, 1e-4F, "la vitesse maximale est SPEED");
        // le dernier pas est plus lent que le plein régime : le rouleau freine
        float last = SlotReels.position(5, stopTick, stopTick) - SlotReels.position(5, stopTick - 1, stopTick);
        assertTrue(last < SlotReels.SPEED / 4F, "pas final " + last);
    }

    /** Pour toute graine de tirage, la case dessinée à l'arrêt est celle du symbole tiré par le serveur. */
    @Test
    void pourToutTirageLesRouleauxFinissentSurLesSymbolesTires() {
        SlotOdds odds = SlotOdds.withFiller(1434);
        Random random = new Random(99);
        for (int i = 0; i < 5_000; i++) {
            SlotSymbol[] symbols = odds.draw(random::nextInt);
            for (int reel = 0; reel < 3; reel++) {
                int stop = SlotReels.stopFor(symbols[reel], random::nextInt);
                float end = SlotReels.position(stop, SlotReels.stopTick(reel, 80) + 3, SlotReels.stopTick(reel, 80));
                assertEquals(symbols[reel], SlotReels.symbolAt(Math.round(end)));
            }
        }
    }
}
