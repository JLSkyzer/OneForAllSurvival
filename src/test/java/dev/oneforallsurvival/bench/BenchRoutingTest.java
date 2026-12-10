package dev.oneforallsurvival.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class BenchRoutingTest {

    private static final Map<BenchKind, Set<String>> MODS = Map.of(BenchKind.ENGINEER,
            Set.of("create", "oneforallsurvival"), BenchKind.DOCTOR, Set.of("hospitals", "firstaid"));
    private static final Map<BenchKind, Set<ResourceLocation>> NONE = Map.of();

    private static ResourceLocation id(String s) {
        return new ResourceLocation(s);
    }

    private static Optional<BenchKind> kind(String result, Map<BenchKind, Set<ResourceLocation>> tagged,
            Map<BenchKind, Set<String>> mods) {
        return BenchRouting.kindOf(id(result), tagged, mods);
    }

    @Test
    void leModDonneLeMetier() {
        assertEquals(Optional.of(BenchKind.DOCTOR), kind("hospitals:scalpel", NONE, MODS));
        assertEquals(Optional.of(BenchKind.ENGINEER), kind("oneforallsurvival:wire", NONE, MODS));
        assertEquals(Optional.of(BenchKind.ENGINEER), kind("create:cogwheel", NONE, MODS));
    }

    @Test
    void leTagPasseAvantLeMod() {
        var tagged = Map.of(BenchKind.DOCTOR, Set.of(id("oneforallsurvival:plaster_cast")));
        assertEquals(Optional.of(BenchKind.DOCTOR), kind("oneforallsurvival:plaster_cast", tagged, MODS));
        assertEquals(Optional.of(BenchKind.ENGINEER), kind("oneforallsurvival:wire", tagged, MODS));
    }

    @Test
    void personneNeRevendique() {
        assertEquals(Optional.empty(), kind("minecraft:white_wool", NONE, MODS));
        var seulIngenieur = Map.of(BenchKind.ENGINEER, Set.of("oneforallsurvival"), BenchKind.DOCTOR, Set.<String>of());
        assertEquals(Optional.empty(), kind("hospitals:scalpel", NONE, seulIngenieur));
        assertEquals(Optional.of(BenchKind.ENGINEER), kind("oneforallsurvival:wire", NONE, seulIngenieur));
    }

    @Test
    void unModRevendiqueDeuxFoisVaAuPremierEtSeSignale() {
        var mods = Map.of(BenchKind.ENGINEER, Set.of("hospitals"), BenchKind.DOCTOR, Set.of("hospitals"));
        assertEquals(Optional.of(BenchKind.ENGINEER), kind("hospitals:scalpel", NONE, mods));
        var tagged = Map.of(BenchKind.DOCTOR, Set.of(id("hospitals:scalpel")));
        assertEquals(Optional.of(BenchKind.DOCTOR), kind("hospitals:scalpel", tagged, mods));
        assertEquals(Map.of("mod hospitals", List.of(BenchKind.ENGINEER, BenchKind.DOCTOR)),
                BenchRouting.conflicts(List.of(id("hospitals:scalpel"), id("hospitals:forceps")), tagged, mods));
        assertEquals(Map.of(), BenchRouting.conflicts(List.of(id("hospitals:scalpel")), tagged, MODS));
    }

    @Test
    void unMetierInconnuEstLIngenieur() {
        assertEquals(BenchKind.ENGINEER, BenchKind.byId(""));
        assertEquals(BenchKind.ENGINEER, BenchKind.byId("cuisinier"));
        assertEquals(BenchKind.DOCTOR, BenchKind.byId("doctor"));
        assertEquals(BenchKind.DOCTOR, BenchKind.byBlock(id("oneforallsurvival:doctor_bench")));
        assertEquals(BenchKind.ENGINEER, BenchKind.byBlock(id("minecraft:air")));
        assertEquals("medecin", BenchKind.DOCTOR.roleId());
    }
}
