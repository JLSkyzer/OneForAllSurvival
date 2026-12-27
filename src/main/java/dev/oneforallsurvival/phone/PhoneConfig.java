package dev.oneforallsurvival.phone;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du téléphone. Fichier SERVER ({@code oneforallsurvival-phone.toml}) : le serveur en décide et Forge le
 * synchronise. Les lecteurs retombent sur les valeurs par défaut tant que le fichier n'est pas chargé.
 */
public final class PhoneConfig {

    private static final int DEFAULT_CAPACITY = 72_000;
    private static final int DEFAULT_DRAIN_PER_TICK = 2;
    private static final int DEFAULT_SOCKET_CHARGE_PER_TICK = 40;
    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final int DEFAULT_LOCKOUT_SECONDS = 60;
    private static final int DEFAULT_LOCKOUT_MAX_SECONDS = 3_600;
    /** La plus haute valeur de {@code lockoutMaxSeconds} (sept jours), donc le plus long blocage qu'un écran reçoive. */
    public static final int LOCKOUT_MAX_LIMIT = 604_800;
    private static final int DEFAULT_ANTENNA_RANGE = 270;
    private static final int DEFAULT_ANTENNA_STANDBY_FE = 40;
    private static final int DEFAULT_ANTENNA_PER_SIM_FE = 6;
    private static final int DEFAULT_ANTENNA_CALL_FE = 9;
    private static final int DEFAULT_ANTENNA_FACETIME_FE = 24;
    /** Le double de l'écran allumé : la caméra d'un appel (lot T4, tâche 8). */
    private static final int DEFAULT_FACETIME_DRAIN_PER_TICK = 4;
    /** Tics entre deux relevés de pose envoyés à l'autre bout d'un appel en FaceTime (lot T4, tâche 8). */
    private static final int DEFAULT_FACETIME_POSE_PERIOD = 2;
    private static final int DEFAULT_ANTENNA_MESSAGE_FE = 100;
    /** Quatre fois un message : une photo pèse jusqu'à 64 Kio (lot T4, tâche 7). */
    private static final int DEFAULT_ANTENNA_PHOTO_MESSAGE_FE = 400;
    private static final int DEFAULT_ANTENNA_CAPACITY = 40_000;
    private static final int DEFAULT_ANTENNA_MAX_RECEIVE = 4_000;
    private static final boolean DEFAULT_ANTENNA_KEEPS_CHUNK_LOADED = true;
    private static final int DEFAULT_ANTENNA_STALE_TICKS = 40;
    private static final int DEFAULT_SIM_REQUESTS_MAX = 32;
    private static final int DEFAULT_SIM_CARDS_MAX = 256;
    private static final int DEFAULT_TARIFF_MAX = 1_000;
    private static final int DEFAULT_TARIFF_CAP = 20;
    private static final int DEFAULT_TAX_MAX_PERCENT = 20;
    private static final int DEFAULT_SIGNAL_REFRESH_TICKS = 20;
    private static final int DEFAULT_CALL_RING_SECONDS = 30;
    private static final int DEFAULT_CALL_DIALS_PER_MINUTE = 10;
    private static final int DEFAULT_MESSAGES_PER_MINUTE = 20;
    private static final int DEFAULT_EMERGENCY_COOLDOWN_SECONDS = 60;
    private static final int DEFAULT_SPEAKER_HEAR_BLOCKS = 8;
    private static final int DEFAULT_SPEAKER_CAPTURE_BLOCKS = 16;
    private static final int DEFAULT_PHOTO_MAX_BYTES = 1_048_576;
    private static final int DEFAULT_PHOTO_MAX_WIDTH = 3_840;
    private static final int DEFAULT_PHOTO_MAX_HEIGHT = 2_160;
    private static final int DEFAULT_PHOTOS_PER_PLAYER = 60;
    private static final int DEFAULT_PHOTOS_SERVER_MAX = 3_000;
    private static final int DEFAULT_PHOTOS_PER_MINUTE = 6;
    private static final int DEFAULT_CAMERA_MAX_SECONDS = 300;
    private static final int DEFAULT_GALLERY_MAX = 200;
    private static final int DEFAULT_VOICE_NOTE_MAX_SECONDS = 60;
    private static final int DEFAULT_VOICE_NOTE_MAX_BYTES = 400_000;
    private static final int DEFAULT_VOICE_NOTE_STORE_MAX_MB = 512;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue CAPACITY;
    private static final ForgeConfigSpec.IntValue DRAIN_PER_TICK;
    private static final ForgeConfigSpec.IntValue FACETIME_DRAIN_PER_TICK;
    private static final ForgeConfigSpec.IntValue FACETIME_POSE_PERIOD;
    private static final ForgeConfigSpec.IntValue SOCKET_CHARGE_PER_TICK;
    private static final ForgeConfigSpec.IntValue MAX_ATTEMPTS;
    private static final ForgeConfigSpec.IntValue LOCKOUT_SECONDS;
    private static final ForgeConfigSpec.IntValue LOCKOUT_MAX_SECONDS;
    private static final ForgeConfigSpec.IntValue ANTENNA_RANGE;
    private static final ForgeConfigSpec.IntValue ANTENNA_STANDBY_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_PER_SIM_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_CALL_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_FACETIME_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_MESSAGE_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_PHOTO_MESSAGE_FE;
    private static final ForgeConfigSpec.IntValue ANTENNA_CAPACITY;
    private static final ForgeConfigSpec.IntValue ANTENNA_MAX_RECEIVE;
    private static final ForgeConfigSpec.BooleanValue ANTENNA_KEEPS_CHUNK_LOADED;
    private static final ForgeConfigSpec.IntValue ANTENNA_STALE_TICKS;
    private static final ForgeConfigSpec.BooleanValue FREE_LINE;
    private static final ForgeConfigSpec.IntValue SIM_REQUESTS_MAX;
    private static final ForgeConfigSpec.IntValue SIM_CARDS_MAX;
    private static final ForgeConfigSpec.IntValue TARIFF_MAX;
    private static final ForgeConfigSpec.IntValue TARIFF_CAP;
    private static final ForgeConfigSpec.IntValue TAX_MAX_PERCENT;
    private static final ForgeConfigSpec.IntValue SIGNAL_REFRESH_TICKS;
    private static final ForgeConfigSpec.IntValue CALL_RING_SECONDS;
    private static final ForgeConfigSpec.IntValue CALL_DIALS_PER_MINUTE;
    private static final ForgeConfigSpec.IntValue MESSAGES_PER_MINUTE;
    private static final ForgeConfigSpec.IntValue EMERGENCY_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue SPEAKER_HEAR_BLOCKS;
    private static final ForgeConfigSpec.IntValue SPEAKER_CAPTURE_BLOCKS;
    private static final ForgeConfigSpec.IntValue PHOTO_MAX_BYTES;
    private static final ForgeConfigSpec.IntValue PHOTO_MAX_WIDTH;
    private static final ForgeConfigSpec.IntValue PHOTO_MAX_HEIGHT;
    private static final ForgeConfigSpec.IntValue PHOTOS_PER_PLAYER;
    private static final ForgeConfigSpec.IntValue PHOTOS_SERVER_MAX;
    private static final ForgeConfigSpec.IntValue PHOTOS_PER_MINUTE;
    private static final ForgeConfigSpec.IntValue GALLERY_MAX;
    private static final ForgeConfigSpec.IntValue CAMERA_MAX_SECONDS;
    private static final ForgeConfigSpec.IntValue VOICE_NOTE_MAX_SECONDS;
    private static final ForgeConfigSpec.IntValue VOICE_NOTE_MAX_BYTES;
    private static final ForgeConfigSpec.IntValue VOICE_NOTE_STORE_MAX_MB;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        CAPACITY = builder
                .comment("Capacité de la batterie du téléphone (FE).")
                .defineInRange("capacity", DEFAULT_CAPACITY, 1, 10_000_000);
        DRAIN_PER_TICK = builder
                .comment("FE dépensés à chaque tick d'écran allumé (2 FE/t = 30 minutes d'écran sur 72 000 FE).")
                .defineInRange("drainPerTick", DEFAULT_DRAIN_PER_TICK, 0, 1_000);
        FACETIME_DRAIN_PER_TICK = builder
                .comment("FE dépensés à chaque tick, par chaque bout, tant que l'appel est en FaceTime (une caméra allumée).")
                .defineInRange("facetimeDrainPerTick", DEFAULT_FACETIME_DRAIN_PER_TICK, 0, 1_000);
        FACETIME_POSE_PERIOD = builder
                .comment("Tics entre deux envois de la pose de tête à l'autre bout d'un appel en FaceTime (2 = 10 par seconde).")
                .defineInRange("facetimePosePeriod", DEFAULT_FACETIME_POSE_PERIOD, 1, 200);
        SOCKET_CHARGE_PER_TICK = builder
                .comment("FE reçus à chaque tick sur une prise (40 FE/t = charge complète en 90 secondes).")
                .defineInRange("socketChargePerTick", DEFAULT_SOCKET_CHARGE_PER_TICK, 1, 200);
        MAX_ATTEMPTS = builder
                .comment("Essais de code ratés avant le blocage.")
                .defineInRange("maxAttempts", DEFAULT_MAX_ATTEMPTS, 1, 100);
        LOCKOUT_SECONDS = builder
                .comment("Durée du premier blocage après les essais ratés (secondes) ; elle double à chaque nouvelle"
                        + " série ratée, jusqu'à lockoutMaxSeconds. 0 : aucun blocage.")
                .defineInRange("lockoutSeconds", DEFAULT_LOCKOUT_SECONDS, 0, 86_400);
        LOCKOUT_MAX_SECONDS = builder
                .comment("Plafond de la durée du blocage (secondes) ; sous lockoutSeconds, il vaut lockoutSeconds. Un bon"
                        + " code ramène la durée à lockoutSeconds.")
                .defineInRange("lockoutMaxSeconds", DEFAULT_LOCKOUT_MAX_SECONDS, 0, LOCKOUT_MAX_LIMIT);
        ANTENNA_RANGE = builder
                .comment("Portée d'une antenne (blocs, en ligne droite dans une même dimension).")
                .defineInRange("antennaRange", DEFAULT_ANTENNA_RANGE, 16, 2_048);
        ANTENNA_STANDBY_FE = builder
                .comment("FE par tick qu'une antenne consomme rien que pour rester allumée.")
                .defineInRange("antennaStandbyFe", DEFAULT_ANTENNA_STANDBY_FE, 0, 100_000);
        ANTENNA_PER_SIM_FE = builder
                .comment("FE par tick en plus, pour chaque carte SIM active de l'opérateur.")
                .defineInRange("antennaPerSimFe", DEFAULT_ANTENNA_PER_SIM_FE, 0, 100_000);
        ANTENNA_CALL_FE = builder
                .comment("FE par tick en plus, pour chaque appel ouvert par l'antenne.")
                .defineInRange("antennaCallFe", DEFAULT_ANTENNA_CALL_FE, 0, 100_000);
        ANTENNA_FACETIME_FE = builder
                .comment("FE par tick en plus, pour chaque visio ouverte par l'antenne.")
                .defineInRange("antennaFacetimeFe", DEFAULT_ANTENNA_FACETIME_FE, 0, 100_000);
        ANTENNA_MESSAGE_FE = builder
                .comment("FE d'un coup pour chaque message relayé par l'antenne.")
                .defineInRange("antennaMessageFe", DEFAULT_ANTENNA_MESSAGE_FE, 0, 100_000);
        ANTENNA_PHOTO_MESSAGE_FE = builder
                .comment("FE d'un coup pour chaque message avec une photo relayé par l'antenne.")
                .defineInRange("antennaPhotoMessageFe", DEFAULT_ANTENNA_PHOTO_MESSAGE_FE, 0, 100_000);
        ANTENNA_CAPACITY = builder
                .comment("Capacité de la réserve d'énergie d'une antenne (FE).")
                .defineInRange("antennaCapacity", DEFAULT_ANTENNA_CAPACITY, 1, 100_000_000);
        ANTENNA_MAX_RECEIVE = builder
                .comment("FE par tick qu'une antenne accepte de recevoir.")
                .defineInRange("antennaMaxReceive", DEFAULT_ANTENNA_MAX_RECEIVE, 1, 10_000_000);
        ANTENNA_KEEPS_CHUNK_LOADED = builder
                .comment("Une antenne en service garde son chunk chargé.")
                .define("antennaKeepsChunkLoaded", DEFAULT_ANTENNA_KEEPS_CHUNK_LOADED);
        ANTENNA_STALE_TICKS = builder
                .comment("Ticks sans nouvelle d'une antenne avant qu'elle ne soit tenue pour éteinte.")
                .defineInRange("antennaStaleTicks", DEFAULT_ANTENNA_STALE_TICKS, 2, 1_200);
        FREE_LINE = builder
                .comment("Vrai (défaut) : chaque téléphone a sa ligne d'office (numéro 555-xxxx), sans carte SIM ni antenne ;"
                        + " cartes, antennes et opérateurs restent dans le jeu mais ne servent plus à rien. Faux : le"
                        + " fonctionnement d'avant (carte SIM d'un opérateur et antenne à portée).")
                .define("freeLine", true);
        SIM_REQUESTS_MAX = builder
                .comment("Demandes de carte SIM en attente, au plus, chez un même opérateur.")
                .defineInRange("simRequestsMax", DEFAULT_SIM_REQUESTS_MAX, 1, 10_000);
        SIM_CARDS_MAX = builder
                .comment("Cartes SIM non désactivées (actives ou suspendues), au plus, chez un même opérateur ; au-delà,"
                        + " le fondateur n'en émet plus (remplacer une carte reste possible).")
                .defineInRange("simCardsMax", DEFAULT_SIM_CARDS_MAX, 1, 2_048);
        TARIFF_MAX = builder
                .comment("Tarif le plus haut qu'un opérateur puisse demander (cuivres).")
                .defineInRange("phoneTariffMax", DEFAULT_TARIFF_MAX, 0, 1_000_000);
        TARIFF_CAP = builder
                .comment("Plafond des tarifs tant que le maire n'en a pas fixé un (cuivres).")
                .defineInRange("phoneDefaultTariffCap", DEFAULT_TARIFF_CAP, 0, 1_000_000);
        TAX_MAX_PERCENT = builder
                .comment("Taxe sur le téléphone la plus haute que le maire puisse fixer (pour cent des abonnements).")
                .defineInRange("phoneTaxMaxPercent", DEFAULT_TAX_MAX_PERCENT, 0, 100);
        SIGNAL_REFRESH_TICKS = builder
                .comment("Ticks entre deux relevés du signal d'un téléphone.")
                .defineInRange("signalRefreshTicks", DEFAULT_SIGNAL_REFRESH_TICKS, 1, 1_200);
        CALL_RING_SECONDS = builder
                .comment("Durée de la sonnerie d'un appel avant qu'il ne soit manqué (secondes).")
                .defineInRange("callRingSeconds", DEFAULT_CALL_RING_SECONDS, 5, 300);
        CALL_DIALS_PER_MINUTE = builder
                .comment("Appels qu'un joueur peut composer par minute, réussis ou non ; au-delà, il doit attendre.")
                .defineInRange("callDialsPerMinute", DEFAULT_CALL_DIALS_PER_MINUTE, 1, 1_000);
        MESSAGES_PER_MINUTE = builder
                .comment("Messages qu'un joueur peut envoyer par minute, distribués ou non ; au-delà, il doit attendre.")
                .defineInRange("messagesPerMinute", DEFAULT_MESSAGES_PER_MINUTE, 1, 1_000);
        EMERGENCY_COOLDOWN_SECONDS = builder
                .comment("Délai entre deux appels d'urgence (17, 15) d'un même joueur (secondes).")
                .defineInRange("emergencyCooldownSeconds", DEFAULT_EMERGENCY_COOLDOWN_SECONDS, 1, 3_600);
        SPEAKER_HEAR_BLOCKS = builder
                .comment("Haut-parleur : distance (blocs) à laquelle on entend la voix qui sort du téléphone.")
                .defineInRange("speakerHearBlocks", DEFAULT_SPEAKER_HEAR_BLOCKS, 1, 64);
        SPEAKER_CAPTURE_BLOCKS = builder
                .comment("Haut-parleur : distance (blocs) jusqu'à laquelle le téléphone capte les voix autour de lui.")
                .defineInRange("speakerCaptureBlocks", DEFAULT_SPEAKER_CAPTURE_BLOCKS, 1, 64);
        PHOTO_MAX_BYTES = builder
                .comment("Taille maximale d'une photo du téléphone (octets de JPEG) ; au-delà, le serveur la refuse. Le"
                        + " client baisse la qualité du JPEG jusqu'à tenir dessous. Pire cas sur le disque :"
                        + " photosServerMax x photoMaxBytes.")
                .defineInRange("photoMaxBytes", DEFAULT_PHOTO_MAX_BYTES, 4_096, 8_388_608);
        PHOTO_MAX_WIDTH = builder
                .comment("Largeur maximale d'une photo (pixels). Une photo prend la résolution de l'écran du joueur ; un"
                        + " écran plus large est réduit proportionnellement avant l'encodage, et le serveur refuse"
                        + " toute photo dont l'en-tête dépasse.")
                .defineInRange("photoMaxWidth", DEFAULT_PHOTO_MAX_WIDTH, 64, 8_192);
        PHOTO_MAX_HEIGHT = builder
                .comment("Hauteur maximale d'une photo (pixels), mêmes règles que photoMaxWidth.")
                .defineInRange("photoMaxHeight", DEFAULT_PHOTO_MAX_HEIGHT, 64, 8_192);
        PHOTOS_PER_PLAYER = builder
                .comment("Photos qu'un joueur peut garder sur le serveur ; au-delà, « Mémoire pleine ».")
                .defineInRange("photosPerPlayer", DEFAULT_PHOTOS_PER_PLAYER, 1, 10_000);
        PHOTOS_SERVER_MAX = builder
                .comment("Photos que le serveur garde en tout ; au-delà, « Mémoire pleine » pour tous.")
                .defineInRange("photosServerMax", DEFAULT_PHOTOS_SERVER_MAX, 1, 100_000);
        PHOTOS_PER_MINUTE = builder
                .comment("Photos qu'un joueur peut envoyer par minute ; au-delà, il doit attendre.")
                .defineInRange("photosPerMinute", DEFAULT_PHOTOS_PER_MINUTE, 1, 600);
        GALLERY_MAX = builder
                .comment("Photos au plus dans la galerie d'un téléphone.")
                .defineInRange("galleryMax", DEFAULT_GALLERY_MAX, 1, 2_000);
        CAMERA_MAX_SECONDS = builder
                .comment("Durée au plus du viseur de l'appareil photo (secondes) : au-delà, le serveur ferme la session"
                        + " du téléphone. L'écran est fermé pendant le viseur, la batterie se dépense comme écran allumé.")
                .defineInRange("cameraMaxSeconds", DEFAULT_CAMERA_MAX_SECONDS, 10, 3_600);
        builder.push("camera");
        for (Camera setting : Camera.values()) {
            setting.define(builder);
        }
        builder.pop();
        VOICE_NOTE_MAX_SECONDS = builder
                .comment("Durée au plus d'un message vocal de Messages (secondes) ; le client s'arrête là, le serveur refuse"
                        + " plus long.")
                .defineInRange("voiceNoteMaxSeconds", DEFAULT_VOICE_NOTE_MAX_SECONDS, 5, 180);
        VOICE_NOTE_MAX_BYTES = builder
                .comment("Taille maximale d'un message vocal (octets, ADPCM 4 bits à 11 025 Hz : environ 5,5 Ko par seconde"
                        + ", soit 330 Ko pour 60 s) ; au-delà, le serveur le refuse.")
                .defineInRange("voiceNoteMaxBytes", DEFAULT_VOICE_NOTE_MAX_BYTES, 20_000, 2_000_000);
        VOICE_NOTE_STORE_MAX_MB = builder
                .comment("Place totale (Mo) que les messages vocaux gardés peuvent prendre sur le disque du serveur ; au-delà,"
                        + " « Mémoire pleine » pour les nouveaux vocaux.")
                .defineInRange("voiceNoteStoreMaxMb", DEFAULT_VOICE_NOTE_STORE_MAX_MB, 1, 100_000);
        builder.push("social");
        for (Social setting : Social.values()) {
            setting.define(builder);
        }
        builder.pop();
        SPEC = builder.build();
    }

    private PhoneConfig() {}

    public static int capacity() {
        try {
            return CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CAPACITY;
        }
    }

    public static int drainPerTick() {
        try {
            return DRAIN_PER_TICK.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DRAIN_PER_TICK;
        }
    }

    public static int facetimeDrainPerTick() {
        try {
            return FACETIME_DRAIN_PER_TICK.get();
        } catch (IllegalStateException e) {
            return DEFAULT_FACETIME_DRAIN_PER_TICK;
        }
    }

    public static int facetimePosePeriod() {
        try {
            return FACETIME_POSE_PERIOD.get();
        } catch (IllegalStateException e) {
            return DEFAULT_FACETIME_POSE_PERIOD;
        }
    }

    public static int socketChargePerTick() {
        try {
            return SOCKET_CHARGE_PER_TICK.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SOCKET_CHARGE_PER_TICK;
        }
    }

    public static int maxAttempts() {
        try {
            return MAX_ATTEMPTS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_MAX_ATTEMPTS;
        }
    }

    public static int lockoutSeconds() {
        try {
            return LOCKOUT_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_LOCKOUT_SECONDS;
        }
    }

    public static int lockoutMaxSeconds() {
        try {
            return LOCKOUT_MAX_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_LOCKOUT_MAX_SECONDS;
        }
    }

    public static int antennaRange() {
        try {
            return ANTENNA_RANGE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_RANGE;
        }
    }

    public static int antennaStandbyFe() {
        try {
            return ANTENNA_STANDBY_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_STANDBY_FE;
        }
    }

    public static int antennaPerSimFe() {
        try {
            return ANTENNA_PER_SIM_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_PER_SIM_FE;
        }
    }

    public static int antennaCallFe() {
        try {
            return ANTENNA_CALL_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_CALL_FE;
        }
    }

    public static int antennaFacetimeFe() {
        try {
            return ANTENNA_FACETIME_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_FACETIME_FE;
        }
    }

    public static int antennaMessageFe() {
        try {
            return ANTENNA_MESSAGE_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_MESSAGE_FE;
        }
    }

    public static int antennaPhotoMessageFe() {
        try {
            return ANTENNA_PHOTO_MESSAGE_FE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_PHOTO_MESSAGE_FE;
        }
    }

    public static int antennaCapacity() {
        try {
            return ANTENNA_CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_CAPACITY;
        }
    }

    public static int antennaMaxReceive() {
        try {
            return ANTENNA_MAX_RECEIVE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_MAX_RECEIVE;
        }
    }

    /**
     * Valeur imposée par un essai à {@link #antennaKeepsChunkLoaded()} (nulle : le fichier fait foi). En mémoire
     * seulement : le fichier de réglages n'est jamais réécrit.
     */
    private static volatile Boolean keepsChunkLoadedOverride;

    /** Essais seulement : impose {@link #antennaKeepsChunkLoaded()}, ou rend la main au fichier avec {@code null}. */
    public static void overrideAntennaKeepsChunkLoaded(Boolean value) {
        keepsChunkLoadedOverride = value;
    }

    public static boolean antennaKeepsChunkLoaded() {
        Boolean forced = keepsChunkLoadedOverride;
        if (forced != null) {
            return forced;
        }
        try {
            return ANTENNA_KEEPS_CHUNK_LOADED.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_KEEPS_CHUNK_LOADED;
        }
    }

    public static int antennaStaleTicks() {
        try {
            return ANTENNA_STALE_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ANTENNA_STALE_TICKS;
        }
    }

    public static int simRequestsMax() {
        try {
            return SIM_REQUESTS_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SIM_REQUESTS_MAX;
        }
    }

    /** Valeur imposée par un essai à {@link #freeLine()} (nulle : le fichier fait foi). En mémoire seulement. */
    private static volatile Boolean freeLineOverride;

    /** Essais seulement : impose {@link #freeLine()}, ou rend la main au fichier avec {@code null}. */
    public static void forceFreeLine(Boolean value) {
        freeLineOverride = value;
    }

    /** Ligne d'office pour chaque téléphone : ni carte SIM ni antenne nécessaires (vrai par défaut). */
    public static boolean freeLine() {
        Boolean forced = freeLineOverride;
        if (forced != null) {
            return forced;
        }
        try {
            return FREE_LINE.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    /** Valeur imposée par un essai à {@link #simCardsMax()} (nulle : le fichier fait foi). En mémoire seulement. */
    private static volatile Integer simCardsMaxOverride;

    /** Essais seulement : impose {@link #simCardsMax()}, ou rend la main au fichier avec {@code null}. */
    public static void overrideSimCardsMax(Integer value) {
        simCardsMaxOverride = value;
    }

    /** Cartes non désactivées (actives ou suspendues), au plus, par opérateur (revue finale du lot T2, I3). */
    public static int simCardsMax() {
        Integer forced = simCardsMaxOverride;
        if (forced != null) {
            return forced;
        }
        try {
            return SIM_CARDS_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SIM_CARDS_MAX;
        }
    }

    /** Valeur imposée par un essai à {@link #phoneTariffMax()} (nulle : le fichier fait foi). En mémoire seulement. */
    private static volatile Integer tariffMaxOverride;

    /** Essais seulement : impose {@link #phoneTariffMax()} (un réglage abaissé), ou rend la main au fichier. */
    public static void overridePhoneTariffMax(Integer value) {
        tariffMaxOverride = value;
    }

    public static int phoneTariffMax() {
        Integer forced = tariffMaxOverride;
        if (forced != null) {
            return forced;
        }
        try {
            return TARIFF_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_TARIFF_MAX;
        }
    }

    /** Taxe sur le téléphone la plus haute que le maire puisse fixer, en pour cent. */
    public static int phoneTaxMaxPercent() {
        try {
            return TAX_MAX_PERCENT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_TAX_MAX_PERCENT;
        }
    }

    public static int phoneDefaultTariffCap() {
        try {
            return TARIFF_CAP.get();
        } catch (IllegalStateException e) {
            return DEFAULT_TARIFF_CAP;
        }
    }

    public static int signalRefreshTicks() {
        try {
            return SIGNAL_REFRESH_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SIGNAL_REFRESH_TICKS;
        }
    }

    public static int emergencyCooldownSeconds() {
        try {
            return EMERGENCY_COOLDOWN_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_EMERGENCY_COOLDOWN_SECONDS;
        }
    }

    public static int callRingSeconds() {
        try {
            return CALL_RING_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CALL_RING_SECONDS;
        }
    }

    public static int callDialsPerMinute() {
        try {
            return CALL_DIALS_PER_MINUTE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CALL_DIALS_PER_MINUTE;
        }
    }

    public static int messagesPerMinute() {
        try {
            return MESSAGES_PER_MINUTE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_MESSAGES_PER_MINUTE;
        }
    }

    public static int speakerHearBlocks() {
        try {
            return SPEAKER_HEAR_BLOCKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SPEAKER_HEAR_BLOCKS;
        }
    }

    public static int speakerCaptureBlocks() {
        try {
            return SPEAKER_CAPTURE_BLOCKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SPEAKER_CAPTURE_BLOCKS;
        }
    }

    public static int photoMaxBytes() {
        try {
            return PHOTO_MAX_BYTES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTO_MAX_BYTES;
        }
    }

    public static int photoMaxWidth() {
        try {
            return PHOTO_MAX_WIDTH.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTO_MAX_WIDTH;
        }
    }

    public static int photoMaxHeight() {
        try {
            return PHOTO_MAX_HEIGHT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTO_MAX_HEIGHT;
        }
    }

    public static int photosPerPlayer() {
        try {
            return PHOTOS_PER_PLAYER.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTOS_PER_PLAYER;
        }
    }

    public static int photosServerMax() {
        try {
            return PHOTOS_SERVER_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTOS_SERVER_MAX;
        }
    }

    public static int photosPerMinute() {
        try {
            return PHOTOS_PER_MINUTE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_PHOTOS_PER_MINUTE;
        }
    }

    /** Une durée de viseur imposée par un essai de développement ({@code -1} : celle du réglage). */
    private static volatile long cameraMaxTicksOverride = -1L;

    /** Pour les essais de développement : impose la durée du viseur en tics ({@code -1} la rend au réglage). */
    public static void overrideCameraMaxTicksForTests(long ticks) {
        cameraMaxTicksOverride = ticks;
    }

    /** La durée du viseur en tics du serveur. */
    public static long cameraMaxTicks() {
        if (cameraMaxTicksOverride >= 0L) {
            return cameraMaxTicksOverride;
        }
        try {
            return CAMERA_MAX_SECONDS.get() * 20L;
        } catch (IllegalStateException e) {
            return DEFAULT_CAMERA_MAX_SECONDS * 20L;
        }
    }

    public static int voiceNoteMaxSeconds() {
        try {
            return VOICE_NOTE_MAX_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_VOICE_NOTE_MAX_SECONDS;
        }
    }

    public static int voiceNoteMaxBytes() {
        try {
            return VOICE_NOTE_MAX_BYTES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_VOICE_NOTE_MAX_BYTES;
        }
    }

    public static long voiceNoteStoreMaxBytes() {
        try {
            return VOICE_NOTE_STORE_MAX_MB.get() * 1_048_576L;
        } catch (IllegalStateException e) {
            return DEFAULT_VOICE_NOTE_STORE_MAX_MB * 1_048_576L;
        }
    }

    public static int galleryMax() {
        try {
            return GALLERY_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_GALLERY_MAX;
        }
    }

    /**
     * Les réglages de l'appareil photo, de ses vidéos et de la caméra d'appel (section {@code camera}). Les entiers
     * ont un plancher et un plafond ; {@code *Allowed} vaut 0 ou 1.
     */
    private enum Camera {
        ZOOM_MAX_PERCENT("zoomMaxPercent", 600, 150, 2000,
                "Appareil photo : zoom au plus de la molette, en pour cent (600 = x6). Le zoom revient à x1 en sortant du viseur."),
        VIDEO_MAX_SECONDS("videoMaxSeconds", 15, 3, 60,
                "Vidéo : durée au plus d'une prise (secondes) ; la prise s'arrête d'elle-même à cette durée."),
        VIDEO_FPS("videoFps", 6, 1, 15,
                "Vidéo : images par seconde enregistrées (chaque image est un JPEG ; pas de son)."),
        VIDEO_MAX_WIDTH("videoMaxWidth", 480, 64, 1280, "Vidéo : largeur (pixels) au plus de chaque image."),
        VIDEO_MAX_HEIGHT("videoMaxHeight", 270, 64, 720, "Vidéo : hauteur (pixels) au plus de chaque image."),
        VIDEO_MAX_BYTES("videoMaxBytes", 3_145_728, 65_536, 8_388_608,
                "Vidéo : taille au plus d'une vidéo (octets) ; le client baisse la qualité de chaque image pour tenir dessous,"
                        + " le serveur refuse au-delà. Pire cas sur le disque : videosServerMax x videoMaxBytes."),
        VIDEOS_PER_PLAYER("videosPerPlayer", 10, 1, 500,
                "Vidéo : vidéos qu'un joueur peut garder sur le serveur (elles comptent aussi dans photosPerPlayer)."),
        VIDEOS_SERVER_MAX("videosServerMax", 300, 1, 10_000,
                "Vidéo : vidéos que le serveur garde en tout (elles comptent aussi dans photosServerMax)."),
        CALL_WORLD_ALLOWED("callWorldAllowed", 1, 0, 1,
                "Caméra d'appel : 1 laisse un joueur qui le choisit montrer le monde autour de lui à son interlocuteur"
                        + " pendant un appel vidéo ; 0 l'interdit (l'interlocuteur voit alors seulement l'avatar)."),
        CALL_WORLD_FPS("callWorldFps", 4, 1, 10, "Caméra d'appel : images envoyées par seconde."),
        CALL_WORLD_WIDTH("callWorldWidth", 192, 64, 640, "Caméra d'appel : largeur (pixels) au plus de chaque image."),
        CALL_WORLD_HEIGHT("callWorldHeight", 108, 36, 360, "Caméra d'appel : hauteur (pixels) au plus de chaque image."),
        CALL_WORLD_FRAME_MAX_BYTES("callWorldFrameMaxBytes", 12_288, 1_024, 24_576,
                "Caméra d'appel : octets au plus d'une image ; le client baisse la qualité pour tenir dessous."),
        CALL_WORLD_BYTES_PER_SECOND("callWorldBytesPerSecond", 49_152, 4_096, 524_288,
                "Caméra d'appel : octets par seconde au plus qu'un joueur peut envoyer ; le serveur jette le surplus.");

        private final String key;
        private final int fallback;
        private final int min;
        private final int max;
        private final String comment;
        private ForgeConfigSpec.IntValue value;

        Camera(String key, int fallback, int min, int max, String comment) {
            this.key = key;
            this.fallback = fallback;
            this.min = min;
            this.max = max;
            this.comment = comment;
        }

        private void define(ForgeConfigSpec.Builder builder) {
            value = builder.comment(comment).defineInRange(key, fallback, min, max);
        }

        private int get() {
            try {
                return value.get();
            } catch (IllegalStateException e) {
                return fallback;
            }
        }
    }

    /** Zoom au plus de la molette du viseur, en pour cent (600 = x6). */
    public static int cameraZoomMaxPercent() {
        return Camera.ZOOM_MAX_PERCENT.get();
    }

    public static int videoMaxSeconds() {
        return Camera.VIDEO_MAX_SECONDS.get();
    }

    public static int videoFps() {
        return Camera.VIDEO_FPS.get();
    }

    public static int videoMaxWidth() {
        return Camera.VIDEO_MAX_WIDTH.get();
    }

    public static int videoMaxHeight() {
        return Camera.VIDEO_MAX_HEIGHT.get();
    }

    public static int videoMaxBytes() {
        return Camera.VIDEO_MAX_BYTES.get();
    }

    public static int videosPerPlayer() {
        return Camera.VIDEOS_PER_PLAYER.get();
    }

    public static int videosServerMax() {
        return Camera.VIDEOS_SERVER_MAX.get();
    }

    /** Le serveur laisse-t-il un joueur montrer le monde à son interlocuteur pendant un appel vidéo ? */
    public static boolean callWorldAllowed() {
        return Camera.CALL_WORLD_ALLOWED.get() != 0;
    }

    public static int callWorldFps() {
        return Camera.CALL_WORLD_FPS.get();
    }

    public static int callWorldWidth() {
        return Camera.CALL_WORLD_WIDTH.get();
    }

    public static int callWorldHeight() {
        return Camera.CALL_WORLD_HEIGHT.get();
    }

    public static int callWorldFrameMaxBytes() {
        return Camera.CALL_WORLD_FRAME_MAX_BYTES.get();
    }

    public static int callWorldBytesPerSecond() {
        return Camera.CALL_WORLD_BYTES_PER_SECOND.get();
    }

    /**
     * Les réglages de la vie sociale du téléphone (lot T5), section {@code social} : plafonds, freins et coûts d'Écho,
     * d'Ombre, de l'App Store, des annonces, des notes et de la carte. Tout ce qu'un joueur fait naître est plafonné ici.
     */
    private enum Social {
        ECHO_MAX_TEXT("echoMaxText", 280, 1, 1000, "Écho : caractères au plus d'une publication."),
        ECHO_POSTS_PER_HOUR("echoPostsPerHour", 10, 1, 1000, "Écho : publications qu'un joueur peut faire par heure."),
        ECHO_LIKES_PER_HOUR("echoLikesPerHour", 120, 1, 10000, "Écho : « j'aime » qu'un joueur peut donner ou retirer par heure."),
        ECHO_POSTS_MAX("echoPostsMax", 2000, 10, 100000, "Écho : publications gardées par le serveur ; au-delà, la plus ancienne tombe."),
        ECHO_KEEP_DAYS("echoKeepDays", 30, 1, 3650, "Écho : jours pendant lesquels une publication est gardée."),
        ECHO_MENTIONS_MAX("echoMentionsMax", 5, 0, 50, "Écho : mentions comptées au plus par publication."),
        ECHO_OFFICIAL_PER_DAY("echoOfficialPerDay", 3, 1, 100, "Écho : publications officielles du compte « Mairie » par jour."),
        ECHO_THUMB_MAX_BYTES("echoThumbMaxBytes", 49152, 4096, 1048576, "Écho : octets au plus de la vignette d'une photo."),
        ECHO_THUMB_WIDTH("echoThumbWidth", 480, 64, 1920, "Écho : largeur (pixels) au plus de la vignette d'une photo."),
        SHADOW_MAX_TEXT("shadowMaxText", 280, 1, 1000, "Ombre : caractères au plus d'un message."),
        SHADOW_MESSAGES_PER_MINUTE("shadowMessagesPerMinute", 6, 1, 600, "Ombre : messages qu'un téléphone peut envoyer par minute."),
        SHADOW_JOINS_PER_MINUTE("shadowJoinsPerMinute", 5, 1, 600, "Ombre : essais « Rejoindre » d'un téléphone par minute."),
        SHADOW_CHANNELS_PER_PHONE("shadowChannelsPerPhone", 20, 1, 500, "Ombre : canaux qu'un téléphone peut avoir rejoints."),
        SHADOW_CHANNELS_MAX("shadowChannelsMax", 2000, 10, 100000, "Ombre : canaux gardés par le serveur."),
        SHADOW_MESSAGES_PER_CHANNEL("shadowMessagesPerChannel", 500, 10, 10000, "Ombre : messages gardés par canal ; au-delà, le plus ancien tombe."),
        SHADOW_KEEP_HOURS("shadowKeepHours", 24, 1, 720, "Ombre : heures réelles avant qu'un message s'efface."),
        SHADOW_PSEUDOS_MAX("shadowPseudosMax", 5000, 10, 100000, "Ombre : pseudos gardés par le serveur."),
        ANTENNA_DOWNLOAD_FE("antennaDownloadFe", 1000, 0, 100000, "FE d'un coup pour chaque téléchargement d'appli relayé par l'antenne."),
        STORE_BUYS_PER_MINUTE("storeBuysPerMinute", 6, 1, 600, "App Store : achats qu'un joueur peut tenter par minute."),
        ADS_ACTIVE_PER_PLAYER("adsActivePerPlayer", 3, 1, 100, "Annonces : annonces actives au plus par joueur."),
        ADS_KEEP_DAYS("adsKeepDays", 7, 1, 365, "Annonces : jours pendant lesquels une annonce reste active."),
        ADS_MAX("adsMax", 500, 10, 100000, "Annonces : annonces gardées par le serveur."),
        ADS_POSTS_PER_HOUR("adsPostsPerHour", 10, 1, 1000, "Annonces : annonces qu'un joueur peut publier par heure."),
        NOTES_PER_PHONE("notesPerPhone", 50, 1, 1000, "Notes : notes au plus par téléphone."),
        NOTE_MAX_TEXT("noteMaxText", 2000, 1, 20000, "Notes : caractères au plus d'une note."),
        MAP_ANTENNAS_PER_PHONE("mapAntennasPerPhone", 256, 1, 4096, "Carte : antennes captées gardées au plus par téléphone.");

        private final String key;
        private final int fallback;
        private final int min;
        private final int max;
        private final String comment;
        private ForgeConfigSpec.IntValue value;

        Social(String key, int fallback, int min, int max, String comment) {
            this.key = key;
            this.fallback = fallback;
            this.min = min;
            this.max = max;
            this.comment = comment;
        }

        private void define(ForgeConfigSpec.Builder builder) {
            value = builder.comment(comment).defineInRange(key, fallback, min, max);
        }

        private int get() {
            try {
                return value.get();
            } catch (IllegalStateException e) {
                return fallback;
            }
        }
    }

    public static int echoMaxText() {
        return Social.ECHO_MAX_TEXT.get();
    }

    public static int echoPostsPerHour() {
        return Social.ECHO_POSTS_PER_HOUR.get();
    }

    public static int echoLikesPerHour() {
        return Social.ECHO_LIKES_PER_HOUR.get();
    }

    public static int echoPostsMax() {
        return Social.ECHO_POSTS_MAX.get();
    }

    public static int echoKeepDays() {
        return Social.ECHO_KEEP_DAYS.get();
    }

    public static int echoMentionsMax() {
        return Social.ECHO_MENTIONS_MAX.get();
    }

    public static int echoOfficialPerDay() {
        return Social.ECHO_OFFICIAL_PER_DAY.get();
    }

    public static int echoThumbMaxBytes() {
        return Social.ECHO_THUMB_MAX_BYTES.get();
    }

    public static int echoThumbWidth() {
        return Social.ECHO_THUMB_WIDTH.get();
    }

    public static int shadowMaxText() {
        return Social.SHADOW_MAX_TEXT.get();
    }

    public static int shadowMessagesPerMinute() {
        return Social.SHADOW_MESSAGES_PER_MINUTE.get();
    }

    public static int shadowJoinsPerMinute() {
        return Social.SHADOW_JOINS_PER_MINUTE.get();
    }

    public static int shadowChannelsPerPhone() {
        return Social.SHADOW_CHANNELS_PER_PHONE.get();
    }

    public static int shadowChannelsMax() {
        return Social.SHADOW_CHANNELS_MAX.get();
    }

    public static int shadowMessagesPerChannel() {
        return Social.SHADOW_MESSAGES_PER_CHANNEL.get();
    }

    public static int shadowKeepHours() {
        return Social.SHADOW_KEEP_HOURS.get();
    }

    public static int shadowPseudosMax() {
        return Social.SHADOW_PSEUDOS_MAX.get();
    }

    public static int antennaDownloadFe() {
        return Social.ANTENNA_DOWNLOAD_FE.get();
    }

    public static int storeBuysPerMinute() {
        return Social.STORE_BUYS_PER_MINUTE.get();
    }

    public static int adsActivePerPlayer() {
        return Social.ADS_ACTIVE_PER_PLAYER.get();
    }

    public static int adsKeepDays() {
        return Social.ADS_KEEP_DAYS.get();
    }

    public static int adsMax() {
        return Social.ADS_MAX.get();
    }

    public static int adsPostsPerHour() {
        return Social.ADS_POSTS_PER_HOUR.get();
    }

    public static int notesPerPhone() {
        return Social.NOTES_PER_PHONE.get();
    }

    public static int noteMaxText() {
        return Social.NOTE_MAX_TEXT.get();
    }

    public static int mapAntennasPerPhone() {
        return Social.MAP_ANTENNAS_PER_PHONE.get();
    }
}
