package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class BodyWoundsTest {

    private static CompoundTag entry(String part, String kind) {
        CompoundTag tag = new CompoundTag();
        tag.putString("part", part);
        tag.putString("kind", kind);
        tag.putLong("since", 7L);
        return tag;
    }

    private static CompoundTag with(CompoundTag... entries) {
        ListTag list = new ListTag();
        for (CompoundTag e : entries) {
            list.add(e);
        }
        CompoundTag persisted = new CompoundTag();
        persisted.put(BodyWounds.KEY, list);
        return persisted;
    }

    @Test
    void ceQuiEstEcritSeRelitALIdentique() {
        List<Wound> wounds = List.of(new Wound(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 1234L, 5, 6),
                new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, Long.MAX_VALUE, Integer.MAX_VALUE, 0),
                Wound.of(EnumPlayerPart.RIGHT_FOOT, WoundKind.FRACTURE, 0L),
                Wound.of(EnumPlayerPart.HEAD, WoundKind.INFECTION, 3L));
        CompoundTag persisted = new CompoundTag();
        persisted.putInt("autre", 1);
        BodyWounds.write(persisted, wounds);
        assertEquals(wounds, BodyWounds.read(persisted));
        assertEquals(1, persisted.getInt("autre"));
    }

    @Test
    void uneListeVideRetireLaCle() {
        CompoundTag persisted = with(entry("HEAD", "BLEED_LIGHT"));
        BodyWounds.write(persisted, List.of());
        assertFalse(persisted.contains(BodyWounds.KEY));
    }

    @Test
    void uneAncienneDonneeSansLaCleEstVide() {
        assertTrue(BodyWounds.read(new CompoundTag()).isEmpty());
    }

    @Test
    void uneValeurCorrompueEstIgnoree() {
        CompoundTag persisted = with(entry("TAIL", "BLEED_LIGHT"), entry("HEAD", "PLAGUE"), entry("HEAD", "FRACTURE"),
                new CompoundTag(), entry("LEFT_LEG", "FRACTURE"), entry("LEFT_LEG", "FRACTURE"),
                entry("BODY", "INFECTION"));
        assertEquals(List.of(Wound.of(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, 7L),
                Wound.of(EnumPlayerPart.BODY, WoundKind.INFECTION, 7L)), BodyWounds.read(persisted));
    }

    @Test
    void unMauvaisTypeSousLaCleEstIgnore() {
        CompoundTag persisted = new CompoundTag();
        persisted.putString(BodyWounds.KEY, "n'importe quoi");
        assertTrue(BodyWounds.read(persisted).isEmpty());
        ListTag strings = new ListTag();
        strings.add(StringTag.valueOf("x"));
        persisted.put(BodyWounds.KEY, strings);
        assertTrue(BodyWounds.read(persisted).isEmpty());
    }
}
