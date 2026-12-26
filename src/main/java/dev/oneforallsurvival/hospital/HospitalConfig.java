package dev.oneforallsurvival.hospital;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages de l'hôpital alimenté (lot M5). Fichier SERVER ({@code oneforallsurvival-hospital.toml}), section
 * {@code hospital}, rechargé sans redémarrage ; les lecteurs retombent sur les valeurs de départ tant que le fichier
 * n'est pas chargé.
 */
public final class HospitalConfig {

    static final int DEFAULT_CABINET_CAPACITY = 6000;
    static final int DEFAULT_CABINET_MAX_RECEIVE = 200;
    static final int DEFAULT_CABINET_RADIUS = 8;
    static final int DEFAULT_CABINET_STANDBY = 2;
    static final int DEFAULT_CABINET_SCAN_TICKS = 40;
    static final int DEFAULT_STATION_REACH = 8;
    static final double DEFAULT_LYING_MAX_DISTANCE = 2.5;
    static final int DEFAULT_XRAY_POSE_TICKS = 60;
    static final int DEFAULT_XRAY_STAND_RANGE = 6;
    static final double DEFAULT_XRAY_FRONT_RANGE = 1.5;
    static final int DEFAULT_XRAY_LOAD = 25;
    static final int DEFAULT_AUTOCLAVE_CAPACITY = 4000;
    static final int DEFAULT_AUTOCLAVE_CYCLE_TICKS = 400;
    static final int DEFAULT_AUTOCLAVE_ENERGY = 20;
    static final int DEFAULT_AUTOCLAVE_WATER = 250;
    static final int DEFAULT_CENTRIFUGE_SECONDS = 30;
    static final double DEFAULT_REFRIGERATED_FACTOR = 0.7;
    static final int DEFAULT_CENTRIFUGE_LOAD = 15;
    static final int DEFAULT_PURIFIER_SECONDS = 20;
    static final int DEFAULT_PURIFIER_LOAD = 8;
    static final double DEFAULT_OPERATION_WRONG_COST = 1.0;
    static final int DEFAULT_OPERATION_ABANDON_SECONDS = 30;
    static final int DEFAULT_ANESTHESIA_RANGE = 3;
    static final int DEFAULT_OPERATION_REACH = 6;
    static final int DEFAULT_ANAESTHESIA_LOAD = 10;
    static final int DEFAULT_ANAESTHESIA_MAX_NO_POWER = 300;
    static final int DEFAULT_OPERATION_IDLE_SECONDS = 300;
    static final int DEFAULT_BALANCE_LOAD = 5;
    static final int DEFAULT_ISOLATOR_LOAD = 12;
    static final int DEFAULT_CAPSULE_LOAD = 10;
    static final int DEFAULT_BOTTLE_LOAD = 6;
    static final double DEFAULT_BED_HEAL_POINTS = 1.0;
    static final int DEFAULT_BED_HEAL_SECONDS = 60;
    static final int DEFAULT_BED_RECORD_SECONDS = 60;
    static final double DEFAULT_MONITOR_FACTOR = 2.0;
    static final double DEFAULT_IV_FACTOR = 1.5;
    static final double DEFAULT_BED_MAX_FACTOR = 3.0;
    static final double DEFAULT_BONUS_RANGE = 2.0;
    static final int DEFAULT_MONITOR_LOAD = 6;
    static final int DEFAULT_IV_SECONDS = 300;
    static final double DEFAULT_IV_RANGE = 3.0;
    static final double DEFAULT_SLEEP_HEAL_FACTOR = 0.5;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue CABINET_CAPACITY;
    private static final ForgeConfigSpec.IntValue CABINET_MAX_RECEIVE;
    private static final ForgeConfigSpec.IntValue CABINET_RADIUS;
    private static final ForgeConfigSpec.IntValue CABINET_STANDBY;
    private static final ForgeConfigSpec.IntValue CABINET_SCAN_TICKS;
    private static final ForgeConfigSpec.IntValue STATION_REACH;
    private static final ForgeConfigSpec.DoubleValue LYING_MAX_DISTANCE;
    private static final ForgeConfigSpec.IntValue XRAY_POSE_TICKS;
    private static final ForgeConfigSpec.IntValue XRAY_STAND_RANGE;
    private static final ForgeConfigSpec.DoubleValue XRAY_FRONT_RANGE;
    private static final ForgeConfigSpec.IntValue XRAY_LOAD;
    private static final ForgeConfigSpec.IntValue AUTOCLAVE_CAPACITY;
    private static final ForgeConfigSpec.IntValue AUTOCLAVE_CYCLE_TICKS;
    private static final ForgeConfigSpec.IntValue AUTOCLAVE_ENERGY;
    private static final ForgeConfigSpec.IntValue AUTOCLAVE_WATER;
    private static final ForgeConfigSpec.IntValue CENTRIFUGE_SECONDS;
    private static final ForgeConfigSpec.DoubleValue REFRIGERATED_FACTOR;
    private static final ForgeConfigSpec.IntValue CENTRIFUGE_LOAD;
    private static final ForgeConfigSpec.IntValue PURIFIER_SECONDS;
    private static final ForgeConfigSpec.IntValue PURIFIER_LOAD;
    private static final ForgeConfigSpec.DoubleValue OPERATION_WRONG_COST;
    private static final ForgeConfigSpec.IntValue OPERATION_ABANDON_SECONDS;
    private static final ForgeConfigSpec.IntValue ANESTHESIA_RANGE;
    private static final ForgeConfigSpec.IntValue OPERATION_REACH;
    private static final ForgeConfigSpec.IntValue ANAESTHESIA_LOAD;
    private static final ForgeConfigSpec.IntValue ANAESTHESIA_MAX_NO_POWER;
    private static final ForgeConfigSpec.IntValue OPERATION_IDLE_SECONDS;
    private static final ForgeConfigSpec.IntValue BALANCE_LOAD;
    private static final ForgeConfigSpec.IntValue ISOLATOR_LOAD;
    private static final ForgeConfigSpec.IntValue CAPSULE_LOAD;
    private static final ForgeConfigSpec.IntValue BOTTLE_LOAD;
    private static final ForgeConfigSpec.DoubleValue BED_HEAL_POINTS;
    private static final ForgeConfigSpec.IntValue BED_HEAL_SECONDS;
    private static final ForgeConfigSpec.IntValue BED_RECORD_SECONDS;
    private static final ForgeConfigSpec.DoubleValue MONITOR_FACTOR;
    private static final ForgeConfigSpec.DoubleValue IV_FACTOR;
    private static final ForgeConfigSpec.DoubleValue BED_MAX_FACTOR;
    private static final ForgeConfigSpec.DoubleValue BONUS_RANGE;
    private static final ForgeConfigSpec.IntValue MONITOR_LOAD;
    private static final ForgeConfigSpec.IntValue IV_SECONDS;
    private static final ForgeConfigSpec.DoubleValue IV_RANGE;
    private static final ForgeConfigSpec.DoubleValue SLEEP_HEAL_FACTOR;
    private static final ForgeConfigSpec.BooleanValue REQUIRES_POWER;

