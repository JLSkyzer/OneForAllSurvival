package dev.oneforallsurvival.phone.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class ExtraTest {

    private static Message withExtra(Extra extra) {
        return new Message(UUID.randomUUID(), Message.Direction.OUT, "", 5L, Message.Status.SENT, null, extra);
    }

    @Test
    void everyKindSurvivesTheSavedFile() {
        UUID voice = UUID.randomUUID();
        for (Extra extra : new Extra[] {Extra.location("minecraft:overworld", -120, 340), Extra.voice(voice, 12_500),
            Extra.contact("Marie", "0612345678")}) {
            Message back = Message.load(withExtra(extra).save());
            assertNotNull(back, extra.kind().name());
            assertEquals(extra, back.extra());
        }
    }

    @Test
    void anExtraThatCannotBeReadDropsTheMessageInsteadOfShowingGarbage() {
        CompoundTag tag = withExtra(Extra.location("minecraft:overworld", 1, 2)).save();
        tag.getCompound("extra").putString("kind", "INCONNU");
        assertNull(Message.load(tag));
        CompoundTag number = withExtra(Extra.contact("Marie", "0612345678")).save();
        number.getCompound("extra").putString("number", "pas un numéro");
        assertNull(Message.load(number));
        CompoundTag voice = withExtra(Extra.voice(UUID.randomUUID(), 1000)).save();
        voice.getCompound("extra").remove("ref");
        assertNull(Message.load(voice));
        CompoundTag noPosition = withExtra(Extra.location("minecraft:overworld", 1, 2)).save();
        noPosition.getCompound("extra").remove("x");
        assertNull(Message.load(noPosition));
    }

    @Test
    void aVoiceDurationIsBoundedAndNothingPrivateShowsInToString() {
        assertEquals(Extra.MAX_VOICE_MILLIS, Extra.voice(UUID.randomUUID(), Integer.MAX_VALUE).n());
        assertEquals(1, Extra.voice(UUID.randomUUID(), -5).n());
        Extra contact = Extra.contact("Marie", "0612345678");
        assertFalse(contact.toString().contains("Marie"));
        assertFalse(contact.toString().contains("0612345678"));
        assertTrue(Extra.location("minecraft:overworld", 1234, 5678).toString().indexOf("1234") < 0);
    }

    @Test
    void aMessageWithoutExtraKeepsItsOldFileFormat() {
        Message plain = new Message(UUID.randomUUID(), Message.Direction.IN, "salut", 7L, Message.Status.SENT, null);
        CompoundTag tag = plain.save();
        assertFalse(tag.contains("extra"));
        assertNull(Message.load(tag).extra());
    }
}
