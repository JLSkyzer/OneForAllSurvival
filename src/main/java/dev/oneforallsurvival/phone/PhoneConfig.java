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
    private static final ForgeConfigSpec.IntValue SIM_REQUESTS_MAX;
    private static final ForgeConfigSpec.IntValue SIM_CARDS_MAX;
    private static final ForgeConfigSpec.IntValue TARIFF_MAX;
    private static final ForgeConfigSpec.IntValue TARIFF_CAP;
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

    public static int galleryMax() {
        try {
            return GALLERY_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_GALLERY_MAX;
        }
    }
}
