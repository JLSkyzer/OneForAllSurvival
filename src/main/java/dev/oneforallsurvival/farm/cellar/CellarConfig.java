package dev.oneforallsurvival.farm.cellar;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages de la cave de l'agriculteur (fichier serveur {@code oneforallsurvival-cellar.toml}). */
public final class CellarConfig {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.LongValue AGED_AT;
    private static final ForgeConfigSpec.LongValue OLD_AT;
    private static final ForgeConfigSpec.IntValue DARK_MAX;
    private static final ForgeConfigSpec.IntValue DARK_FACTOR;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("cheese");
        AGED_AT = builder.comment("Âge cumulé (ticks du monde) auquel une meule posée devient affinée (24 000 = un jour du monde).")
                .defineInRange("agedAfterTicks", 24000L, 1L, 100_000_000L);
        OLD_AT = builder.comment("Âge cumulé (ticks du monde) auquel une meule posée devient vieille.")
                .defineInRange("oldAfterTicks", 96000L, 1L, 100_000_000L);
        DARK_MAX = builder.comment("Lumière (bloc ou ciel, brute) au plus de laquelle un endroit compte comme sombre et frais.")
                .defineInRange("darkLightMax", 7, 0, 15);
        DARK_FACTOR = builder.comment("Vitesse de l'affinage dans un endroit sombre et frais (2 = deux fois plus vite).")
                .defineInRange("darkFactor", 2, 1, 10);
        builder.pop();
        SPEC = builder.build();
    }

    private CellarConfig() {}

    public static long agedAfterTicks() {
        return SPEC.isLoaded() ? AGED_AT.get() : 24000L;
    }

    /** Toujours au moins {@link #agedAfterTicks()} + 1 : une meule ne peut pas être vieille avant d'être affinée. */
    public static long oldAfterTicks() {
        long old = SPEC.isLoaded() ? OLD_AT.get() : 96000L;
        return Math.max(old, agedAfterTicks() + 1);
    }

    public static int darkLightMax() {
        return SPEC.isLoaded() ? DARK_MAX.get() : 7;
    }

    public static int darkFactor() {
        return SPEC.isLoaded() ? DARK_FACTOR.get() : 2;
    }
}
