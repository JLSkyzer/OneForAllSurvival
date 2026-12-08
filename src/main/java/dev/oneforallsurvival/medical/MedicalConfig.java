package dev.oneforallsurvival.medical;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du médecin. Fichier SERVER ({@code oneforallsurvival-medical.toml}), section {@code medical}. Les lecteurs
 * retombent sur les valeurs par défaut tant que le fichier n'est pas chargé.
 */
public final class MedicalConfig {

    static final double DEFAULT_FIRST_AID_CAP = 0.75;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue FIRST_AID_CAP;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Médecin : soins et premiers secours.").push("medical");
        FIRST_AID_CAP = builder
                .comment("Plafond des premiers secours, en fraction de la vie maximale d'une partie du corps (0,75 :",
                        "un pansement ne remonte jamais une partie au-delà des trois quarts). S'applique aux objets",
                        "de premiers secours dont les données (medical_items) ne donnent pas leur propre plafond.")
                .defineInRange("firstAidCap", DEFAULT_FIRST_AID_CAP, 0.05, 1.0);
        builder.pop();
        SPEC = builder.build();
    }

    private MedicalConfig() {}

    /** Plafond des premiers secours par défaut, en fraction du maximum d'une partie. */
    public static float firstAidCap() {
        try {
            return FIRST_AID_CAP.get().floatValue();
        } catch (IllegalStateException e) {
            return (float) DEFAULT_FIRST_AID_CAP;
        }
    }
}
