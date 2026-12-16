package dev.oneforallsurvival.casino;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du casino. Fichier SERVER ({@code oneforallsurvival-casino.toml}). Valeurs par défaut tant que le fichier n'est pas chargé. */
public final class CasinoConfig {

    static final long DEFAULT_CHIP_PRICE = 10L;
    static final int DEFAULT_LEDGER_LINES = 500;
    static final int DEFAULT_REMINDER_MINUTES = 10;
    static final int DEFAULT_SHOP_MAX = 500;
    static final int DEFAULT_ROULETTE_COUNTDOWN = 30;
    static final int DEFAULT_ROULETTE_RESULT = 6;
    static final int DEFAULT_BET_FLOOR = 1;
    static final int DEFAULT_BET_CEILING = 1_000;
    static final int DEFAULT_BET_MIN = 1;
    static final int DEFAULT_BET_MAX = 100;
    static final int DEFAULT_BLACKJACK_COUNTDOWN = 20;
    static final int DEFAULT_BLACKJACK_TURN = 15;
    static final int DEFAULT_BLACKJACK_RESULT = 5;

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.LongValue CHIP_PRICE;
    private static final ForgeConfigSpec.IntValue LEDGER_LINES;
    private static final ForgeConfigSpec.IntValue REMINDER_MINUTES;
    private static final ForgeConfigSpec.IntValue SHOP_MAX;
    private static final ForgeConfigSpec.IntValue ROULETTE_COUNTDOWN;
    private static final ForgeConfigSpec.IntValue ROULETTE_RESULT;
    private static final ForgeConfigSpec.IntValue BET_FLOOR;
    private static final ForgeConfigSpec.IntValue BET_CEILING;
    private static final ForgeConfigSpec.IntValue BET_MIN;
    private static final ForgeConfigSpec.IntValue BET_MAX;
    private static final ForgeConfigSpec.IntValue BLACKJACK_COUNTDOWN;
    private static final ForgeConfigSpec.IntValue BLACKJACK_TURN;
    private static final ForgeConfigSpec.IntValue BLACKJACK_RESULT;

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
        builder.push("roulette");
        ROULETTE_COUNTDOWN = builder.comment("Secondes entre la première mise d'une table de roulette et le lancer.")
                .defineInRange("countdownSeconds", DEFAULT_ROULETTE_COUNTDOWN, 5, 600);
        ROULETTE_RESULT = builder.comment("Secondes pendant lesquelles le résultat s'affiche avant le paiement des gains "
                + "(le lot de l'animation de la bille y met la durée du lancer).")
                .defineInRange("resultSeconds", DEFAULT_ROULETTE_RESULT, 0, 120);
        BET_FLOOR = builder.comment("Borne de l'équipe : la mise minimale qu'un gérant règle ne peut pas être plus basse (unités de jeton).")
                .defineInRange("betFloor", DEFAULT_BET_FLOOR, 1, 100_000);
        BET_CEILING = builder.comment("Borne de l'équipe : la mise maximale qu'un gérant règle ne peut pas être plus haute (unités de jeton).")
                .defineInRange("betCeiling", DEFAULT_BET_CEILING, 1, 1_000_000);
        BET_MIN = builder.comment("Mise minimale d'une table neuve, par case (unités de jeton).")
                .defineInRange("defaultMinBet", DEFAULT_BET_MIN, 1, 100_000);
        BET_MAX = builder.comment("Mise maximale d'une table neuve, par case et par joueur (unités de jeton).")
                .defineInRange("defaultMaxBet", DEFAULT_BET_MAX, 1, 1_000_000);
        builder.pop();
        builder.push("blackjack");
        BLACKJACK_COUNTDOWN = builder.comment("Secondes entre la première mise d'une table de blackjack et la distribution.")
                .defineInRange("countdownSeconds", DEFAULT_BLACKJACK_COUNTDOWN, 5, 600);
        BLACKJACK_TURN = builder.comment("Secondes dont un joueur dispose pour jouer sa main ; passé ce délai, il reste.")
                .defineInRange("turnSeconds", DEFAULT_BLACKJACK_TURN, 3, 300);
        BLACKJACK_RESULT = builder.comment("Secondes pendant lesquelles le résultat d'une manche s'affiche avant le paiement.")
                .defineInRange("resultSeconds", DEFAULT_BLACKJACK_RESULT, 0, 120);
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

    /** Secondes du compte à rebours d'une table de roulette. */
    public static int rouletteCountdownSeconds() {
        try {
            return ROULETTE_COUNTDOWN.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ROULETTE_COUNTDOWN;
        }
    }

    /** Secondes d'affichage du résultat avant le paiement. */
    public static int rouletteResultSeconds() {
        try {
            return ROULETTE_RESULT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ROULETTE_RESULT;
        }
    }

    /** Les bornes de l'équipe pour les mises : [plancher, plafond], le plafond jamais sous le plancher. */
    public static long betFloor() {
        try {
            return BET_FLOOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BET_FLOOR;
        }
    }

    public static long betCeiling() {
        long ceiling;
        try {
            ceiling = BET_CEILING.get();
        } catch (IllegalStateException e) {
            ceiling = DEFAULT_BET_CEILING;
        }
        return Math.max(ceiling, betFloor());
    }

    /** Les bornes d'une table neuve, ramenées dans celles de l'équipe. */
    public static long defaultMinBet() {
        long value;
        try {
            value = BET_MIN.get();
        } catch (IllegalStateException e) {
            value = DEFAULT_BET_MIN;
        }
        return Math.max(betFloor(), Math.min(value, betCeiling()));
    }

    public static long defaultMaxBet() {
        long value;
        try {
            value = BET_MAX.get();
        } catch (IllegalStateException e) {
            value = DEFAULT_BET_MAX;
        }
        return Math.max(defaultMinBet(), Math.min(value, betCeiling()));
    }

    /** Secondes du compte à rebours des mises d'une table de blackjack. */
    public static int blackjackCountdownSeconds() {
        try {
            return BLACKJACK_COUNTDOWN.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BLACKJACK_COUNTDOWN;
        }
    }

    /** Secondes de réflexion d'un joueur avant que sa main reste d'elle-même. */
    public static int blackjackTurnSeconds() {
        try {
            return BLACKJACK_TURN.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BLACKJACK_TURN;
        }
    }

    /** Secondes d'affichage du résultat d'une manche avant le paiement. */
    public static int blackjackResultSeconds() {
        try {
            return BLACKJACK_RESULT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_BLACKJACK_RESULT;
        }
    }
}
