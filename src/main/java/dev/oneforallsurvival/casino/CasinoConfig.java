package dev.oneforallsurvival.casino;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du casino. Fichier SERVER ({@code oneforallsurvival-casino.toml}). Valeurs par défaut tant que le fichier n'est pas chargé. */
public final class CasinoConfig {

    static final long DEFAULT_CHIP_PRICE = 10L;
    static final int DEFAULT_LEDGER_LINES = 500;
    static final int DEFAULT_REMINDER_MINUTES = 10;
    static final int DEFAULT_SHOP_MAX = 500;

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.LongValue CHIP_PRICE;
    private static final ForgeConfigSpec.IntValue LEDGER_LINES;
    private static final ForgeConfigSpec.IntValue REMINDER_MINUTES;
    private static final ForgeConfigSpec.IntValue SHOP_MAX;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("casino");
        CHIP_PRICE = builder.comment("Prix, en cuivres, d'une unité de jeton (le jeton de 1). 10 = une pièce d'argent.")
                .defineInRange("chipPrice", DEFAULT_CHIP_PRICE, 1L, 1_000_000L);
        LEDGER_LINES = builder.comment("Lignes du registre de chaque casino ; les plus anciennes sont effacées d'abord.")
                .defineInRange("ledgerLines", DEFAULT_LEDGER_LINES, 50, 100_000);
        REMINDER_MINUTES = builder.comment("Minutes entre deux rappels groupés de l'alerte de trésorerie d'un casino.")
                .defineInRange("alertReminderMinutes", DEFAULT_REMINDER_MINUTES, 1, 1_440);
        SHOP_MAX = builder.comment("Nombre maximal de jetons d'une valeur dans un même achat ou rachat au PNJ.")
                .defineInRange("shopMaxPerValue", DEFAULT_SHOP_MAX, 1, 2_304);
        builder.pop();
        SPEC = builder.build();
    }

    private CasinoConfig() {}

    /** Prix d'une unité de jeton, en cuivres. */
    public static long chipPrice() {
        try {
            return CHIP_PRICE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CHIP_PRICE;
        }
    }

    public static int ledgerLines() {
        try {
            return LEDGER_LINES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_LEDGER_LINES;
        }
    }

    public static long reminderMillis() {
        try {
            return REMINDER_MINUTES.get() * 60_000L;
        } catch (IllegalStateException e) {
            return DEFAULT_REMINDER_MINUTES * 60_000L;
        }
    }

    public static int shopMaxPerValue() {
        try {
            return SHOP_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SHOP_MAX;
        }
    }
}
