package dev.oneforallsurvival.medical;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du médecin. Fichier SERVER ({@code oneforallsurvival-medical.toml}), section {@code medical}. Les lecteurs
 * retombent sur les valeurs par défaut tant que le fichier n'est pas chargé.
 */
public final class MedicalConfig {

    static final double DEFAULT_FIRST_AID_CAP = 0.75;
    static final double DEFAULT_FLOOR_HEARTS = 2.0;
    static final double DEFAULT_CRITICAL_LIMB_FLOOR = 1.0;
    static final double DEFAULT_WOUNDED_SPEED = -0.20;
    static final double DEFAULT_WOUNDED_MINING = -0.30;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue FIRST_AID_CAP;
    private static final ForgeConfigSpec.DoubleValue FLOOR_HEARTS;
    private static final ForgeConfigSpec.DoubleValue CRITICAL_LIMB_FLOOR;
    private static final ForgeConfigSpec.DoubleValue WOUNDED_SPEED;
    private static final ForgeConfigSpec.DoubleValue WOUNDED_MINING;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Médecin : soins et premiers secours.").push("medical");
        FIRST_AID_CAP = builder
                .comment("Plafond des premiers secours, en fraction de la vie maximale d'une partie du corps (0,75 :",
                        "un pansement ne remonte jamais une partie au-delà des trois quarts). S'applique aux objets",
                        "de premiers secours dont les données (medical_items) ne donnent pas leur propre plafond.")
                .defineInRange("firstAidCap", DEFAULT_FIRST_AID_CAP, 0.05, 1.0);
        FLOOR_HEARTS = builder
                .comment("Plancher des blessés, en cœurs de la barre de vie : un dégât du monde (mob, chute, feu, lave,",
                        "noyade, asphyxie, faim…) ne descend jamais plus bas ; le joueur reste en vie, blessé. Le vide,",
                        "/kill (tag de types de dégâts oneforallsurvival:always_lethal) et un autre joueur tuent encore.")
                .defineInRange("floorHearts", DEFAULT_FLOOR_HEARTS, 0.5, 10.0);
        CRITICAL_LIMB_FLOOR = builder
                .comment("Points que la tête et le torse (les parties qui tuent sous First Aid) gardent toujours face à",
                        "un dégât du monde (1,0 : un demi-cœur).")
                .defineInRange("criticalLimbFloor", DEFAULT_CRITICAL_LIMB_FLOOR, 0.5, 4.0);
        WOUNDED_SPEED = builder
                .comment("Vitesse de marche d'un blessé, en fraction ajoutée (-0,20 : 20 % plus lent).")
                .defineInRange("woundedSpeed", DEFAULT_WOUNDED_SPEED, -0.9, 0.0);
        WOUNDED_MINING = builder
                .comment("Vitesse de minage d'un blessé, en fraction ajoutée (-0,30 : 30 % plus lent).")
                .defineInRange("woundedMining", DEFAULT_WOUNDED_MINING, -0.9, 0.0);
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

    /** Plancher des blessés, en cœurs de la barre de vie. */
    public static float floorHearts() {
        return read(FLOOR_HEARTS, DEFAULT_FLOOR_HEARTS);
    }

    /** Points que la tête et le torse gardent face à un dégât du monde. */
    public static float criticalLimbFloor() {
        return read(CRITICAL_LIMB_FLOOR, DEFAULT_CRITICAL_LIMB_FLOOR);
    }

    /** Vitesse de marche ajoutée d'un blessé (négative). */
    public static float woundedSpeed() {
        return read(WOUNDED_SPEED, DEFAULT_WOUNDED_SPEED);
    }

    /** Vitesse de minage ajoutée d'un blessé (négative). */
    public static float woundedMining() {
        return read(WOUNDED_MINING, DEFAULT_WOUNDED_MINING);
    }

    private static float read(ForgeConfigSpec.DoubleValue value, double fallback) {
        try {
            return value.get().floatValue();
        } catch (IllegalStateException e) {
            return (float) fallback;
        }
    }
}
