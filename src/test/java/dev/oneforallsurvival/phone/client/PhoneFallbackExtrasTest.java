package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.message.Extra;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Line;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le repli Java montre les bulles du bouton « + » (position, vocal, contact) et ouvre les photos en grand. */
class PhoneFallbackExtrasTest {

    private static Line line(Extra extra, boolean gone) {
        return new Line(UUID.randomUUID(), false, "", 1L, false, null, false, extra, gone);
    }

    @Test
    void positionVoiceAndContactBubblesSayWhatTheyAre() {
        var bubbles = PhoneFallbackMessages.bubbles(List.of(
                line(Extra.location("minecraft:overworld", -12, 40), false),
                line(Extra.voice(UUID.randomUUID(), 75_000), false),
                line(Extra.voice(UUID.randomUUID(), 3_000), true),
                line(Extra.contact("Marie", "0612345678"), false)), 200, String::length);
        assertEquals(List.of("[Position -12, 40]"), bubbles.get(0).lines());
        assertEquals(List.of("[Vocal 1:15]"), bubbles.get(1).lines());
        assertEquals(List.of("[Vocal introuvable]"), bubbles.get(2).lines());
        assertEquals(List.of("[Contact Marie 0612345678]"), bubbles.get(3).lines());
        for (var b : bubbles) {
            assertFalse(b.openable(), "seule une photo s'ouvre en grand");
        }
    }

    @Test
    void aPhotoBubbleOpensFullSizeUnlessRemoved() {
        UUID photo = UUID.randomUUID();
        var open = PhoneFallbackMessages.bubbles(List.of(new Line(UUID.randomUUID(), true, "vue", 1L, false, photo, false)),
                200, String::length).get(0);
        assertTrue(open.openable());
        var removed = PhoneFallbackMessages.bubbles(List.of(new Line(UUID.randomUUID(), true, "", 1L, false, photo, true)),
                200, String::length).get(0);
        assertFalse(removed.openable());
    }

    @Test
    void durationIsMinutesAndSeconds() {
        assertEquals("0:00", PhoneFallbackMessages.duration(0));
        assertEquals("0:09", PhoneFallbackMessages.duration(9_999));
        assertEquals("1:00", PhoneFallbackMessages.duration(60_000));
        assertEquals("0:00", PhoneFallbackMessages.duration(-5));
    }
}
