package dev.oneforallsurvival.substance;

/**
 * La poussière d'épave (feature 135), sans Minecraft. Une dose pendant la montée n'ajoute rien ; pendant la descente,
 * elle relance une montée et la descente suivante dure trois minutes de plus que celle qu'elle interrompt.
 */
public final class DustRules {

    public static final int RUSH_TICKS = 1200;
    public static final int CRASH_TICKS = 3600;

    /** Ce que fait une dose : rien, ou une montée suivie d'une descente de {@code nextCrash} ticks. */
    public record Dose(boolean starts, int nextCrash) {}

    private DustRules() {}

    /**
     * @param rushing       une montée est en cours
     * @param crashing      une descente est en cours
     * @param crashLength   la durée prévue de cette descente, en entier
     */
    public static Dose dose(boolean rushing, boolean crashing, int crashLength) {
        if (rushing) {
            return new Dose(false, 0);
        }
        return new Dose(true, crashing ? Math.max(CRASH_TICKS, crashLength) + CRASH_TICKS : CRASH_TICKS);
    }
}
