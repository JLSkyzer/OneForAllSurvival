package dev.oneforallsurvival.police.lock;

/** Les règles du crochet, sans Minecraft (essais JUnit). Les tirages sont dans [0, 100). */
public final class LockpickRules {

    private LockpickRules() {}

    /** Ce qu'on force : une serrure posée, ou un meuble de l'économie. */
    public enum Target { NONE, LOCK, SAFE, STALL, TREASURY }

    public enum Outcome {
        /** La serrure cède. */
        SUCCESS,
        /** Raté, le crochet tient. */
        FAILED,
        /** Raté, le crochet casse. */
        BROKEN
    }

    public static Outcome resolve(double successRoll, double breakRoll, int successPercent, int breakPercent) {
        if (successRoll < successPercent) {
            return Outcome.SUCCESS;
        }
        return breakRoll < breakPercent ? Outcome.BROKEN : Outcome.FAILED;
    }
}
