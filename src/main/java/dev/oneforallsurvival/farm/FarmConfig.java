package dev.oneforallsurvival.farm;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du métier d'agriculteur (fichier serveur {@code oneforallsurvival-farm.toml}). */
public final class FarmConfig {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue BONUS_CHANCE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("harvest");
        BONUS_CHANCE = builder
                .comment("Chance, pour un agriculteur, d'un produit de plus sur chaque case récoltée à la faucille ou à la faux.")
                .defineInRange("farmerBonusChance", 0.2D, 0.0D, 1.0D);
        builder.pop();
        SPEC = builder.build();
    }

    private static volatile Double bonusForTest;

    private FarmConfig() {}

    public static double farmerBonusChance() {
        if (bonusForTest != null) {
            return bonusForTest;
        }
        return SPEC.isLoaded() ? BONUS_CHANCE.get() : 0.2D;
    }

    /** Essais seulement : impose la chance de bonus, sans toucher au fichier ; {@code null} rend le réglage. */
    public static void setBonusForTest(Double chance) {
        bonusForTest = chance;
    }
}
