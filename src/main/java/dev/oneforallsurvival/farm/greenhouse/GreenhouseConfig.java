package dev.oneforallsurvival.farm.greenhouse;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages de la serre (fichier serveur {@code oneforallsurvival-greenhouse.toml}). Valeurs de départ, à équilibrer. */
public final class GreenhouseConfig {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.IntValue MAX_WIDTH;
    private static final ForgeConfigSpec.IntValue MAX_HEIGHT;
    private static final ForgeConfigSpec.DoubleValue MULTIPLIER;
    private static final ForgeConfigSpec.IntValue ENERGY;
    private static final ForgeConfigSpec.IntValue SCAN_TICKS;
    private static final ForgeConfigSpec.IntValue MAX_GROWTHS;
    private static final ForgeConfigSpec.IntValue MOISTURE_PERIOD;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("greenhouse");
        MAX_WIDTH = builder.comment("Largeur et profondeur maximales du volume surveillé, en blocs.")
                .defineInRange("greenhouseMaxWidth", 16, 3, 32);
        MAX_HEIGHT = builder.comment("Hauteur maximale du volume surveillé, en blocs.")
                .defineInRange("greenhouseMaxHeight", 8, 2, 16);
        MULTIPLIER = builder.comment("Vitesse de croissance d'une culture dans une serre complète et alimentée (2.0 = le double).")
                .defineInRange("greenhouseGrowthMultiplier", 2.0D, 1.0D, 4.0D);
        ENERGY = builder.comment("FE consommés à chaque tick de travail (une serre complète qui a des cultures).")
                .defineInRange("greenhouseEnergy", 12, 1, GreenhouseControllerBlockEntity.MAX_RECEIVE);
        SCAN_TICKS = builder.comment("Ticks entre deux relevés du volume (une vitre cassée se voit au prochain).")
                .defineInRange("greenhouseScanTicks", 60, 10, 1200);
        MAX_GROWTHS = builder.comment("Croissances en plus données au plus par tick et par contrôleur.")
                .defineInRange("greenhouseMaxGrowthsPerTick", 4, 1, 32);
        MOISTURE_PERIOD = builder.comment("Ticks de travail entre deux arrosages des terres sans eau voisine.")
                .defineInRange("greenhouseMoisturePeriod", 100, 20, 1200);
        builder.pop();
        SPEC = builder.build();
    }

    private static volatile Double multiplierForTest;
    private static volatile Integer maxGrowthsForTest;

    private GreenhouseConfig() {}

    public static int maxWidth() {
        return SPEC.isLoaded() ? MAX_WIDTH.get() : 16;
    }

    public static int maxHeight() {
        return SPEC.isLoaded() ? MAX_HEIGHT.get() : 8;
    }

    public static double multiplier() {
        if (multiplierForTest != null) {
            return multiplierForTest;
        }
        return SPEC.isLoaded() ? MULTIPLIER.get() : 2.0D;
    }

    public static int energy() {
        return SPEC.isLoaded() ? ENERGY.get() : 12;
    }

    public static int scanTicks() {
        return SPEC.isLoaded() ? SCAN_TICKS.get() : 60;
    }

    public static int maxGrowthsPerTick() {
        if (maxGrowthsForTest != null) {
            return maxGrowthsForTest;
        }
        return SPEC.isLoaded() ? MAX_GROWTHS.get() : 4;
    }

    public static int moisturePeriod() {
        return SPEC.isLoaded() ? MOISTURE_PERIOD.get() : 100;
    }

    /** Essais seulement : impose le multiplicateur et le plafond sans toucher au fichier ; {@code null} les rend. */
    public static void setForTest(Double multiplier, Integer maxGrowths) {
        multiplierForTest = multiplier;
        maxGrowthsForTest = maxGrowths;
    }
}
