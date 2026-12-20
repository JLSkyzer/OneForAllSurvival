package dev.oneforallsurvival.mine;

/**
 * Le remplacement des biomes d'eau de l'Overworld par des biomes de terre, règle pure sur le nom du biome. La forme du
 * terrain ne change pas (le relief vient du bruit, pas des biomes) : un ancien océan devient un bas-fond sec.
 */
public final class MineBiomes {

    private MineBiomes() {}

    /**
     * Le biome de terre qui remplace {@code path} (nom sans espace de noms) ; {@code null} quand il reste tel quel.
     * {@code water} dit que le biome porte l'étiquette {@code is_ocean}, {@code is_river} ou {@code is_beach}.
     */
    public static String replacement(String path, boolean water) {
        switch (path) {
            case "frozen_ocean", "deep_frozen_ocean", "frozen_river", "snowy_beach":
                return "snowy_plains";
            case "cold_ocean", "deep_cold_ocean":
                return "taiga";
            case "warm_ocean":
                return "savanna";
            case "ocean", "deep_ocean", "lukewarm_ocean", "deep_lukewarm_ocean", "river", "beach":
                return "plains";
            default:
                return water ? "plains" : null;
        }
    }
}
