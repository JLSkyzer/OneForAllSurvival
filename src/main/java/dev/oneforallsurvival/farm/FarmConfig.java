package dev.oneforallsurvival.farm;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du métier d'agriculteur (fichier serveur {@code oneforallsurvival-farm.toml}). */
public final class FarmConfig {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.DoubleValue BONUS_CHANCE;
    private static final ForgeConfigSpec.IntValue GRANARY_SLOTS;
    private static final ForgeConfigSpec.IntValue GRANARY_LINES;
    private static final ForgeConfigSpec.IntValue STATEMENT_LINES;
    private static final ForgeConfigSpec.IntValue CARE_SATED_TICKS;
    private static final ForgeConfigSpec.IntValue CARE_HUNGRY_TICKS;
    private static final ForgeConfigSpec.IntValue CARE_RADIUS;
    private static final ForgeConfigSpec.IntValue CARE_CROWD_LIMIT;
    private static final ForgeConfigSpec.IntValue FEEDER_MEALS_PER_CYCLE;
    private static final ForgeConfigSpec.IntValue TROUGH_DRINK_MB;
    private static final ForgeConfigSpec.IntValue SMOKER_TICKS;
    private static final ForgeConfigSpec.IntValue SMOKER_LOG_TICKS;
    private static final ForgeConfigSpec.IntValue SMOKER_PLANK_TICKS;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SMOKER_EXTRA_FUELS;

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
        builder.push("livestock");
        CARE_SATED_TICKS = builder.comment("Ticks vécus par un animal depuis son dernier repas pendant lesquels il est rassasié (72000 = 1 h).")
                .defineInRange("satedTicks", 72_000, 1_200, 100_000_000);
        CARE_HUNGRY_TICKS = builder.comment("Ticks vécus depuis le dernier repas au-delà desquels il est affamé (216000 = 3 h). Il ne meurt jamais.")
                .defineInRange("hungryTicks", 216_000, 2_400, 200_000_000);
        CARE_RADIUS = builder.comment("Rayon, en blocs, de la mangeoire, de l'eau et de l'espace.")
                .defineInRange("careRadius", 8, 2, 16);
        CARE_CROWD_LIMIT = builder.comment("Animaux d'élevage au plus dans le rayon avant que plus aucun ne dépasse l'état normal.")
                .defineInRange("crowdLimit", 12, 2, 200);
        FEEDER_MEALS_PER_CYCLE = builder.comment("Animaux qu'une mangeoire nourrit au plus toutes les 5 secondes.")
                .defineInRange("feederMealsPerCycle", 3, 1, 20);
        TROUGH_DRINK_MB = builder.comment("Eau (mB) que boit un animal à portée d'un abreuvoir toutes les 5 minutes.")
                .defineInRange("troughDrinkMb", 20, 0, 1000);
        builder.pop();
        builder.push("smoker");
        SMOKER_TICKS = builder.comment("Durée par défaut d'un fumage, en ticks (6000 = 5 minutes) ; une recette peut fixer la sienne.")
                .defineInRange("smokeTicks", 6_000, 20, 1_000_000);
        SMOKER_LOG_TICKS = builder.comment("Ticks de fumée que donne une bûche (tag minecraft:logs).")
                .defineInRange("logBurnTicks", 9_600, 20, 1_000_000);
        SMOKER_PLANK_TICKS = builder.comment("Ticks de fumée que donne une planche (tag minecraft:planks).")
                .defineInRange("plankBurnTicks", 2_400, 20, 1_000_000);
        SMOKER_EXTRA_FUELS = builder.comment("Autres objets que le fumoir brûle (identifiants), en plus des bûches et des planches.")
                .defineListAllowEmpty("extraFuels", java.util.List.of("minecraft:stick"), o -> o instanceof String);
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

    public static dev.oneforallsurvival.farm.care.AnimalCareRules.Settings careSettings() {
        if (!SPEC.isLoaded()) {
            return dev.oneforallsurvival.farm.care.AnimalCareRules.DEFAULTS;
        }
        int sated = CARE_SATED_TICKS.get();
        int hungry = Math.max(CARE_HUNGRY_TICKS.get(), sated + 1);
        return new dev.oneforallsurvival.farm.care.AnimalCareRules.Settings(sated, hungry, CARE_CROWD_LIMIT.get());
    }

    public static int careRadius() {
        return SPEC.isLoaded() ? CARE_RADIUS.get() : 8;
    }

    public static int feederMealsPerCycle() {
        return SPEC.isLoaded() ? FEEDER_MEALS_PER_CYCLE.get() : 3;
    }

    public static int troughDrinkMb() {
        return SPEC.isLoaded() ? TROUGH_DRINK_MB.get() : 20;
    }

    public static int smokeTicks() {
        return SPEC.isLoaded() ? SMOKER_TICKS.get() : 6_000;
    }

    public static int logBurnTicks() {
        return SPEC.isLoaded() ? SMOKER_LOG_TICKS.get() : 9_600;
    }

    public static int plankBurnTicks() {
        return SPEC.isLoaded() ? SMOKER_PLANK_TICKS.get() : 2_400;
    }

    public static java.util.List<? extends String> smokerExtraFuels() {
        return SPEC.isLoaded() ? SMOKER_EXTRA_FUELS.get() : java.util.List.of("minecraft:stick");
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
