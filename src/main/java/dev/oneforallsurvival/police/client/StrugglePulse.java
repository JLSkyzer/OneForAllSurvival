package dev.oneforallsurvival.police.client;

import java.util.Optional;

/**
 * Quand envoyer l'état de la touche « se débattre » (lot P1, tâche 5), pur : « maintenue » à l'appui puis tous les
 * {@value #REPEAT_TICKS} tics (le serveur la tient pour relâchée s'il n'entend rien pendant 2 s), « relâchée » une seule
 * fois, sinon rien. Testé sans le jeu ({@code StrugglePulseTest}).
 */
public final class StrugglePulse {

    public static final int REPEAT_TICKS = 10;

    private boolean held;
    private int since;

    /** Un tic de client : {@code active} vrai si la touche est maintenue par un menotté, sans écran. */
    public Optional<Boolean> tick(boolean active) {
        if (!active) {
            boolean was = held;
            held = false;
            return was ? Optional.of(false) : Optional.empty();
        }
        if (!held || ++since >= REPEAT_TICKS) {
            held = true;
            since = 0;
            return Optional.of(true);
        }
        return Optional.empty();
    }

    /** À la déconnexion : rien à relâcher, le serveur oublie de lui-même. */
    public void reset() {
        held = false;
        since = 0;
    }
}
