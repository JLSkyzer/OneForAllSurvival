package dev.oneforallsurvival.phone.apps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** La mémoire de la Carte : chaque antenne notée une fois par téléphone, mémoire bornée, disque. */
class MapMemoryTest {

    private static final UUID TEL_A = new UUID(1, 1);
    private static final UUID TEL_B = new UUID(2, 2);

    private static MapMemory.Seen seen(int n) {
        return new MapMemory.Seen(new UUID(3, n), "0123456789ab", "Lagon", "minecraft:overworld",
                new BlockPos(n, 64, -n));
    }

    private static List<Integer> numbers(MapMemory m, UUID phone) {
        return m.of(phone).stream().map(s -> s.pos().getX()).toList();
    }

    @Test
    void uneAntenneEstNoteeUneFoisParTelephone() {
        MapMemory m = new MapMemory();
        assertFalse(m.knows(TEL_A, new UUID(3, 1), "0123456789ab"));
        assertTrue(m.note(TEL_A, seen(1), 8));
        assertTrue(m.knows(TEL_A, new UUID(3, 1), "0123456789ab"));
        m.setDirty(false);
        assertFalse(m.note(TEL_A, seen(1), 8));
        assertFalse(m.isDirty(), "déjà connue : rien n'est réécrit");
        assertEquals(1, m.of(TEL_A).size());
        assertEquals(List.of(), m.of(TEL_B), "un autre téléphone ne la voit pas");
    }

    @Test
    void uneAntennePasseeAUnAutreOperateurEstReecrite() {
        MapMemory m = new MapMemory();
        m.note(TEL_A, seen(1), 8);
        MapMemory.Seen autre = new MapMemory.Seen(new UUID(3, 1), "ba9876543210", "Mairie", "minecraft:overworld",
                new BlockPos(1, 64, -1));
        assertFalse(m.knows(TEL_A, autre.antenna(), autre.operatorId()));
        assertTrue(m.note(TEL_A, autre, 8));
        assertEquals(List.of(autre), m.of(TEL_A));
    }

    @Test
    void laMemoireEstBorneeLaPlusAncienneTombe() {
        MapMemory m = new MapMemory();
        for (int i = 1; i <= 5; i++) {
            m.note(TEL_A, seen(i), 3);
        }
        assertEquals(List.of(3, 4, 5), numbers(m, TEL_A));
    }

    @Test
    void leNombreDeTelephonesEstBorne() {
        MapMemory m = new MapMemory(2);
        m.note(TEL_A, seen(1), 8);
        m.note(TEL_B, seen(2), 8);
        m.note(new UUID(4, 4), seen(3), 8);
        assertEquals(2, m.phones());
        assertEquals(List.of(), m.of(TEL_A), "le téléphone le plus ancien est oublié");
    }

    @Test
    void oublierEtEffacer() {
        MapMemory m = new MapMemory();
        m.note(TEL_A, seen(1), 8);
        m.note(TEL_A, seen(2), 8);
        assertTrue(m.forget(TEL_A, new UUID(3, 1)));
        assertFalse(m.forget(TEL_A, new UUID(3, 1)));
        assertEquals(List.of(2), numbers(m, TEL_A));
        m.erase(TEL_A);
        assertEquals(0, m.phones());
    }

    @Test
    void disqueAllerRetourEtCorruption() {
        MapMemory m = new MapMemory();
        m.note(TEL_A, seen(1), 8);
        m.note(TEL_A, seen(2), 8);
        MapMemory back = MapMemory.load(m.save(new CompoundTag()));
        assertEquals(m.of(TEL_A), back.of(TEL_A));

        CompoundTag bad = new CompoundTag();
        bad.putString("phones", "x");
        assertEquals(0, MapMemory.load(bad).phones());

        ListTag antennas = new ListTag();
        antennas.add(new CompoundTag());
        CompoundTag sansPlace = new CompoundTag();
        sansPlace.putUUID("antenna", new UUID(3, 9));
        sansPlace.putString("operator", "0123456789ab");
        sansPlace.putString("dimension", "minecraft:overworld");
        antennas.add(sansPlace);
        CompoundTag phone = new CompoundTag();
        phone.putUUID("phone", TEL_A);
        phone.put("antennas", antennas);
        ListTag phones = new ListTag();
        phones.add(phone);
        CompoundTag tag = new CompoundTag();
        tag.put("phones", phones);
        assertEquals(0, MapMemory.load(tag).phones(), "aucune antenne lisible : pas de téléphone");
    }

    @Test
    void aucunIdentifiantDansUnToString() {
        MapMemory m = new MapMemory();
        m.note(TEL_A, seen(1), 8);
        String all = m + " " + m.of(TEL_A);
        assertFalse(all.contains(TEL_A.toString()));
        assertFalse(all.contains(new UUID(3, 1).toString()));
        assertFalse(all.contains("Lagon"));
    }
}
