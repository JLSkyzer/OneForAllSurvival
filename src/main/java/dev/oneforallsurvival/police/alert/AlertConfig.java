package dev.oneforallsurvival.police.alert;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du lot P5 : alerte avec repère, sifflet, transmetteur d'alarme et enregistreur de passage. Fichier SERVER
 * ({@code oneforallsurvival-police-alerts.toml}). Les lecteurs retombent sur les valeurs par défaut tant que le fichier n'est
 * pas chargé (essais JUnit compris). Valeurs de départ, à équilibrer en jeu.
 */
public final class AlertConfig {

    static final int DEFAULT_ALERT_MINUTES = 5;
    static final int DEFAULT_ARRIVAL_BLOCKS = 6;
    static final int DEFAULT_WHISTLE_COOLDOWN_SECONDS = 30;
    static final int DEFAULT_ALARM_ENERGY_PER_TICK = 4;
    static final int DEFAULT_ALARM_CAPACITY = 40;
    static final int DEFAULT_ALARM_COOLDOWN_SECONDS = 20;
    static final int DEFAULT_RECORDER_ENERGY_PER_TICK = 6;
    static final int DEFAULT_RECORDER_CAPACITY = 120;
    static final int DEFAULT_RECORDER_MAX_X = 8;
    static final int DEFAULT_RECORDER_MAX_Y = 4;
    static final int DEFAULT_RECORDER_MAX_Z = 8;
    static final int DEFAULT_RECORDER_MAX_LINES = 200;
    static final int DEFAULT_RECORDER_GAP_SECONDS = 10;
    static final int DEFAULT_RECORDER_PULSE_TICKS = 20;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue ALERT_MINUTES;
    private static final ForgeConfigSpec.IntValue ARRIVAL_BLOCKS;
    private static final ForgeConfigSpec.IntValue WHISTLE_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue ALARM_ENERGY_PER_TICK;
    private static final ForgeConfigSpec.IntValue ALARM_CAPACITY;
    private static final ForgeConfigSpec.IntValue ALARM_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue RECORDER_ENERGY_PER_TICK;
    private static final ForgeConfigSpec.IntValue RECORDER_CAPACITY;
    private static final ForgeConfigSpec.IntValue RECORDER_MAX_X;
    private static final ForgeConfigSpec.IntValue RECORDER_MAX_Y;
    private static final ForgeConfigSpec.IntValue RECORDER_MAX_Z;
    private static final ForgeConfigSpec.IntValue RECORDER_MAX_LINES;
    private static final ForgeConfigSpec.IntValue RECORDER_GAP_SECONDS;
    private static final ForgeConfigSpec.IntValue RECORDER_PULSE_TICKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Policier (lot P5) : alertes avec repère, sifflet, transmetteur d'alarme, enregistreur de passage.")
                .push("alerts");
        ALERT_MINUTES = builder
                .comment("Minutes (temps du monde) pendant lesquelles une alerte reste ouverte si personne n'y répond.")
                .defineInRange("alertMinutes", DEFAULT_ALERT_MINUTES, 1, 120);
        ARRIVAL_BLOCKS = builder
                .comment("Distance, en blocs, à laquelle un policier qui arrive sur place clôt l'alerte pour les autres.")
                .defineInRange("arrivalBlocks", DEFAULT_ARRIVAL_BLOCKS, 1, 64);
        WHISTLE_COOLDOWN_SECONDS = builder
                .comment("Secondes entre deux coups de sifflet d'un même joueur.")
                .defineInRange("whistleCooldownSeconds", DEFAULT_WHISTLE_COOLDOWN_SECONDS, 1, 3600);
        ALARM_ENERGY_PER_TICK = builder
                .comment("FE que le transmetteur d'alarme consomme à chaque tick pour rester en veille.")
                .defineInRange("alarmEnergyPerTick", DEFAULT_ALARM_ENERGY_PER_TICK, 1, 1000);
        ALARM_CAPACITY = builder
                .comment("Réserve du transmetteur, en FE : de quoi tenir quelques ticks après une coupure, pas plus.")
                .defineInRange("alarmCapacity", DEFAULT_ALARM_CAPACITY, 1, 100_000);
        ALARM_COOLDOWN_SECONDS = builder
                .comment("Secondes entre deux alertes d'un même transmetteur (un signal qui bat ne noie pas les policiers).")
                .defineInRange("alarmCooldownSeconds", DEFAULT_ALARM_COOLDOWN_SECONDS, 1, 3600);
        RECORDER_ENERGY_PER_TICK = builder
                .comment("FE que l'enregistreur de passage consomme à chaque tick.")
                .defineInRange("recorderEnergyPerTick", DEFAULT_RECORDER_ENERGY_PER_TICK, 1, 1000);
        RECORDER_CAPACITY = builder
                .comment("Réserve de l'enregistreur, en FE.")
                .defineInRange("recorderCapacity", DEFAULT_RECORDER_CAPACITY, 1, 100_000);
        RECORDER_MAX_X = builder
                .comment("Largeur maximale de la zone surveillée par un enregistreur, en blocs (est-ouest).")
                .defineInRange("recorderMaxX", DEFAULT_RECORDER_MAX_X, 1, 32);
        RECORDER_MAX_Y = builder
                .comment("Hauteur maximale de la zone surveillée par un enregistreur, en blocs.")
                .defineInRange("recorderMaxY", DEFAULT_RECORDER_MAX_Y, 1, 32);
        RECORDER_MAX_Z = builder
                .comment("Profondeur maximale de la zone surveillée par un enregistreur, en blocs (nord-sud).")
                .defineInRange("recorderMaxZ", DEFAULT_RECORDER_MAX_Z, 1, 32);
        RECORDER_MAX_LINES = builder
                .comment("Lignes gardées par un enregistreur (entrées et trous). Au-delà, la plus ancienne part.")
                .defineInRange("recorderMaxLines", DEFAULT_RECORDER_MAX_LINES, 10, 2000);
        RECORDER_GAP_SECONDS = builder
                .comment("Secondes sans relevé (coupure ou panne) au-delà desquelles l'enregistreur note un trou.")
                .defineInRange("recorderGapSeconds", DEFAULT_RECORDER_GAP_SECONDS, 1, 600);
        RECORDER_PULSE_TICKS = builder
                .comment("Durée, en ticks, du signal de redstone émis à chaque entrée dans la zone.")
                .defineInRange("recorderPulseTicks", DEFAULT_RECORDER_PULSE_TICKS, 2, 200);
        builder.pop();
        SPEC = builder.build();
    }

    private AlertConfig() {}

    public static int alertMinutes() {
        return read(ALERT_MINUTES, DEFAULT_ALERT_MINUTES);
    }

    public static int arrivalBlocks() {
        return read(ARRIVAL_BLOCKS, DEFAULT_ARRIVAL_BLOCKS);
    }

    public static int whistleCooldownSeconds() {
        return read(WHISTLE_COOLDOWN_SECONDS, DEFAULT_WHISTLE_COOLDOWN_SECONDS);
    }

    public static int alarmEnergyPerTick() {
        return read(ALARM_ENERGY_PER_TICK, DEFAULT_ALARM_ENERGY_PER_TICK);
    }

    public static int alarmCapacity() {
        return read(ALARM_CAPACITY, DEFAULT_ALARM_CAPACITY);
    }

    public static int alarmCooldownSeconds() {
        return read(ALARM_COOLDOWN_SECONDS, DEFAULT_ALARM_COOLDOWN_SECONDS);
    }

    public static int recorderEnergyPerTick() {
        return read(RECORDER_ENERGY_PER_TICK, DEFAULT_RECORDER_ENERGY_PER_TICK);
    }

    public static int recorderCapacity() {
        return read(RECORDER_CAPACITY, DEFAULT_RECORDER_CAPACITY);
    }

    public static int recorderMaxX() {
        return read(RECORDER_MAX_X, DEFAULT_RECORDER_MAX_X);
    }

    public static int recorderMaxY() {
        return read(RECORDER_MAX_Y, DEFAULT_RECORDER_MAX_Y);
    }

    public static int recorderMaxZ() {
        return read(RECORDER_MAX_Z, DEFAULT_RECORDER_MAX_Z);
    }

    public static int recorderMaxLines() {
        return read(RECORDER_MAX_LINES, DEFAULT_RECORDER_MAX_LINES);
    }

    public static int recorderGapSeconds() {
        return read(RECORDER_GAP_SECONDS, DEFAULT_RECORDER_GAP_SECONDS);
    }

    public static int recorderPulseTicks() {
        return read(RECORDER_PULSE_TICKS, DEFAULT_RECORDER_PULSE_TICKS);
    }

    private static int read(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }
}
