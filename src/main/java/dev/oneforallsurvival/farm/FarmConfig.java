package dev.oneforallsurvival.farm;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du métier d'agriculteur (fichier serveur {@code oneforallsurvival-farm.toml}). */
public final class FarmConfig {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue BONUS_CHANCE;
    private static final ForgeConfigSpec.IntValue GRANARY_SLOTS;
    private static final ForgeConfigSpec.IntValue GRANARY_LINES;
    private static final ForgeConfigSpec.IntValue STATEMENT_LINES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("harvest");
        BONUS_CHANCE = builder
                .comment("Chance, pour un agriculteur, d'un produit de plus sur chaque case récoltée à la faucille ou à la faux.")
                .defineInRange("farmerBonusChance", 0.2D, 0.0D, 1.0D);
        builder.pop();
        builder.push("granary");
        GRANARY_SLOTS = builder.comment("Cases d'un grenier communal (54 par page).")
                .defineInRange("granarySlots", 108, 54, 432);
        GRANARY_LINES = builder.comment("Lignes gardées au registre d'un grenier ; les plus anciennes partent d'abord.")
                .defineInRange("granaryLedgerLines", 500, 20, 5000);
        STATEMENT_LINES = builder.comment("Lignes, les plus récentes, recopiées sur un relevé du grenier.")
                .defineInRange("granaryStatementLines", 40, 5, 200);
        builder.pop();
        SPEC = builder.build();
    }

    private static volatile Double bonusForTest;

    private FarmConfig() {}

    public static int granarySlots() {
        return SPEC.isLoaded() ? GRANARY_SLOTS.get() : 108;
    }

    public static int granaryLedgerLines() {
        return SPEC.isLoaded() ? GRANARY_LINES.get() : 500;
    }

    public static int granaryStatementLines() {
        return SPEC.isLoaded() ? STATEMENT_LINES.get() : 40;
    }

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
