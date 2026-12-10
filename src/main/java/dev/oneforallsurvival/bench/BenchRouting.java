package dev.oneforallsurvival.bench;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/**
 * La seule règle qui dit à quel établi va un résultat : le tag de métier d'abord, puis la liste de mods, puis l'ordre de
 * l'énumération. Ce qui reste sur la table pour tous (réglage, tag) est jugé avant, par le catalogue.
 */
public final class BenchRouting {

    private BenchRouting() {}

    /** Le métier qui fabrique ce résultat ; vide si aucun ne le revendique. */
    public static Optional<BenchKind> kindOf(ResourceLocation result, Map<BenchKind, Set<ResourceLocation>> tagged,
            Map<BenchKind, Set<String>> mods) {
        for (BenchKind kind : BenchKind.values()) {
            if (tagged.getOrDefault(kind, Set.of()).contains(result)) {
                return Optional.of(kind);
            }
        }
        for (BenchKind kind : BenchKind.values()) {
            if (mods.getOrDefault(kind, Set.of()).contains(result.getNamespace())) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    /**
     * Les revendications doubles parmi ces résultats : un objet tagué par deux métiers (« objet modid:chose ») ou un mod
     * listé par deux métiers (« mod modid »), avec les métiers dans l'ordre qui tranche.
     */
    public static Map<String, List<BenchKind>> conflicts(Collection<ResourceLocation> results,
            Map<BenchKind, Set<ResourceLocation>> tagged, Map<BenchKind, Set<String>> mods) {
        Map<String, List<BenchKind>> out = new TreeMap<>();
        for (ResourceLocation result : results) {
            claim(out, "objet " + result, tagged, result);
            claim(out, "mod " + result.getNamespace(), mods, result.getNamespace());
        }
        return out;
    }

    private static <T> void claim(Map<String, List<BenchKind>> out, String label, Map<BenchKind, Set<T>> claims,
            T value) {
        List<BenchKind> kinds = new ArrayList<>();
        for (BenchKind kind : BenchKind.values()) {
            if (claims.getOrDefault(kind, Set.of()).contains(value)) {
                kinds.add(kind);
            }
        }
        if (kinds.size() > 1) {
            out.put(label, kinds);
        }
    }
}
