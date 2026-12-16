package dev.oneforallsurvival.casino.slots;

import java.util.function.IntUnaryOperator;

/**
 * Les rouleaux vus du joueur : la bande de symboles qui défile derrière la fenêtre, et le calcul de leur mouvement (cahier du
 * casino, feature 120 : « les rouleaux s'animent et s'arrêtent sur le résultat déjà tiré »).
 *
 * <p>La bande est la même pour les trois rouleaux. Le serveur tire d'abord les symboles ({@link SlotOdds}) puis choisit, pour
 * chacun, une case de la bande qui le montre ({@link #stopFor}) : le tirage ne dépend pas de la bande, elle ne sert qu'à
 * dessiner (comme les rouleaux virtuels des vraies machines). Le client calcule la position d'un rouleau à rebours depuis la case
 * d'arrêt : à l'instant d'arrêt la position est exactement la case tirée, quelle que soit la vitesse.
 */
public final class SlotReels {

    /** La bande, dans l'ordre où elle défile (vers le bas) : chaque symbole y figure au moins une fois. */
    public static final SlotSymbol[] STRIP = {
            SlotSymbol.CHERRY, SlotSymbol.PLUM, SlotSymbol.LEMON, SlotSymbol.PLUM, SlotSymbol.BELL, SlotSymbol.PLUM,
            SlotSymbol.CHERRY, SlotSymbol.LEMON, SlotSymbol.BAR, SlotSymbol.PLUM, SlotSymbol.CHERRY, SlotSymbol.BELL,
            SlotSymbol.PLUM, SlotSymbol.SEVEN, SlotSymbol.LEMON, SlotSymbol.PLUM, SlotSymbol.CHERRY, SlotSymbol.DIAMOND,
            SlotSymbol.BELL, SlotSymbol.PLUM};
    public static final int REELS = 3;
    /** Cases par tic au plein régime, et tics du freinage final. */
    public static final float SPEED = 0.9F;
    public static final float BRAKE_TICKS = 16.0F;

    private SlotReels() {}

    public static int length() {
        return STRIP.length;
    }

    /** Le symbole montré par une case de la bande (un entier quelconque est ramené dans la bande). */
    public static SlotSymbol symbolAt(int stop) {
        return STRIP[Math.floorMod(stop, STRIP.length)];
    }

    /** Une case de la bande qui montre ce symbole, choisie avec ce générateur. */
    public static int stopFor(SlotSymbol symbol, IntUnaryOperator random) {
        int count = 0;
        for (SlotSymbol s : STRIP) {
            if (s == symbol) {
                count++;
            }
        }
        int pick = random.applyAsInt(count);
        for (int i = 0; i < STRIP.length; i++) {
            if (STRIP[i] == symbol && pick-- == 0) {
                return i;
            }
        }
        return 0;
    }

    /** Le tic (depuis le tirage du levier) où le rouleau s'arrête : le premier à la moitié, le dernier à la fin du tour. */
    public static int stopTick(int reel, int spinTicks) {
        return switch (reel) {
            case 0 -> spinTicks / 2;
            case 1 -> spinTicks * 3 / 4;
            default -> spinTicks;
        };
    }

    /**
     * La position d'un rouleau, en cases de la bande (non ramenée dans la bande) : {@code age} tics après le levier, il s'arrête
     * à {@code stop} au tic {@code stopTick}. Avant l'arrêt il tourne à {@link #SPEED} puis freine pendant {@link #BRAKE_TICKS} ;
     * à partir de l'arrêt il est posé sur la case.
     */
    public static float position(int stop, float age, int stopTick) {
        float remaining = stopTick - age;
        if (remaining <= 0F) {
            return stop;
        }
        float distance = remaining >= BRAKE_TICKS
                ? SPEED * (remaining - BRAKE_TICKS / 2F)
                : SPEED * remaining * remaining / (2F * BRAKE_TICKS);
        return stop - distance;
    }
}
