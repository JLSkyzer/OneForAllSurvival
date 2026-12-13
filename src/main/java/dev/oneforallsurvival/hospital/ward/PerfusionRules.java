package dev.oneforallsurvival.hospital.ward;

/** Les règles pures d'une perfusion (lot M6) : elle ne s'épuise que sous courant, avec un patient allongé à portée. */
public final class PerfusionRules {

    private PerfusionRules() {}

    /** Les tics restants après un tic : un de moins si le patient est là et le courant aussi, jamais sous zéro. */
    public static int tick(int ticksLeft, boolean patientPresent, boolean powered) {
        int left = Math.max(0, ticksLeft);
        return patientPresent && powered && left > 0 ? left - 1 : left;
    }
}
