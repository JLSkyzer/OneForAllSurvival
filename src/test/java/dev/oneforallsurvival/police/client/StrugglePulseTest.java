package dev.oneforallsurvival.police.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StrugglePulseTest {

    /** Les envois d'une suite de tics, « tic:valeur ». */
    private static List<String> envois(StrugglePulse pulse, int tics, boolean active) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < tics; i++) {
            Optional<Boolean> envoi = pulse.tick(active);
            if (envoi.isPresent()) {
                out.add(i + ":" + envoi.get());
            }
        }
        return out;
    }

    @Test
    void aLAppuiPuisToutesLesDemiSecondesPuisUnRelachement() {
        StrugglePulse pulse = new StrugglePulse();
        assertEquals(List.of(), envois(pulse, 30, false));
        assertEquals(List.of("0:true", "10:true", "20:true"), envois(pulse, 25, true));
        assertEquals(List.of("0:false"), envois(pulse, 30, false));
        assertEquals(List.of("0:true"), envois(pulse, 3, true));
    }

    @Test
    void apresUneRemiseAZeroRienNEstARelacher() {
        StrugglePulse pulse = new StrugglePulse();
        pulse.tick(true);
        pulse.reset();
        assertEquals(List.of(), envois(pulse, 5, false));
    }
}
