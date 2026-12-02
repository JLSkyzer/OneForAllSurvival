package dev.oneforallsurvival.phone.client.facetime;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.oneforallsurvival.phone.client.facetime.FaceTimeSkins.Source;
import org.junit.jupiter.api.Test;

class FaceTimeSkinsTest {

    @Test
    void lOrdreEstSuiviPuisProfilPuisDefaut() {
        assertEquals(Source.FOLLOWED, FaceTimeSkins.choose(true, true));
        assertEquals(Source.FOLLOWED, FaceTimeSkins.choose(true, false));
        assertEquals(Source.PROFILE, FaceTimeSkins.choose(false, true));
        assertEquals(Source.DEFAULT, FaceTimeSkins.choose(false, false));
    }
}
