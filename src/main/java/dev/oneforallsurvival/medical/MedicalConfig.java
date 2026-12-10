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
    static final int DEFAULT_DOWNED_SECONDS = 300;
    static final double DEFAULT_DOWNED_SPEED = -0.50;
    static final double DEFAULT_DEFIB_BONUS_HEARTS = 1.0;
    static final int DEFAULT_DEFIB_CAPACITY = 3000;
    static final int DEFAULT_DEFIB_COST = 1000;
    static final int DEFAULT_DEFIB_USE_TICKS = 20;
    static final int DEFAULT_DEFIB_COOLDOWN_SECONDS = 10;
    static final int DEFAULT_ASSAULT_TRACE_MAX = 500;
    static final int DEFAULT_RECORD_MAX_LINES = 200;
    static final int DEFAULT_RECORD_NOTE_MAX = 200;
    static final int DEFAULT_RECORD_COPY_LINES = 30;
    static final int DEFAULT_DOCTOR_REVIVE_SECONDS = 10;
    static final int DEFAULT_CONVALESCENCE_SECONDS = 300;
    static final double DEFAULT_CONVALESCENT_SPEED = -0.10;
    static final double DEFAULT_CONVALESCENT_MINING = -0.15;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue FIRST_AID_CAP;
    private static final ForgeConfigSpec.DoubleValue FLOOR_HEARTS;
    private static final ForgeConfigSpec.DoubleValue CRITICAL_LIMB_FLOOR;
    private static final ForgeConfigSpec.DoubleValue WOUNDED_SPEED;
    private static final ForgeConfigSpec.DoubleValue WOUNDED_MINING;
    private static final ForgeConfigSpec.IntValue DOWNED_SECONDS;
    private static final ForgeConfigSpec.DoubleValue DOWNED_SPEED;
    private static final ForgeConfigSpec.DoubleValue DEFIB_BONUS_HEARTS;
    private static final ForgeConfigSpec.IntValue DEFIB_CAPACITY;
    private static final ForgeConfigSpec.IntValue DEFIB_COST;
    private static final ForgeConfigSpec.IntValue DEFIB_USE_TICKS;
    private static final ForgeConfigSpec.IntValue DEFIB_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue ASSAULT_TRACE_MAX;
    private static final ForgeConfigSpec.IntValue RECORD_MAX_LINES;
    private static final ForgeConfigSpec.IntValue RECORD_NOTE_MAX;
    private static final ForgeConfigSpec.IntValue RECORD_COPY_LINES;
    private static final ForgeConfigSpec.IntValue DOCTOR_REVIVE_SECONDS;
    private static final ForgeConfigSpec.IntValue CONVALESCENCE_SECONDS;
    private static final ForgeConfigSpec.DoubleValue CONVALESCENT_SPEED;
    private static final ForgeConfigSpec.DoubleValue CONVALESCENT_MINING;
    private static final ForgeConfigSpec.ConfigValue<String> CANONICAL_BLOOD_TYPE;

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
        DOWNED_SECONDS = builder
                .comment("Temps qu'un joueur mis à terre par un autre joueur attend un médecin, en secondes de jeu connecté",
                        "(300 : cinq minutes). Passé ce délai, il se relève seul, au plancher des blessés.")
                .defineInRange("downedSeconds", DEFAULT_DOWNED_SECONDS, 1, 3600);
        DOWNED_SPEED = builder
                .comment("Vitesse de déplacement d'un joueur à terre, en fraction ajoutée (-0,50 : deux fois plus lent,",
                        "en plus du ramper).")
                .defineInRange("downedSpeed", DEFAULT_DOWNED_SPEED, -0.95, 0.0);
        DEFIB_BONUS_HEARTS = builder
                .comment("Cœurs de la barre de vie rendus en plus du plancher par un relevage au défibrillateur.")
                .defineInRange("defibBonusHearts", DEFAULT_DEFIB_BONUS_HEARTS, 0.0, 10.0);
        DEFIB_CAPACITY = builder
                .comment("Capacité de la batterie du défibrillateur, en FE (3 000 : trois chocs).")
                .defineInRange("defibCapacity", DEFAULT_DEFIB_CAPACITY, 1, 1000000);
        DEFIB_COST = builder
                .comment("Énergie que coûte un choc de défibrillateur, en FE.")
                .defineInRange("defibCost", DEFAULT_DEFIB_COST, 1, 1000000);
        DEFIB_USE_TICKS = builder
                .comment("Durée du geste du défibrillateur, en tics (20 : une seconde). Interrompu comme un soin :",
                        "bouger, un coup, trop de distance.")
                .defineInRange("defibUseTicks", DEFAULT_DEFIB_USE_TICKS, 1, 1200);
        DEFIB_COOLDOWN_SECONDS = builder
                .comment("Délai entre deux chocs d'un même défibrillateur, en secondes.")
                .defineInRange("defibCooldownSeconds", DEFAULT_DEFIB_COOLDOWN_SECONDS, 0, 600);
        ASSAULT_TRACE_MAX = builder
                .comment("Lignes que garde le registre caché des mises à terre et des achèvements (lu par /medical",
                        "traces, niveau 2) ; les plus anciennes partent au-delà.")
                .defineInRange("assaultTraceMax", DEFAULT_ASSAULT_TRACE_MAX, 10, 10000);
        RECORD_MAX_LINES = builder
                .comment("Lignes que garde le dossier médical d'un joueur ; les plus anciennes partent au-delà, les",
                        "notes des médecins en dernier.")
                .defineInRange("recordMaxLines", DEFAULT_RECORD_MAX_LINES, 10, 2000);
        RECORD_NOTE_MAX = builder
                .comment("Longueur d'une note de médecin au dossier, en caractères.")
                .defineInRange("recordNoteMax", DEFAULT_RECORD_NOTE_MAX, 10, 500);
        RECORD_COPY_LINES = builder
                .comment("Lignes (les plus récentes) que porte la copie d'un dossier remise au patient.")
                .defineInRange("recordCopyLines", DEFAULT_RECORD_COPY_LINES, 1, 200);
        DOCTOR_REVIVE_SECONDS = builder
                .comment("Durée du relevage d'un joueur à terre par un médecin (accroupi, main vide, clic droit sur le",
                        "joueur à terre), en secondes. Interrompu comme un soin : bouger, un coup, trop de distance.")
                .defineInRange("doctorReviveSeconds", DEFAULT_DOCTOR_REVIVE_SECONDS, 1, 120);
        CONVALESCENCE_SECONDS = builder
                .comment("Durée de la convalescence donnée après tout relevage (médecin, garde-fou, défibrillateur,",
                        "commande de l'équipe), en secondes de jeu connecté. Elle ne se cumule pas : un nouveau",
                        "relevage la remet à cette durée au plus, jamais à la somme.")
                .defineInRange("convalescenceSeconds", DEFAULT_CONVALESCENCE_SECONDS, 1, 3600);
        CONVALESCENT_SPEED = builder
                .comment("Vitesse de marche d'un convalescent, en fraction ajoutée (-0,10 : 10 % plus lent).")
                .defineInRange("convalescentSpeed", DEFAULT_CONVALESCENT_SPEED, -0.9, 0.0);
        CONVALESCENT_MINING = builder
                .comment("Vitesse de minage d'un convalescent, en fraction ajoutée (-0,15 : 15 % plus lent).")
                .defineInRange("convalescentMining", DEFAULT_CONVALESCENT_MINING, -0.9, 0.0);
        CANONICAL_BLOOD_TYPE = builder
                .comment("Groupe sanguin donné à tout le monde par le mod (Hospitals). Il n'est montré nulle part :",
                        "le changer ne change rien en jeu.")
                .defineInList("canonicalBloodType", BloodNeutralRules.CANONICAL, BloodNeutralRules.TYPES);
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

    /** Temps à terre, en secondes de jeu connecté. */
    public static int downedSeconds() {
        try {
            return DOWNED_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DOWNED_SECONDS;
        }
    }

    /** Vitesse de déplacement ajoutée d'un joueur à terre (négative). */
    public static float downedSpeed() {
        return read(DOWNED_SPEED, DEFAULT_DOWNED_SPEED);
    }

    /** Cœurs rendus en plus du plancher par le défibrillateur. */
    public static float defibBonusHearts() {
        return read(DEFIB_BONUS_HEARTS, DEFAULT_DEFIB_BONUS_HEARTS);
    }

    /** Capacité de la batterie du défibrillateur, en FE. */
    public static int defibCapacity() {
        try {
            return DEFIB_CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_CAPACITY;
        }
    }

    /** FE que coûte un choc. */
    public static int defibCost() {
        try {
            return DEFIB_COST.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_COST;
        }
    }

    /** Durée du geste du défibrillateur, en tics. */
    public static int defibUseTicks() {
        try {
            return DEFIB_USE_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_USE_TICKS;
        }
    }

    /** Délai entre deux chocs, en secondes. */
    public static int defibCooldownSeconds() {
        try {
            return DEFIB_COOLDOWN_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_COOLDOWN_SECONDS;
        }
    }

    /** Lignes gardées par le registre des mises à terre et achèvements. */
    public static int assaultTraceMax() {
        try {
            return ASSAULT_TRACE_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ASSAULT_TRACE_MAX;
        }
    }

    /** Lignes gardées par un dossier médical. */
    public static int recordMaxLines() {
        try {
            return RECORD_MAX_LINES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_MAX_LINES;
        }
    }

    /** Longueur d'une note de médecin. */
    public static int recordNoteMax() {
        try {
            return RECORD_NOTE_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_NOTE_MAX;
        }
    }

    /** Lignes portées par la copie d'un dossier. */
    public static int recordCopyLines() {
        try {
            return RECORD_COPY_LINES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_COPY_LINES;
        }
    }

    /** Durée du relevage par un médecin, en secondes. */
    public static int doctorReviveSeconds() {
        try {
            return DOCTOR_REVIVE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DOCTOR_REVIVE_SECONDS;
        }
    }

    /** Durée de la convalescence après un relevage, en secondes de jeu connecté. */
    public static int convalescenceSeconds() {
        try {
            return CONVALESCENCE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CONVALESCENCE_SECONDS;
        }
    }

    /** Le groupe sanguin de tout le monde. */
    public static String canonicalBloodType() {
        try {
            return CANONICAL_BLOOD_TYPE.get();
        } catch (IllegalStateException e) {
            return BloodNeutralRules.CANONICAL;
        }
    }

    /** Vitesse de marche ajoutée d'un convalescent (négative). */
    public static float convalescentSpeed() {
        return read(CONVALESCENT_SPEED, DEFAULT_CONVALESCENT_SPEED);
    }

    /** Vitesse de minage ajoutée d'un convalescent (négative). */
    public static float convalescentMining() {
        return read(CONVALESCENT_MINING, DEFAULT_CONVALESCENT_MINING);
    }

    private static float read(ForgeConfigSpec.DoubleValue value, double fallback) {
        try {
            return value.get().floatValue();
        } catch (IllegalStateException e) {
            return (float) fallback;
        }
    }
}
