package dev.oneforallsurvival.nickname;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class NicknameDataTest {

    @Test
    void survivesASaveAndALoad() {
        NicknameData data = new NicknameData();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        data.set(a, "Capitaine \u00C9clair", 123_456L, true);
        data.set(b, "Pirate", 999L, false);
        data.reset(b);
        data.noteRealName(a, "Robin");
        data.noteRealName(b, "Ma\u00EBlle");

        NicknameData back = NicknameData.load(data.save());

        assertEquals(Optional.of("Capitaine \u00C9clair"), back.nickname(a));
        assertEquals(123_456L, back.changedAt(a));
        assertEquals(Optional.empty(), back.nickname(b), "un surnom retiré reste retiré");
        assertEquals(Optional.of("Robin"), back.realName(a));
        assertEquals(Map.of(a, "Capitaine \u00C9clair"), back.allNicknames());
        assertEquals(Optional.of(a), back.ownerOfNickname("capitaine eclair"));
        assertEquals(Optional.of(b), back.ownerOfRealName("MAELLE"));
    }

    @Test
    void loadsAnEmptyOrForeignTag() {
        NicknameData data = NicknameData.load(new CompoundTag());
        assertTrue(data.allNicknames().isEmpty());
        assertFalse(data.ownerOfNickname("x").isPresent());
    }

    @Test
    void dirtyFlagOnlyForRealChanges() {
        NicknameData data = new NicknameData();
        UUID a = UUID.randomUUID();
        assertFalse(data.takeDirty());
        data.noteRealName(a, "Robin");
        assertTrue(data.takeDirty());
        data.noteRealName(a, "Robin");
        assertFalse(data.takeDirty(), "même nom : rien à sauver");
    }
}
