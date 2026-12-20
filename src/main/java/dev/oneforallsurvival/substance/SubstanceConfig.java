package dev.oneforallsurvival.substance;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du serveur : tabac, alcool et drogues ({@code oneforallsurvival-substances.toml}). */
public final class SubstanceConfig {

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue TOBACCO_SEED_CHANCE;
    private static final ForgeConfigSpec.DoubleValue DREAM_SEED_CHANCE;
    private static final ForgeConfigSpec.DoubleValue WILD_TOBACCO_CHANCE;
    private static final ForgeConfigSpec.DoubleValue WILD_DREAMHERB_CHANCE;
    private static final ForgeConfigSpec.DoubleValue WILD_COFFEE_CHANCE;
    private static final ForgeConfigSpec.DoubleValue RUIN_MUSHROOM_CHANCE;

    private static final ForgeConfigSpec.IntValue LEVEL_TICKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Plantes de l'île (feature 129)").push("plants");
        TOBACCO_SEED_CHANCE = builder.comment("Chance qu'une herbe cassée donne une graine de tabac (1 sur 20).")
                .defineInRange("tobaccoSeedChance", 0.05, 0.0, 1.0);
        DREAM_SEED_CHANCE = builder.comment("Chance qu'une herbe cassée donne une graine d'herbe-songe (1 sur 50).")
                .defineInRange("dreamherbSeedChance", 0.02, 0.0, 1.0);
        WILD_TOBACCO_CHANCE = builder.comment("Poudre d'os sur l'herbe : chance par plante qui pousse de donner un",
                "plant de tabac sauvage (1 sur 15).").defineInRange("wildTobaccoChance", 1.0 / 15.0, 0.0, 1.0);
        WILD_DREAMHERB_CHANCE = builder.comment("Même chose pour l'herbe-songe sauvage (1 sur 40).")
                .defineInRange("wildDreamherbChance", 1.0 / 40.0, 0.0, 1.0);
        WILD_COFFEE_CHANCE = builder.comment("Poudre d'os sur l'herbe : chance par plante qui pousse de donner un",
                "caféier sauvage (1 sur 20).").defineInRange("wildCoffeeChance", 1.0 / 20.0, 0.0, 1.0);
        RUIN_MUSHROOM_CHANCE = builder.comment("Poudre d'os sur l'herbe : chance par plante qui pousse de donner un",
                "champignon des ruines (1 sur 25). Il ne tient qu'à l'ombre : en pleine lumière, la chance est perdue.")
                .defineInRange("ruinMushroomChance", 1.0 / 25.0, 0.0, 1.0);
        builder.pop();
        builder.comment("Ivresse (feature 132)").push("drink");
        LEVEL_TICKS = builder.comment("Durée d'un palier d'ivresse en ticks (2400 = deux minutes).")
                .defineInRange("levelTicks", 2400, 200, 72000);
        builder.pop();
        SPEC = builder.build();
    }

    private SubstanceConfig() {}

    private static double value(ForgeConfigSpec.DoubleValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static int levelTicks() {
        return SPEC.isLoaded() ? LEVEL_TICKS.get() : LEVEL_TICKS.getDefault();
    }

    public static double tobaccoSeedChance() {
        return value(TOBACCO_SEED_CHANCE);
    }

    public static double dreamSeedChance() {
        return value(DREAM_SEED_CHANCE);
    }

    public static double wildTobaccoChance() {
        return value(WILD_TOBACCO_CHANCE);
    }

    public static double wildDreamherbChance() {
        return value(WILD_DREAMHERB_CHANCE);
    }

    public static double wildCoffeeChance() {
        return value(WILD_COFFEE_CHANCE);
    }

    public static double ruinMushroomChance() {
        return value(RUIN_MUSHROOM_CHANCE);
    }
}
