package dev.oneforallsurvival.police;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du policier. Fichier SERVER ({@code oneforallsurvival-police.toml}), section {@code police}. Les lecteurs
 * retombent sur les valeurs par défaut tant que le fichier n'est pas chargé (essais JUnit compris). Les valeurs de départ
 * sont à équilibrer en jeu.
 */
public final class PoliceConfig {

    static final int DEFAULT_JOURNAL_MAX_LINES = 5000;
    static final int DEFAULT_RECORD_MAX_LINES_PER_PLAYER = 200;
    static final int DEFAULT_HANDCUFF_TIMEOUT_MINUTES = 30;
    static final int DEFAULT_SURRENDER_SECONDS = 30;
    static final double DEFAULT_ACTION_REACH = 4.0;
    static final double DEFAULT_STRUGGLE_BASE_PERCENT = 0.5;
    static final double DEFAULT_STRUGGLE_PERCENT_PER_MINUTE = 0.5;
    static final double DEFAULT_STRUGGLE_MAX_PERCENT = 10.0;
    static final double DEFAULT_BATON_DAMAGE = 2.0;
    static final int DEFAULT_BATON_STUN_PERCENT = 25;
    static final int DEFAULT_BATON_STUN_STEP_PERCENT = 25;
    static final int DEFAULT_BATON_STUN_MAX_PERCENT = 90;
    static final int DEFAULT_BATON_COMBO_SECONDS = 10;
    static final int DEFAULT_STUN_SECONDS = 4;
    static final double DEFAULT_BATON_SAFE_HEALTH = 2.0;
    static final double DEFAULT_ESCORT_PULL_DISTANCE = 2.5;
    static final double DEFAULT_ESCORT_SNAP_DISTANCE = 10.0;
    static final int DEFAULT_CUSTODY_MAX_ENTRIES = 32;
    static final int DEFAULT_TASER_CAPACITY = 6000;
    static final int DEFAULT_TASER_SHOT_COST = 1000;
    static final int DEFAULT_TASER_RANGE = 8;
    static final int DEFAULT_TASER_COOLDOWN_SECONDS = 5;
    static final int DEFAULT_TASER_STUN_SECONDS = 5;
    static final double DEFAULT_TASER_DAMAGE = 1.0;
    static final int DEFAULT_FREE_FINE_MAX_AMOUNT = 1000;
    static final int DEFAULT_FINE_COOLDOWN_SECONDS = 10;
    static final int DEFAULT_CELL_MAX_VOLUME = 96;
    static final int DEFAULT_CELL_MAX_MINUTES = 30;
    static final int DEFAULT_CELL_ESCAPE_GRACE_SECONDS = 5;
    static final int DEFAULT_LOCKPICK_SECONDS = 6;
    static final int DEFAULT_LOCKPICK_STALL_SECONDS = 10;
    static final int DEFAULT_LOCKPICK_SAFE_SECONDS = 15;
    static final int DEFAULT_LOCKPICK_SUCCESS_PERCENT = 50;
    static final int DEFAULT_LOCKPICK_BREAK_PERCENT = 50;
    static final int DEFAULT_WARRANT_MINUTES = 60;
    static final int DEFAULT_BLOOD_STAIN_MINUTES = 120;
    static final int DEFAULT_BLOOD_STAIN_MAX = 2000;
    static final int DEFAULT_UV_CAPACITY = 3000;
    static final int DEFAULT_UV_DRAIN_PER_SECOND = 5;
    static final int DEFAULT_UV_RADIUS = 12;
    static final int DEFAULT_SAMPLE_ROUND_MINUTES = 5;
    static final int DEFAULT_SAMPLE_COOLDOWN_SECONDS = 2;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue JOURNAL_MAX_LINES;
    private static final ForgeConfigSpec.IntValue RECORD_MAX_LINES_PER_PLAYER;
    private static final ForgeConfigSpec.IntValue HANDCUFF_TIMEOUT_MINUTES;
    private static final ForgeConfigSpec.IntValue SURRENDER_SECONDS;
    private static final ForgeConfigSpec.DoubleValue ACTION_REACH;
    private static final ForgeConfigSpec.DoubleValue STRUGGLE_BASE_PERCENT;
    private static final ForgeConfigSpec.DoubleValue STRUGGLE_PERCENT_PER_MINUTE;
    private static final ForgeConfigSpec.DoubleValue STRUGGLE_MAX_PERCENT;
    private static final ForgeConfigSpec.DoubleValue BATON_DAMAGE;
    private static final ForgeConfigSpec.IntValue BATON_STUN_PERCENT;
    private static final ForgeConfigSpec.IntValue BATON_STUN_STEP_PERCENT;
    private static final ForgeConfigSpec.IntValue BATON_STUN_MAX_PERCENT;
    private static final ForgeConfigSpec.IntValue BATON_COMBO_SECONDS;
    private static final ForgeConfigSpec.IntValue STUN_SECONDS;
    private static final ForgeConfigSpec.DoubleValue BATON_SAFE_HEALTH;
    private static final ForgeConfigSpec.DoubleValue ESCORT_PULL_DISTANCE;
    private static final ForgeConfigSpec.DoubleValue ESCORT_SNAP_DISTANCE;
    private static final ForgeConfigSpec.IntValue CUSTODY_MAX_ENTRIES;
    private static final ForgeConfigSpec.IntValue TASER_CAPACITY;
    private static final ForgeConfigSpec.IntValue TASER_SHOT_COST;
    private static final ForgeConfigSpec.IntValue TASER_RANGE;
    private static final ForgeConfigSpec.IntValue TASER_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue TASER_STUN_SECONDS;
    private static final ForgeConfigSpec.DoubleValue TASER_DAMAGE;
    private static final ForgeConfigSpec.IntValue FREE_FINE_MAX_AMOUNT;
    private static final ForgeConfigSpec.IntValue FINE_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue CELL_MAX_VOLUME;
    private static final ForgeConfigSpec.IntValue CELL_MAX_MINUTES;
    private static final ForgeConfigSpec.IntValue CELL_ESCAPE_GRACE_SECONDS;
    private static final ForgeConfigSpec.IntValue LOCKPICK_SECONDS;
    private static final ForgeConfigSpec.IntValue LOCKPICK_STALL_SECONDS;
    private static final ForgeConfigSpec.IntValue LOCKPICK_SAFE_SECONDS;
    private static final ForgeConfigSpec.IntValue LOCKPICK_SUCCESS_PERCENT;
    private static final ForgeConfigSpec.IntValue LOCKPICK_BREAK_PERCENT;
    private static final ForgeConfigSpec.IntValue WARRANT_MINUTES;
    private static final ForgeConfigSpec.IntValue BLOOD_STAIN_MINUTES;
    private static final ForgeConfigSpec.IntValue BLOOD_STAIN_MAX;
    private static final ForgeConfigSpec.IntValue UV_CAPACITY;
    private static final ForgeConfigSpec.IntValue UV_DRAIN_PER_SECOND;
    private static final ForgeConfigSpec.IntValue UV_RADIUS;
    private static final ForgeConfigSpec.IntValue SAMPLE_ROUND_MINUTES;
    private static final ForgeConfigSpec.IntValue SAMPLE_COOLDOWN_SECONDS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Policier : interpellation, menottes, fouille, journal et casier.").push("police");
        JOURNAL_MAX_LINES = builder
                .comment("Lignes gardées par le journal de la police, lu par l'équipe (/police journal). Au-delà, la plus",
                        "ancienne part.")
                .defineInRange("journalMaxLines", DEFAULT_JOURNAL_MAX_LINES, 100, 100_000);
        RECORD_MAX_LINES_PER_PLAYER = builder
                .comment("Lignes gardées au casier de chaque joueur. Au-delà, la plus ancienne part.")
                .defineInRange("recordMaxLinesPerPlayer", DEFAULT_RECORD_MAX_LINES_PER_PLAYER, 10, 5000);
        HANDCUFF_TIMEOUT_MINUTES = builder
                .comment("Minutes de jeu CONNECTÉ au bout desquelles des menottes s'ouvrent seules (rien ne compte hors",
                        "ligne : une déconnexion fige le compte).")
                .defineInRange("handcuffTimeoutMinutes", DEFAULT_HANDCUFF_TIMEOUT_MINUTES, 1, 1440);
        SURRENDER_SECONDS = builder
                .comment("Délai pour accepter un dépistage, en secondes. Ne concerne pas les menottes.")
                .defineInRange("surrenderSeconds", DEFAULT_SURRENDER_SECONDS, 5, 600);
        ACTION_REACH = builder
                .comment("Distance maximale, en blocs, d'un geste du policier sur quelqu'un (menotter, fouiller).")
                .defineInRange("actionReach", DEFAULT_ACTION_REACH, 1.0, 10.0);
        STRUGGLE_BASE_PERCENT = builder
                .comment("Se débattre : chance, en %, à chaque seconde maintenue, dès la pose des menottes.")
                .defineInRange("struggleBasePercent", DEFAULT_STRUGGLE_BASE_PERCENT, 0.0, 100.0);
        STRUGGLE_PERCENT_PER_MINUTE = builder
                .comment("Se débattre : chance ajoutée, en %, par minute connectée sous menottes.")
                .defineInRange("strugglePercentPerMinute", DEFAULT_STRUGGLE_PERCENT_PER_MINUTE, 0.0, 100.0);
        STRUGGLE_MAX_PERCENT = builder
                .comment("Se débattre : chance maximale, en %, à chaque seconde maintenue.")
                .defineInRange("struggleMaxPercent", DEFAULT_STRUGGLE_MAX_PERCENT, 0.0, 100.0);
        BATON_DAMAGE = builder
                .comment("Dégâts d'un coup de matraque dans les mains d'un policier, en points (2 : un cœur).")
                .defineInRange("batonDamage", DEFAULT_BATON_DAMAGE, 0.0, 20.0);
        BATON_STUN_PERCENT = builder
                .comment("Chance, en %, qu'un premier coup de matraque étourdisse.")
                .defineInRange("batonStunPercent", DEFAULT_BATON_STUN_PERCENT, 0, 100);
        BATON_STUN_STEP_PERCENT = builder
                .comment("Chance ajoutée, en %, par coup reçu de la même matraque dans la fenêtre du combo.")
                .defineInRange("batonStunStepPercent", DEFAULT_BATON_STUN_STEP_PERCENT, 0, 100);
        BATON_STUN_MAX_PERCENT = builder
                .comment("Chance maximale, en %, d'étourdir à un coup de matraque.")
                .defineInRange("batonStunMaxPercent", DEFAULT_BATON_STUN_MAX_PERCENT, 0, 100);
        BATON_COMBO_SECONDS = builder
                .comment("Secondes pendant lesquelles les coups d'une même matraque s'additionnent.")
                .defineInRange("batonComboSeconds", DEFAULT_BATON_COMBO_SECONDS, 1, 120);
        STUN_SECONDS = builder
                .comment("Durée d'un étourdissement, en secondes.")
                .defineInRange("stunSeconds", DEFAULT_STUN_SECONDS, 1, 60);
        BATON_SAFE_HEALTH = builder
                .comment("Vie sous laquelle un coup de matraque ne descend jamais (la matraque ne tue pas), en points.")
                .defineInRange("batonSafeHealth", DEFAULT_BATON_SAFE_HEALTH, 0.5, 10.0);
        ESCORT_PULL_DISTANCE = builder
                .comment("Distance, en blocs, au-delà de laquelle l'escorté est tiré vers le policier. En marche il reste",
                        "environ 0,3 bloc plus loin.")
                .defineInRange("escortPullDistance", DEFAULT_ESCORT_PULL_DISTANCE, 1.0, 10.0);
        ESCORT_SNAP_DISTANCE = builder
                .comment("Distance, en blocs, au-delà de laquelle (2 s de suite) l'escorté est replacé près du policier.")
                .defineInRange("escortSnapDistance", DEFAULT_ESCORT_SNAP_DISTANCE, 3.0, 64.0);
        CUSTODY_MAX_ENTRIES = builder
                .comment("Entrées de la chaîne de garde d'un sac de preuves (le scelleur est toujours gardé).")
                .defineInRange("custodyMaxEntries", DEFAULT_CUSTODY_MAX_ENTRIES, 2, 256);
        TASER_CAPACITY = builder
                .comment("Batterie du taser, en FE.")
                .defineInRange("taserCapacity", DEFAULT_TASER_CAPACITY, 100, 1_000_000);
        TASER_SHOT_COST = builder
                .comment("Courant d'un tir de taser, en FE (6000 et 1000 : six tirs par charge).")
                .defineInRange("taserShotCost", DEFAULT_TASER_SHOT_COST, 1, 1_000_000);
        TASER_RANGE = builder
                .comment("Portée du taser, en blocs.")
                .defineInRange("taserRange", DEFAULT_TASER_RANGE, 1, 32);
        TASER_COOLDOWN_SECONDS = builder
                .comment("Secondes entre deux tirs d'un même policier.")
                .defineInRange("taserCooldownSeconds", DEFAULT_TASER_COOLDOWN_SECONDS, 0, 120);
        TASER_STUN_SECONDS = builder
                .comment("Durée de l'étourdissement d'un tir de taser, en secondes.")
                .defineInRange("taserStunSeconds", DEFAULT_TASER_STUN_SECONDS, 1, 60);
        TASER_DAMAGE = builder
                .comment("Dégât d'un tir de taser au torse, en points (jamais sous le plancher de la matraque).")
                .defineInRange("taserDamage", DEFAULT_TASER_DAMAGE, 0.0, 20.0);
        FREE_FINE_MAX_AMOUNT = builder
                .comment("Montant maximal d'une contravention à motif libre, en cuivres (les motifs du barème ont leur",
                        "propre montant, réglé par le maire).")
                .defineInRange("freeFineMaxAmount", DEFAULT_FREE_FINE_MAX_AMOUNT, 1, 1_000_000_000);
        FINE_COOLDOWN_SECONDS = builder
                .comment("Secondes entre deux contraventions d'un même policier.")
                .defineInRange("fineCooldownSeconds", DEFAULT_FINE_COOLDOWN_SECONDS, 0, 3600);
        CELL_MAX_VOLUME = builder
                .comment("Nombre de cases au plus à l'intérieur d'une cellule (une salle de 4 x 4 x 6).")
                .defineInRange("cellMaxVolume", DEFAULT_CELL_MAX_VOLUME, 2, 4096);
        CELL_MAX_MINUTES = builder
                .comment("Peine de cellule au plus, en minutes de temps connecté.")
                .defineInRange("cellMaxMinutes", DEFAULT_CELL_MAX_MINUTES, 1, 240);
        CELL_ESCAPE_GRACE_SECONDS = builder
                .comment("Secondes passées hors de la cellule avant que la peine s'arrête (évasion).")
                .defineInRange("cellEscapeGraceSeconds", DEFAULT_CELL_ESCAPE_GRACE_SECONDS, 0, 60);
        LOCKPICK_SECONDS = builder
                .comment("Secondes pour crocheter une serrure (porte, trappe, portillon, coffre, tonneau) ou le trésor.")
                .defineInRange("lockpickSeconds", DEFAULT_LOCKPICK_SECONDS, 1, 120);
        LOCKPICK_STALL_SECONDS = builder
                .comment("Secondes pour forcer un étal.")
                .defineInRange("lockpickStallSeconds", DEFAULT_LOCKPICK_STALL_SECONDS, 1, 120);
        LOCKPICK_SAFE_SECONDS = builder
                .comment("Secondes pour forcer un coffre-fort.")
                .defineInRange("lockpickSafeSeconds", DEFAULT_LOCKPICK_SAFE_SECONDS, 1, 300);
        LOCKPICK_SUCCESS_PERCENT = builder
                .comment("Chance, en %, qu'un crochetage mené au bout réussisse.")
                .defineInRange("lockpickSuccessPercent", DEFAULT_LOCKPICK_SUCCESS_PERCENT, 0, 100);
        LOCKPICK_BREAK_PERCENT = builder
                .comment("Chance, en %, que le crochet casse après un échec.")
                .defineInRange("lockpickBreakPercent", DEFAULT_LOCKPICK_BREAK_PERCENT, 0, 100);
        WARRANT_MINUTES = builder
                .comment("Durée d'un mandat de perquisition, en minutes du temps du monde (une session).")
                .defineInRange("warrantMinutes", DEFAULT_WARRANT_MINUTES, 1, 1440);
        BLOOD_STAIN_MINUTES = builder
                .comment("Durée d'une tache de sang laissée par un blessé qui saigne, en minutes du temps du monde (deux",
                        "sessions au départ). Passé ce délai, la tache s'efface.")
                .defineInRange("bloodStainMinutes", DEFAULT_BLOOD_STAIN_MINUTES, 1, 10080);
        BLOOD_STAIN_MAX = builder
                .comment("Taches de sang que garde le serveur ; les plus anciennes partent au-delà.")
                .defineInRange("bloodStainMax", DEFAULT_BLOOD_STAIN_MAX, 10, 100000);
        UV_CAPACITY = builder
                .comment("Capacité de la batterie de la lampe UV, en FE.")
                .defineInRange("uvLampCapacity", DEFAULT_UV_CAPACITY, 1, 1000000);
        UV_DRAIN_PER_SECOND = builder
                .comment("FE que la lampe UV consomme par seconde tant qu'elle est tenue en main.")
                .defineInRange("uvLampDrainPerSecond", DEFAULT_UV_DRAIN_PER_SECOND, 0, 10000);
        UV_RADIUS = builder
                .comment("Rayon, en blocs, dans lequel la lampe UV révèle les taches de sang.")
                .defineInRange("uvLampRadius", DEFAULT_UV_RADIUS, 1, 32);
        SAMPLE_ROUND_MINUTES = builder
                .comment("Un échantillon de sang donne l'heure des faits arrondie à ce nombre de minutes : approximative.")
                .defineInRange("bloodSampleRoundMinutes", DEFAULT_SAMPLE_ROUND_MINUTES, 1, 120);
        SAMPLE_COOLDOWN_SECONDS = builder
                .comment("Délai entre deux prélèvements d'un même policier, en secondes.")
                .defineInRange("bloodSampleCooldownSeconds", DEFAULT_SAMPLE_COOLDOWN_SECONDS, 0, 600);
        builder.pop();
        SPEC = builder.build();
    }

    private PoliceConfig() {}

    public static int journalMaxLines() {
        return readInt(JOURNAL_MAX_LINES, DEFAULT_JOURNAL_MAX_LINES);
    }

    public static int recordMaxLinesPerPlayer() {
        return readInt(RECORD_MAX_LINES_PER_PLAYER, DEFAULT_RECORD_MAX_LINES_PER_PLAYER);
    }

    public static int handcuffTimeoutMinutes() {
        return readInt(HANDCUFF_TIMEOUT_MINUTES, DEFAULT_HANDCUFF_TIMEOUT_MINUTES);
    }

    public static int surrenderSeconds() {
        return readInt(SURRENDER_SECONDS, DEFAULT_SURRENDER_SECONDS);
    }

    public static double actionReach() {
        return readDouble(ACTION_REACH, DEFAULT_ACTION_REACH);
    }

    public static double struggleBasePercent() {
        return readDouble(STRUGGLE_BASE_PERCENT, DEFAULT_STRUGGLE_BASE_PERCENT);
    }

    public static double strugglePercentPerMinute() {
        return readDouble(STRUGGLE_PERCENT_PER_MINUTE, DEFAULT_STRUGGLE_PERCENT_PER_MINUTE);
    }

    public static double struggleMaxPercent() {
        return readDouble(STRUGGLE_MAX_PERCENT, DEFAULT_STRUGGLE_MAX_PERCENT);
    }

    public static float batonDamage() {
        return (float) readDouble(BATON_DAMAGE, DEFAULT_BATON_DAMAGE);
    }

    public static int batonStunPercent() {
        return readInt(BATON_STUN_PERCENT, DEFAULT_BATON_STUN_PERCENT);
    }

    public static int batonStunStepPercent() {
        return readInt(BATON_STUN_STEP_PERCENT, DEFAULT_BATON_STUN_STEP_PERCENT);
    }

    public static int batonStunMaxPercent() {
        return readInt(BATON_STUN_MAX_PERCENT, DEFAULT_BATON_STUN_MAX_PERCENT);
    }

    public static int batonComboSeconds() {
        return readInt(BATON_COMBO_SECONDS, DEFAULT_BATON_COMBO_SECONDS);
    }

    public static int stunSeconds() {
        return readInt(STUN_SECONDS, DEFAULT_STUN_SECONDS);
    }

    public static float batonSafeHealth() {
        return (float) readDouble(BATON_SAFE_HEALTH, DEFAULT_BATON_SAFE_HEALTH);
    }

    public static double escortPullDistance() {
        return readDouble(ESCORT_PULL_DISTANCE, DEFAULT_ESCORT_PULL_DISTANCE);
    }

    public static double escortSnapDistance() {
        return readDouble(ESCORT_SNAP_DISTANCE, DEFAULT_ESCORT_SNAP_DISTANCE);
    }

    public static int custodyMaxEntries() {
        return readInt(CUSTODY_MAX_ENTRIES, DEFAULT_CUSTODY_MAX_ENTRIES);
    }

    public static int taserCapacity() {
        return readInt(TASER_CAPACITY, DEFAULT_TASER_CAPACITY);
    }

    public static int taserShotCost() {
        return readInt(TASER_SHOT_COST, DEFAULT_TASER_SHOT_COST);
    }

    public static int taserRange() {
        return readInt(TASER_RANGE, DEFAULT_TASER_RANGE);
    }

    public static int taserCooldownSeconds() {
        return readInt(TASER_COOLDOWN_SECONDS, DEFAULT_TASER_COOLDOWN_SECONDS);
    }

    public static int taserStunSeconds() {
        return readInt(TASER_STUN_SECONDS, DEFAULT_TASER_STUN_SECONDS);
    }

    public static float taserDamage() {
        return (float) readDouble(TASER_DAMAGE, DEFAULT_TASER_DAMAGE);
    }

    public static int freeFineMaxAmount() {
        return readInt(FREE_FINE_MAX_AMOUNT, DEFAULT_FREE_FINE_MAX_AMOUNT);
    }

    public static int fineCooldownSeconds() {
        return readInt(FINE_COOLDOWN_SECONDS, DEFAULT_FINE_COOLDOWN_SECONDS);
    }

    public static int cellMaxVolume() {
        return readInt(CELL_MAX_VOLUME, DEFAULT_CELL_MAX_VOLUME);
    }

    public static int cellMaxMinutes() {
        return readInt(CELL_MAX_MINUTES, DEFAULT_CELL_MAX_MINUTES);
    }

    public static int cellEscapeGraceSeconds() {
        return readInt(CELL_ESCAPE_GRACE_SECONDS, DEFAULT_CELL_ESCAPE_GRACE_SECONDS);
    }

    public static int lockpickSeconds() {
        return readInt(LOCKPICK_SECONDS, DEFAULT_LOCKPICK_SECONDS);
    }

    public static int lockpickStallSeconds() {
        return readInt(LOCKPICK_STALL_SECONDS, DEFAULT_LOCKPICK_STALL_SECONDS);
    }

    public static int lockpickSafeSeconds() {
        return readInt(LOCKPICK_SAFE_SECONDS, DEFAULT_LOCKPICK_SAFE_SECONDS);
    }

    public static int lockpickSuccessPercent() {
        return readInt(LOCKPICK_SUCCESS_PERCENT, DEFAULT_LOCKPICK_SUCCESS_PERCENT);
    }

    public static int lockpickBreakPercent() {
        return readInt(LOCKPICK_BREAK_PERCENT, DEFAULT_LOCKPICK_BREAK_PERCENT);
    }

    public static int warrantMinutes() {
        return readInt(WARRANT_MINUTES, DEFAULT_WARRANT_MINUTES);
    }

    public static int bloodStainMinutes() {
        return readInt(BLOOD_STAIN_MINUTES, DEFAULT_BLOOD_STAIN_MINUTES);
    }

    public static int bloodStainMax() {
        return readInt(BLOOD_STAIN_MAX, DEFAULT_BLOOD_STAIN_MAX);
    }

    public static int uvLampCapacity() {
        return readInt(UV_CAPACITY, DEFAULT_UV_CAPACITY);
    }

    public static int uvLampDrainPerSecond() {
        return readInt(UV_DRAIN_PER_SECOND, DEFAULT_UV_DRAIN_PER_SECOND);
    }

    public static int uvLampRadius() {
        return readInt(UV_RADIUS, DEFAULT_UV_RADIUS);
    }

    public static int bloodSampleRoundMinutes() {
        return readInt(SAMPLE_ROUND_MINUTES, DEFAULT_SAMPLE_ROUND_MINUTES);
    }

    public static int bloodSampleCooldownSeconds() {
        return readInt(SAMPLE_COOLDOWN_SECONDS, DEFAULT_SAMPLE_COOLDOWN_SECONDS);
    }

    private static int readInt(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    private static double readDouble(ForgeConfigSpec.DoubleValue value, double fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }
}