    /** Réglage d'essai : remplace le réglage du fichier tant qu'il n'est pas nul. */
    private static volatile Boolean powerOverride;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Hôpital : coffret électrique médical et blocs alimentés (lot M5).").push("hospital");
        CABINET_CAPACITY = builder
                .comment("Réserve du coffret électrique médical, en FE. Lue à la pose : un coffret déjà posé garde la sienne",
                        "jusqu'à son rechargement.")
                .defineInRange("cabinetCapacity", DEFAULT_CABINET_CAPACITY, 1, 1_000_000);
        CABINET_MAX_RECEIVE = builder
                .comment("FE par tick que le coffret accepte de recevoir (comme les autres machines de la ville : 200).",
                        "Lue à la pose, comme la réserve.")
                .defineInRange("cabinetMaxReceive", DEFAULT_CABINET_MAX_RECEIVE, 1, 1_000_000);
        CABINET_RADIUS = builder
                .comment("Rayon, en blocs, dans lequel le coffret alimente les blocs du tag oneforallsurvival:powered_medical",
                        "(distance entre le centre du coffret et celui du bloc, bornes comprises).")
                .defineInRange("cabinetRadius", DEFAULT_CABINET_RADIUS, 1, 32);
        CABINET_STANDBY = builder
                .comment("FE par tick que le coffret consomme tant qu'au moins un bloc alimentable est dans son rayon.")
                .defineInRange("cabinetStandby", DEFAULT_CABINET_STANDBY, 0, 10_000);
        CABINET_SCAN_TICKS = builder
                .comment("Ticks entre deux relevés des blocs de la salle (un bloc posé ou cassé à portée en demande aussi un).")
                .defineInRange("cabinetScanTicks", DEFAULT_CABINET_SCAN_TICKS, 5, 1200);
        STATION_REACH = builder
                .comment("Distance maximale, en blocs, entre un joueur et la station dont un paquet du client demande un geste",
                        "(le serveur refuse au-delà : un paquet forgé ne pilote pas une station lointaine).")
                .defineInRange("stationReach", DEFAULT_STATION_REACH, 1, 32);
        LYING_MAX_DISTANCE = builder
                .comment("Distance maximale, en blocs, entre un joueur allongé et son point d'ancrage (table, lit) : au-delà,",
                        "poussé ou téléporté, il est libéré (lot M5, tâche 3).")
                .defineInRange("lyingMaxDistance", DEFAULT_LYING_MAX_DISTANCE, 0.5, 16.0);
        XRAY_POSE_TICKS = builder
                .comment("Durée de la pose d'une radiographie, en ticks (20 = 1 s) : le patient ne doit pas bouger pendant ce temps.")
                .defineInRange("xrayPoseTicks", DEFAULT_XRAY_POSE_TICKS, 1, 1200);
        XRAY_STAND_RANGE = builder
                .comment("Distance maximale, en blocs, entre la machine de radiographie et le support devant lequel se tient le patient.")
                .defineInRange("xrayStandRange", DEFAULT_XRAY_STAND_RANGE, 1, 32);
        XRAY_FRONT_RANGE = builder
                .comment("Distance maximale, en blocs, entre le centre du support de radiographie et le patient, du côté où le support regarde.")
                .defineInRange("xrayFrontRange", DEFAULT_XRAY_FRONT_RANGE, 0.6, 8.0);
        XRAY_LOAD = builder
                .comment("FE par tick que la machine de radiographie consomme pendant la pose, en plus de la veille du coffret",
                        "(rien avant ni après la pose).")
                .defineInRange("xrayLoad", DEFAULT_XRAY_LOAD, 0, 10_000);
        AUTOCLAVE_CAPACITY = builder
                .comment("Réserve d'énergie de l'autoclave, en FE (lue à la pose : un autoclave déjà posé garde la sienne jusqu'à son",
                        "rechargement). Au plus 30 000 : le menu envoie ce nombre au client sur 16 bits.")
                .defineInRange("autoclaveCapacity", DEFAULT_AUTOCLAVE_CAPACITY, 20, 30_000);
        AUTOCLAVE_CYCLE_TICKS = builder
                .comment("Durée d'un cycle de l'autoclave, en ticks de travail (20 = 1 s) : à la fin, tous les instruments sales",
                        "présents deviennent stériles. Le temps n'avance que sous courant.")
                .defineInRange("autoclaveCycleTicks", DEFAULT_AUTOCLAVE_CYCLE_TICKS, 1, 72_000);
        AUTOCLAVE_ENERGY = builder
                .comment("FE par tick que l'autoclave consomme en travaillant. Au plus 200 : c'est ce que sa réserve reçoit par tick.")
                .defineInRange("autoclaveEnergy", DEFAULT_AUTOCLAVE_ENERGY, 1, 200);
        AUTOCLAVE_WATER = builder
                .comment("Eau potable, en mB, qu'un cycle de l'autoclave consomme (sa cuve en tient 2 000).")
                .defineInRange("autoclaveWater", DEFAULT_AUTOCLAVE_WATER, 1, 2000);
        CENTRIFUGE_SECONDS = builder
                .comment("Durée, en secondes, d'un traitement de la centrifugeuse. Il n'avance que sous courant : une coupure le",
                        "suspend sans rien perdre. Au plus 1 500 s : le menu envoie la durée au client sur 16 bits.")
                .defineInRange("centrifugeSeconds", DEFAULT_CENTRIFUGE_SECONDS, 1, 1500);
        REFRIGERATED_FACTOR = builder
                .comment("Part de la durée que prend la centrifugeuse réfrigérée (0,7 : 30 % plus rapide que la centrifugeuse).")
                .defineInRange("refrigeratedFactor", DEFAULT_REFRIGERATED_FACTOR, 0.05, 1.0);
        CENTRIFUGE_LOAD = builder
                .comment("FE par tick que la centrifugeuse consomme pendant un traitement, en plus de la veille du coffret",
                        "(rien avant ni après le traitement, rien pendant une coupure).")
                .defineInRange("centrifugeLoad", DEFAULT_CENTRIFUGE_LOAD, 0, 10_000);
        PURIFIER_SECONDS = builder
                .comment("Durée, en secondes, d'un traitement du purificateur (même règle que la centrifugeuse).",
                        "Au plus 1 500 s : le menu envoie la durée au client sur 16 bits.")
                .defineInRange("purifierSeconds", DEFAULT_PURIFIER_SECONDS, 1, 1500);
        PURIFIER_LOAD = builder
                .comment("FE par tick que le purificateur consomme pendant un traitement, en plus de la veille du coffret.")
                .defineInRange("purifierLoad", DEFAULT_PURIFIER_LOAD, 0, 10_000);
        OPERATION_WRONG_COST = builder
                .comment("Points de partie que coûte un mauvais instrument en opération (à la partie la plus touchée, jamais",
                        "sous le plancher des blessés). Un type d'opération peut avoir le sien (wrong_cost).")
                .defineInRange("operationWrongCost", DEFAULT_OPERATION_WRONG_COST, 0.0, 100.0);
        OPERATION_ABANDON_SECONDS = builder
                .comment("Secondes pendant lesquelles le médecin peut manquer (parti, déconnecté, sans rôle) avant que le patient",
                        "se réveille ; aussi le temps que le patient a pour accepter l'anesthésie.")
                .defineInRange("operationAbandonSeconds", DEFAULT_OPERATION_ABANDON_SECONDS, 1, 3600);
        ANESTHESIA_RANGE = builder
                .comment("Distance maximale, en blocs, entre la table d'opération et la machine d'anesthésie.")
                .defineInRange("anesthesiaRange", DEFAULT_ANESTHESIA_RANGE, 1, 16);
        OPERATION_REACH = builder
                .comment("Distance maximale, en blocs, entre le médecin et la table pendant l'opération (et pour y placer un",
                        "blessé à terre).")
                .defineInRange("operationReach", DEFAULT_OPERATION_REACH, 1, 32);
        ANAESTHESIA_LOAD = builder
                .comment("FE par tick que la machine d'anesthésie consomme pendant une opération, en plus de la veille du coffret.")
                .defineInRange("anaesthesiaLoad", DEFAULT_ANAESTHESIA_LOAD, 0, 10_000);
        ANAESTHESIA_MAX_NO_POWER = builder
                .comment("Secondes sans courant au bout desquelles un patient anesthésié est réveillé (garde-fou) ; une coupure",
                        "plus courte suspend l'opération.")
                .defineInRange("anaesthesiaMaxSecondsNoPower", DEFAULT_ANAESTHESIA_MAX_NO_POWER, 1, 3600);
        OPERATION_IDLE_SECONDS = builder
                .comment("Secondes sans qu'aucun instrument ne soit présenté au bout desquelles un patient anesthésié est",
                        "réveillé, même si le médecin est resté à côté.")
                .defineInRange("operationIdleSeconds", DEFAULT_OPERATION_IDLE_SECONDS, 10, 3600);
        BALANCE_LOAD = builder
                .comment("FE par tick que la balance analytique demande au coffret pendant une pesée.")
                .defineInRange("balanceLoad", DEFAULT_BALANCE_LOAD, 0, 1000);
        ISOLATOR_LOAD = builder
                .comment("FE par tick de l'isolateur de préparation pendant un lot.")
                .defineInRange("isolatorLoad", DEFAULT_ISOLATOR_LOAD, 0, 1000);
        CAPSULE_LOAD = builder
                .comment("FE par tick de la machine à gélules pendant un lot.")
                .defineInRange("capsuleLoad", DEFAULT_CAPSULE_LOAD, 0, 1000);
        BOTTLE_LOAD = builder
                .comment("FE par tick de l'embouteilleuse pendant un lot.")
                .defineInRange("bottleLoad", DEFAULT_BOTTLE_LOAD, 0, 1000);
        BED_HEAL_POINTS = builder
                .comment("Vie rendue à chaque partie du corps à la fin d'une période de repos au lit d'hôpital.")
                .defineInRange("bedHealPoints", DEFAULT_BED_HEAL_POINTS, 0.1, 20.0);
        BED_HEAL_SECONDS = builder
                .comment("Secondes d'une période de repos au lit, sans bonus.")
                .defineInRange("bedHealSeconds", DEFAULT_BED_HEAL_SECONDS, 1, 3600);
        BED_RECORD_SECONDS = builder
                .comment("Secondes au lit à partir desquelles le séjour est noté au dossier médical.")
                .defineInRange("bedRecordSeconds", DEFAULT_BED_RECORD_SECONDS, 0, 3600);
        MONITOR_FACTOR = builder
                .comment("Vitesse du repos avec un moniteur ou une unité de tête de lit alimentés (les deux ne s'ajoutent pas).")
                .defineInRange("monitorFactor", DEFAULT_MONITOR_FACTOR, 1.0, 10.0);
        IV_FACTOR = builder
                .comment("Vitesse du repos avec une perfusion en cours, en plus du moniteur.")
                .defineInRange("ivFactor", DEFAULT_IV_FACTOR, 1.0, 10.0);
        BED_MAX_FACTOR = builder
                .comment("Plafond des bonus du lit.")
                .defineInRange("bedMaxFactor", DEFAULT_BED_MAX_FACTOR, 1.0, 20.0);
        BONUS_RANGE = builder
                .comment("Distance, en blocs, entre le lit (ou sa tête) et un moniteur.")
                .defineInRange("bonusRange", DEFAULT_BONUS_RANGE, 1.0, 8.0);
        MONITOR_LOAD = builder
                .comment("FE par tick d'un moniteur ou d'une unité en marche (un patient à portée).")
                .defineInRange("monitorLoad", DEFAULT_MONITOR_LOAD, 0, 10000);
        IV_SECONDS = builder
                .comment("Secondes de présence d'un patient que dure un kit de perfusion.")
                .defineInRange("ivSeconds", DEFAULT_IV_SECONDS, 1, 3600);
        IV_RANGE = builder
                .comment("Distance, en blocs, entre le lit (ou sa tête) et une perche à perfusion.")
                .defineInRange("ivRange", DEFAULT_IV_RANGE, 1.0, 8.0);
        SLEEP_HEAL_FACTOR = builder
                .comment("Part gardée du soin que First Aid donne au réveil d'une nuit dans un lit ordinaire (1 : sans changement).")
                .defineInRange("sleepHealFactor", DEFAULT_SLEEP_HEAL_FACTOR, 0.0, 1.0);
        REQUIRES_POWER = builder
                .comment("Faux (défaut) : les appareils de la salle marchent sans électricité, le coffret suffit à les rattacher."
                        + " Vrai : la salle n'est servie que si son coffret est alimenté en énergie.")
                .define("requiresPower", false);
        builder.pop();
        SPEC = builder.build();
    }

    private HospitalConfig() {}

    public static int cabinetCapacity() {
        try {
            return CABINET_CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CABINET_CAPACITY;
        }
    }

    public static int cabinetMaxReceive() {
        try {
            return CABINET_MAX_RECEIVE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CABINET_MAX_RECEIVE;
        }
    }

    public static int cabinetRadius() {
        try {
            return CABINET_RADIUS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CABINET_RADIUS;
        }
    }

    public static int cabinetStandby() {
        try {
            return CABINET_STANDBY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CABINET_STANDBY;
        }
    }

    public static int cabinetScanTicks() {
        try {
            return CABINET_SCAN_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CABINET_SCAN_TICKS;
        }
    }

    public static int stationReach() {
        try {
            return STATION_REACH.get();
        } catch (IllegalStateException e) {
            return DEFAULT_STATION_REACH;
        }
    }

    public static double lyingMaxDistance() {
        try {
            return LYING_MAX_DISTANCE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_LYING_MAX_DISTANCE;
        }
    }

    public static int xrayPoseTicks() {
        try {
            return XRAY_POSE_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_XRAY_POSE_TICKS;
        }
    }

    public static int xrayStandRange() {
        try {
            return XRAY_STAND_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_XRAY_STAND_RANGE;
        }
    }

    public static double xrayFrontRange() {
        try {
            return XRAY_FRONT_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_XRAY_FRONT_RANGE;
        }
    }

    public static int xrayLoad() {
        try {
            return XRAY_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_XRAY_LOAD;
        }
    }

    public static int autoclaveCapacity() {
        try {
            return AUTOCLAVE_CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_AUTOCLAVE_CAPACITY;
        }
    }

    public static int autoclaveCycleTicks() {
        try {
            return AUTOCLAVE_CYCLE_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_AUTOCLAVE_CYCLE_TICKS;
        }
    }

    public static int autoclaveEnergy() {
        try {
            return AUTOCLAVE_ENERGY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_AUTOCLAVE_ENERGY;
        }
    }

    public static int autoclaveWater() {
        try {
            return AUTOCLAVE_WATER.get();
        } catch (IllegalStateException e) {
            return DEFAULT_AUTOCLAVE_WATER;
        }
    }

    public static int centrifugeSeconds() {
        try {
            return CENTRIFUGE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CENTRIFUGE_SECONDS;
        }
    }

    public static double refrigeratedFactor() {
        try {
            return REFRIGERATED_FACTOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_REFRIGERATED_FACTOR;
        }
    }

    public static int centrifugeLoad() {
        try {
            return CENTRIFUGE_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CENTRIFUGE_LOAD;
        }
    }

    public static int purifierSeconds() {
        try {
            return PURIFIER_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PURIFIER_SECONDS;
        }
    }

    public static int purifierLoad() {
        try {
            return PURIFIER_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PURIFIER_LOAD;
        }
    }

    public static double operationWrongCost() {
        try {
            return OPERATION_WRONG_COST.get();
        } catch (IllegalStateException e) {
            return DEFAULT_OPERATION_WRONG_COST;
        }
    }

    public static int operationAbandonSeconds() {
        try {
            return OPERATION_ABANDON_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_OPERATION_ABANDON_SECONDS;
        }
    }

    public static int anesthesiaRange() {
        try {
            return ANESTHESIA_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANESTHESIA_RANGE;
        }
    }

    public static int operationReach() {
        try {
            return OPERATION_REACH.get();
        } catch (IllegalStateException e) {
            return DEFAULT_OPERATION_REACH;
        }
    }

    public static int anaesthesiaLoad() {
        try {
            return ANAESTHESIA_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANAESTHESIA_LOAD;
        }
    }

    public static int operationIdleSeconds() {
        try {
            return OPERATION_IDLE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_OPERATION_IDLE_SECONDS;
        }
    }

    public static int anaesthesiaMaxSecondsNoPower() {
        try {
            return ANAESTHESIA_MAX_NO_POWER.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANAESTHESIA_MAX_NO_POWER;
        }
    }

    public static int balanceLoad() {
        try {
            return BALANCE_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BALANCE_LOAD;
        }
    }

    public static int isolatorLoad() {
        try {
            return ISOLATOR_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ISOLATOR_LOAD;
        }
    }

    public static int capsuleLoad() {
        try {
            return CAPSULE_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CAPSULE_LOAD;
        }
    }

    public static int bottleLoad() {
        try {
            return BOTTLE_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BOTTLE_LOAD;
        }
    }

    public static double bedHealPoints() {
        try {
            return BED_HEAL_POINTS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BED_HEAL_POINTS;
        }
    }

    public static int bedHealSeconds() {
        try {
            return BED_HEAL_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BED_HEAL_SECONDS;
        }
    }

    public static int bedRecordSeconds() {
        try {
            return BED_RECORD_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BED_RECORD_SECONDS;
        }
    }

    public static double monitorFactor() {
        try {
            return MONITOR_FACTOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_MONITOR_FACTOR;
        }
    }

    public static double ivFactor() {
        try {
            return IV_FACTOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_IV_FACTOR;
        }
    }

    public static double bedMaxFactor() {
        try {
            return BED_MAX_FACTOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BED_MAX_FACTOR;
        }
    }

    public static double bonusRange() {
        try {
            return BONUS_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BONUS_RANGE;
        }
    }

    public static int monitorLoad() {
        try {
            return MONITOR_LOAD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_MONITOR_LOAD;
        }
    }

    public static int ivSeconds() {
        try {
            return IV_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_IV_SECONDS;
        }
    }

    public static double ivRange() {
        try {
            return IV_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_IV_RANGE;
        }
    }

    public static double sleepHealFactor() {
        try {
            return SLEEP_HEAL_FACTOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLEEP_HEAL_FACTOR;
        }
    }

    /** L'hôpital exige-t-il de l'énergie dans le coffret pour que la salle réponde ? */
    public static boolean requiresPower() {
        Boolean forced = powerOverride;
        if (forced != null) {
            return forced;
        }
        try {
            return REQUIRES_POWER.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** Pour les essais : force le réglage (nul pour revenir à celui du fichier). */
    public static void forcePowerRequirement(Boolean required) {
        powerOverride = required;
    }
}
