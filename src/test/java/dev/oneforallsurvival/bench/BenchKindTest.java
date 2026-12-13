package dev.oneforallsurvival.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** L'établi du policier (lot P2) : son identité, le routage de ses recettes et ses textes. */
class BenchKindTest {

    @Test
    void laPoliceAUnEtabli() {
        BenchKind police = BenchKind.byId("police");
        assertEquals("police", police.id());
        assertEquals("policier", police.roleId());
        assertEquals("message.oneforallsurvival.police_only", police.roleOnlyKey());
        assertEquals(police, BenchKind.byBlock(new ResourceLocation("oneforallsurvival:police_bench")));
        // En dernier : les rangs écrits aux paquets et le départage entre métiers ne bougent pas.
        assertEquals(List.of("engineer", "doctor", "police", "farmer"),
                java.util.Arrays.stream(BenchKind.values()).map(BenchKind::id).toList());
    }

    @Test
    void leTagDeLaPolicePasseAvantLeModDeLIngenieur() {
        BenchKind police = BenchKind.byId("police");
        org.junit.jupiter.api.Assertions.assertNotEquals(BenchKind.ENGINEER, police);
        ResourceLocation menottes = new ResourceLocation("oneforallsurvival:handcuffs");
        Map<BenchKind, Set<String>> mods = Map.of(BenchKind.ENGINEER, Set.of("oneforallsurvival"));
        assertEquals(Optional.of(police),
                BenchRouting.kindOf(menottes, Map.of(police, Set.of(menottes)), mods));
    }

    @Test
    void lesTextesDeLEtabliDePoliceExistent() throws IOException {
        BenchKind police = BenchKind.byId("police");
        assertEquals("message.oneforallsurvival.bench.refused.wrong_role.police",
                OrderResult.WRONG_ROLE.refusalKey(police));
        for (String nom : List.of("fr_fr", "en_us")) {
            JsonObject langue;
            try (InputStream in = BenchKindTest.class
                    .getResourceAsStream("/assets/oneforallsurvival/lang/" + nom + ".json")) {
                assertNotNull(in, nom);
                langue = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            for (OrderResult refus : OrderResult.values()) {
                if (refus != OrderResult.OK) {
                    assertNotNull(langue.get(refus.refusalKey(police)), nom + " " + refus.refusalKey(police));
                }
            }
            for (String cle : List.of("block.oneforallsurvival.police_bench",
                    "block.oneforallsurvival.police_bench.tooltip", "gui.oneforallsurvival.bench.stock.title.police",
                    "gui.oneforallsurvival.bench.stock.back.tooltip.police")) {
                assertNotNull(langue.get(cle), nom + " : clé absente " + cle);
            }
        }
    }
}
