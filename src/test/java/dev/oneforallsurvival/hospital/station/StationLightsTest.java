package dev.oneforallsurvival.hospital.station;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class StationLightsTest {

    /** Les blocs alimentés par un coffret, lus dans l'étiquette livrée (sans les blocs d'essai). */
    private static List<String> powered() throws Exception {
        List<String> ids = new ArrayList<>();
        try (Reader reader = new InputStreamReader(StationLightsTest.class.getResourceAsStream(
                "/data/oneforallsurvival/tags/blocks/powered_medical.json"), StandardCharsets.UTF_8)) {
            JsonObject tag = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement value : tag.getAsJsonArray("values")) {
                String id = value.getAsJsonObject().get("id").getAsString();
                if (id.startsWith("hospitals:")) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    @Test
    void chaqueBlocAlimenteAUneLedPoseeSurSonModele() throws Exception {
        List<String> ids = powered();
        assertTrue(ids.size() >= 15, ids.toString());
        for (String id : ids) {
            assertTrue(StationLights.hasSpot(id), id + " n'a pas de place pour sa LED");
        }
    }

    @Test
    void uneLedEstPetiteEtPasDansUnCoinEnLAir() throws Exception {
        for (String id : powered()) {
            float[] box = StationLights.box(StationLights.spot(id).power(), Direction.NORTH);
            assertTrue(box[3] - box[0] <= 1.0f / 16.0f + 1e-4f, id + " : LED trop large");
            assertTrue(box[4] - box[1] <= 1.0f / 16.0f + 1e-4f, id + " : LED trop haute");
            assertTrue(box[5] - box[2] <= 0.5f / 16.0f + 1e-4f, id + " : LED trop épaisse");
        }
    }

    @Test
    void laLedTourneAvecLeBloc() {
        float[] north = {0.25f, 0.5f, 0.125f, 0.3125f, 0.5625f, 0.15625f};
        assertArrayEquals(north, StationLights.rotate(north, Direction.NORTH), 1e-5f);
        // Comme le « y: 90 » de l'état de bloc : la face nord part à l'est.
        assertArrayEquals(new float[] {0.84375f, 0.5f, 0.25f, 0.875f, 0.5625f, 0.3125f},
                StationLights.rotate(north, Direction.EAST), 1e-5f);
        assertArrayEquals(new float[] {0.6875f, 0.5f, 0.84375f, 0.75f, 0.5625f, 0.875f},
                StationLights.rotate(north, Direction.SOUTH), 1e-5f);
        assertArrayEquals(new float[] {0.125f, 0.5f, 0.6875f, 0.15625f, 0.5625f, 0.75f},
                StationLights.rotate(north, Direction.WEST), 1e-5f);
    }

    @Test
    void leMoniteurEtLaTeteDeLitTracentSurLeurEcran() {
        assertTrue(StationLights.spot("hospitals:heart_rate_monitor").screen() != null);
        assertTrue(StationLights.spot("hospitals:bedside_head_unit").screen() != null);
        assertFalse(StationLights.spot("hospitals:iv_stand").screen() != null);
    }

    @Test
    void laPercheASaLedBleueAPartDeLaVerte() {
        StationLights.Spot stand = StationLights.spot("hospitals:iv_stand");
        assertNotEquals(null, stand.drip());
        assertNotEquals(stand.power()[0], stand.drip()[0], 0.5f);
    }

    @Test
    void unBlocInconnuGardeUneLedSurSaFaceAvant() {
        assertFalse(StationLights.hasSpot("autremod:machine"));
        float[] box = StationLights.box(StationLights.spot("autremod:machine").power(), Direction.NORTH);
        assertEquals(0.0f, box[5], 0.04f);
    }
}
