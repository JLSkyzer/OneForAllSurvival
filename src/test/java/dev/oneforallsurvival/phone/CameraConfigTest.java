package dev.oneforallsurvival.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;

/** Les réglages de l'appareil photo, des vidéos et de la caméra d'appel : défauts et bornes de chaque clé. */
class CameraConfigTest {

    private static ForgeConfigSpec.ValueSpec spec(String key) {
        Object o = PhoneConfig.SPEC.getSpec().get("camera." + key);
        assertTrue(o instanceof ForgeConfigSpec.ValueSpec, "clé camera." + key + " absente");
        return (ForgeConfigSpec.ValueSpec) o;
    }

    private static void entier(String key, int defaut, int min, int max) {
        ForgeConfigSpec.ValueSpec s = spec(key);
        assertEquals(defaut, s.getDefault(), key);
        assertTrue(s.test(min), key + " accepte son minimum");
        assertTrue(s.test(max), key + " accepte son maximum");
        assertFalse(s.test(min - 1), key + " refuse sous le minimum");
        assertFalse(s.test(max + 1), key + " refuse au-dessus du maximum");
    }

    @Test
    void lesValeursParDefautEtLesBornes() {
        entier("zoomMaxPercent", 600, 150, 2000);
        entier("videoMaxSeconds", 15, 3, 60);
        entier("videoFps", 6, 1, 15);
        entier("videoMaxWidth", 480, 64, 1280);
        entier("videoMaxHeight", 270, 64, 720);
        entier("videoMaxBytes", 3_145_728, 65_536, 8_388_608);
        entier("videosPerPlayer", 10, 1, 500);
        entier("videosServerMax", 300, 1, 10_000);
        entier("callWorldAllowed", 1, 0, 1);
        entier("callWorldFps", 4, 1, 10);
        entier("callWorldWidth", 192, 64, 640);
        entier("callWorldHeight", 108, 36, 360);
        entier("callWorldFrameMaxBytes", 12_288, 1_024, 24_576);
        entier("callWorldBytesPerSecond", 49_152, 4_096, 524_288);
    }

    @Test
    void lesLecteursRendentLesDefautsSansConfigurationChargee() {
        assertEquals(600, PhoneConfig.cameraZoomMaxPercent());
        assertEquals(15, PhoneConfig.videoMaxSeconds());
        assertEquals(6, PhoneConfig.videoFps());
        assertEquals(3_145_728, PhoneConfig.videoMaxBytes());
        assertTrue(PhoneConfig.callWorldAllowed());
        assertEquals(4, PhoneConfig.callWorldFps());
    }

    @Test
    void leDebitMaximumTientDansLesPlafondsDuPaquet() {
        // Une image au plus de callWorldFrameMaxBytes ; son plafond de réglage est celui du paquet du réseau.
        assertEquals(24_576, dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket.MAX_BYTES);
        assertTrue(PhoneConfig.callWorldFrameMaxBytes() <= dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket.MAX_BYTES);
        // Une vidéo au plus de videoMaxBytes : ce que le paquet d'envoi peut annoncer.
        assertTrue(PhoneConfig.videoMaxBytes() <= PhoneMediaUploadPacketLimits.MAX);
    }

    /** Le plafond de taille d'un envoi, relu du paquet. */
    private static final class PhoneMediaUploadPacketLimits {
        static final int MAX = dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.MAX_BYTES;
    }
}
