package dev.oneforallsurvival.casino;

import net.minecraftforge.common.ForgeConfigSpec;

/** Réglages du casino. Fichier SERVER ({@code oneforallsurvival-casino.toml}). Valeurs par défaut tant que le fichier n'est pas chargé. */
public final class CasinoConfig {

    static final long DEFAULT_CHIP_PRICE = 10L;
    static final int DEFAULT_LEDGER_LINES = 500;
    static final int DEFAULT_REMINDER_MINUTES = 10;
    static final int DEFAULT_SHOP_MAX = 500;
    static final int DEFAULT_COUNTDOWN_MIN = 60;
    static final int DEFAULT_COUNTDOWN_MAX = 80;
    static final int DEFAULT_ROULETTE_RESULT = 6;
    static final int DEFAULT_ROULETTE_SPIN = 12;
    static final int DEFAULT_BET_FLOOR = 1;
    static final int DEFAULT_BET_CEILING = 1_000;
    static final int DEFAULT_BET_MIN = 1;
    static final int DEFAULT_BET_MAX = 100;
    static final int DEFAULT_BLACKJACK_TURN = 15;
    static final int DEFAULT_BLACKJACK_RESULT = 5;
    static final double DEFAULT_SLOTS_RETURN = 92.0D;
    static final int DEFAULT_SLOTS_JACKPOT_PERMILLE = 20;
    static final int DEFAULT_SLOTS_SEED = 20;
    static final int DEFAULT_SLOTS_FULL_STAKE = 10;
    static final int DEFAULT_SLOTS_SPIN = 4;
    static final int DEFAULT_SLOTS_RESULT = 2;
    static final int DEFAULT_DICE_ROLL = 60;
    static final int DEFAULT_DICE_OFFER = 120;
    static final int DEFAULT_DICE_TIE = 3;
    static final int DEFAULT_DICE_RESULT = 5;
    static final int DEFAULT_DICE_COMMISSION = 5;
    static final int DEFAULT_DICE_COMMISSION_FLOOR = 0;
    static final int DEFAULT_DICE_COMMISSION_CEILING = 20;

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.LongValue CHIP_PRICE;
    private static final ForgeConfigSpec.IntValue LEDGER_LINES;
    private static final ForgeConfigSpec.IntValue REMINDER_MINUTES;
    private static final ForgeConfigSpec.IntValue SHOP_MAX;
    private static final ForgeConfigSpec.IntValue ROULETTE_COUNTDOWN_MIN;
    private static final ForgeConfigSpec.IntValue ROULETTE_COUNTDOWN_MAX;
    private static final ForgeConfigSpec.IntValue ROULETTE_SPIN;
    private static final ForgeConfigSpec.IntValue ROULETTE_RESULT;
    private static final ForgeConfigSpec.IntValue BET_FLOOR;
    private static final ForgeConfigSpec.IntValue BET_CEILING;
    private static final ForgeConfigSpec.IntValue BET_MIN;
    private static final ForgeConfigSpec.IntValue BET_MAX;
    private static final ForgeConfigSpec.IntValue BLACKJACK_COUNTDOWN_MIN;
    private static final ForgeConfigSpec.IntValue BLACKJACK_COUNTDOWN_MAX;
    private static final ForgeConfigSpec.IntValue BLACKJACK_TURN;
    private static final ForgeConfigSpec.IntValue BLACKJACK_RESULT;
    private static final ForgeConfigSpec.DoubleValue SLOTS_RETURN;
    private static final ForgeConfigSpec.IntValue SLOTS_JACKPOT_PERMILLE;
    private static final ForgeConfigSpec.IntValue SLOTS_SEED;
    private static final ForgeConfigSpec.IntValue SLOTS_FULL_STAKE;
    private static final ForgeConfigSpec.IntValue SLOTS_SPIN;
    private static final ForgeConfigSpec.IntValue SLOTS_RESULT;
    private static final ForgeConfigSpec.IntValue DICE_ROLL;
    private static final ForgeConfigSpec.IntValue DICE_OFFER;
    private static final ForgeConfigSpec.IntValue DICE_TIE;
    private static final ForgeConfigSpec.IntValue DICE_RESULT;
    private static final ForgeConfigSpec.IntValue DICE_COMMISSION;
    private static final ForgeConfigSpec.IntValue DICE_COMMISSION_FLOOR;
    private static final ForgeConfigSpec.IntValue DICE_COMMISSION_CEILING;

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
        ROULETTE_COUNTDOWN_MIN = builder.comment("La roulette part seule quand une mise existe : secondes au moins entre la "
                + "première mise et le lancer (le délai est tiré au hasard entre les deux bornes).")
                .defineInRange("countdownMinSeconds", DEFAULT_COUNTDOWN_MIN, 5, 600);
        ROULETTE_COUNTDOWN_MAX = builder.comment("Secondes au plus entre la première mise et le lancer.")
                .defineInRange("countdownMaxSeconds", DEFAULT_COUNTDOWN_MAX, 5, 600);
        ROULETTE_SPIN = builder.comment("Secondes du lancer de la roue et de la bille (l'animation), après la fermeture des mises.")
                .defineInRange("spinSeconds", DEFAULT_ROULETTE_SPIN, 4, 30);
        ROULETTE_RESULT = builder.comment("Secondes pendant lesquelles le résultat s'affiche, une fois la bille posée, "
                + "avant le paiement des gains.")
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
        BLACKJACK_COUNTDOWN_MIN = builder.comment("La table distribue seule quand une mise existe : secondes au moins entre "
                + "la première mise et la distribution (le délai est tiré au hasard entre les deux bornes).")
                .defineInRange("countdownMinSeconds", DEFAULT_COUNTDOWN_MIN, 5, 600);
        BLACKJACK_COUNTDOWN_MAX = builder.comment("Secondes au plus entre la première mise et la distribution.")
                .defineInRange("countdownMaxSeconds", DEFAULT_COUNTDOWN_MAX, 5, 600);
        BLACKJACK_TURN = builder.comment("Secondes dont un joueur dispose pour jouer sa main ; passé ce délai, il reste.")
                .defineInRange("turnSeconds", DEFAULT_BLACKJACK_TURN, 3, 300);
        BLACKJACK_RESULT = builder.comment("Secondes pendant lesquelles le résultat d'une manche s'affiche avant le paiement.")
                .defineInRange("resultSeconds", DEFAULT_BLACKJACK_RESULT, 0, 120);
        builder.pop();
        builder.push("slots");
        SLOTS_RETURN = builder.comment("Taux de retour moyen des machines à sous, jackpot compris, en pourcentage de la mise "
                + "(92 = la machine rend 92 jetons pour 100 misés, sur la durée). Le serveur règle le poids du symbole vide "
                + "pour l'atteindre au plus près.")
                .defineInRange("returnPercent", DEFAULT_SLOTS_RETURN, 50.0D, 98.0D);
        SLOTS_JACKPOT_PERMILLE = builder.comment("Part de chaque mise qui alimente le jackpot de la machine, en pour mille "
                + "(20 = 2 %). Elle fait partie du taux de retour.")
                .defineInRange("jackpotPermille", DEFAULT_SLOTS_JACKPOT_PERMILLE, 0, 100);
        SLOTS_SEED = builder.comment("Montant de départ du jackpot, en jetons : une machine neuve en part, et un jackpot gagné "
                + "repart d'au moins ce montant. Offert par la maison, hors du taux de retour.")
                .defineInRange("jackpotSeed", DEFAULT_SLOTS_SEED, 0, 1_000_000);
        SLOTS_FULL_STAKE = builder.comment("Mise (en jetons) qui gagne la cagnotte entière avec les trois diamants ; une mise plus "
                + "petite en gagne la part proportionnelle, ce qui garde le même taux de retour pour toutes les mises.")
                .defineInRange("jackpotFullStake", DEFAULT_SLOTS_FULL_STAKE, 1, 100_000);
        SLOTS_SPIN = builder.comment("Secondes de rotation des rouleaux, du levier à l'arrêt du dernier.")
                .defineInRange("spinSeconds", DEFAULT_SLOTS_SPIN, 1, 60);
        SLOTS_RESULT = builder.comment("Secondes pendant lesquelles le résultat reste affiché avant le paiement.")
                .defineInRange("resultSeconds", DEFAULT_SLOTS_RESULT, 0, 60);
        builder.push("dice");
        DICE_ROLL = builder.comment("Secondes dont chaque joueur dispose pour lancer ses dés une fois le duel accepté ; "
                + "passé ce délai, celui qui n'a pas lancé perd (si personne n'a lancé, les mises sont rendues).")
                .defineInRange("rollSeconds", DEFAULT_DICE_ROLL, 5, 600);
        DICE_OFFER = builder.comment("Secondes pendant lesquelles une mise sans adversaire reste sur la table avant d'être rendue.")
                .defineInRange("offerSeconds", DEFAULT_DICE_OFFER, 10, 3_600);
        DICE_TIE = builder.comment("Secondes d'affichage d'une égalité avant que les deux joueurs relancent.")
                .defineInRange("tieSeconds", DEFAULT_DICE_TIE, 2, 60);
        DICE_RESULT = builder.comment("Secondes pendant lesquelles le résultat d'un duel s'affiche avant le paiement "
                + "(au moins le temps que roulent les dés).")
                .defineInRange("resultSeconds", DEFAULT_DICE_RESULT, 2, 120);
        DICE_COMMISSION = builder.comment("Commission du casino sur le pot d'une table neuve, en pour cent (5 = 5 %).")
                .defineInRange("defaultCommissionPercent", DEFAULT_DICE_COMMISSION, 0, 100);
        DICE_COMMISSION_FLOOR = builder.comment("Borne de l'équipe : la commission qu'un gérant règle ne peut pas être plus basse (pour cent).")
                .defineInRange("commissionFloorPercent", DEFAULT_DICE_COMMISSION_FLOOR, 0, 100);
        DICE_COMMISSION_CEILING = builder.comment("Borne de l'équipe : la commission qu'un gérant règle ne peut pas être plus haute (pour cent).")
                .defineInRange("commissionCeilingPercent", DEFAULT_DICE_COMMISSION_CEILING, 0, 100);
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

    private static int seconds(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    /** Borne basse en secondes du délai avant le lancer d'une roulette. */
    public static int rouletteCountdownMinSeconds() {
        return seconds(ROULETTE_COUNTDOWN_MIN, DEFAULT_COUNTDOWN_MIN);
    }

    /** Borne haute, jamais sous la borne basse. */
    public static int rouletteCountdownMaxSeconds() {
        return Math.max(rouletteCountdownMinSeconds(), seconds(ROULETTE_COUNTDOWN_MAX, DEFAULT_COUNTDOWN_MAX));
    }

    /** Secondes du lancer de la roue (l'animation). */
    public static int rouletteSpinSeconds() {
        try {
            return ROULETTE_SPIN.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ROULETTE_SPIN;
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

    /** Borne basse en secondes du délai avant la distribution d'une table de blackjack. */
    public static int blackjackCountdownMinSeconds() {
        return seconds(BLACKJACK_COUNTDOWN_MIN, DEFAULT_COUNTDOWN_MIN);
    }

    /** Borne haute, jamais sous la borne basse. */
    public static int blackjackCountdownMaxSeconds() {
        return Math.max(blackjackCountdownMinSeconds(), seconds(BLACKJACK_COUNTDOWN_MAX, DEFAULT_COUNTDOWN_MAX));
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

    /** Taux de retour visé de la machine à sous, jackpot compris, en dix-millièmes de la mise (9 200 = 92 %). */
    public static long slotsReturnTenThousandths() {
        double percent;
        try {
            percent = SLOTS_RETURN.get();
        } catch (IllegalStateException e) {
            percent = DEFAULT_SLOTS_RETURN;
        }
        return Math.round(percent * 100.0D);
    }

    /** Part de chaque mise qui nourrit le jackpot, en pour mille. */
    public static int slotsJackpotPermille() {
        try {
            return SLOTS_JACKPOT_PERMILLE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLOTS_JACKPOT_PERMILLE;
        }
    }

    /** Montant de départ du jackpot, en jetons. */
    public static long slotsJackpotSeed() {
        try {
            return SLOTS_SEED.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLOTS_SEED;
        }
    }

    /** Mise qui gagne la cagnotte entière, en jetons. */
    public static long slotsJackpotFullStake() {
        try {
            return SLOTS_FULL_STAKE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLOTS_FULL_STAKE;
        }
    }

    public static int slotsSpinSeconds() {
        try {
            return SLOTS_SPIN.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLOTS_SPIN;
        }
    }

    public static int slotsResultSeconds() {
        try {
            return SLOTS_RESULT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_SLOTS_RESULT;
        }
    }
    /** Secondes dont chaque joueur dispose pour lancer ses dés au duel de dés. */
    public static int diceRollSeconds() {
        try {
            return DICE_ROLL.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DICE_ROLL;
        }
    }

    /** Secondes pendant lesquelles une mise sans adversaire reste sur la table de dés. */
    public static int diceOfferSeconds() {
        try {
            return DICE_OFFER.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DICE_OFFER;
        }
    }

    /** Secondes d'affichage d'une égalité aux dés. */
    public static int diceTieSeconds() {
        try {
            return DICE_TIE.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DICE_TIE;
        }
    }

    /** Secondes d'affichage du résultat d'un duel avant le paiement. */
    public static int diceResultSeconds() {
        try {
            return DICE_RESULT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DICE_RESULT;
        }
    }

    /** Les bornes de l'équipe pour la commission, en pour cent : [plancher, plafond], le plafond jamais sous le plancher. */
    public static int diceCommissionFloor() {
        try {
            return DICE_COMMISSION_FLOOR.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DICE_COMMISSION_FLOOR;
        }
    }

    public static int diceCommissionCeiling() {
        int ceiling;
        try {
            ceiling = DICE_COMMISSION_CEILING.get();
        } catch (IllegalStateException e) {
            ceiling = DEFAULT_DICE_COMMISSION_CEILING;
        }
        return Math.max(ceiling, diceCommissionFloor());
    }

    /** La commission d'une table de dés neuve, ramenée dans les bornes de l'équipe. */
    public static int defaultDiceCommission() {
        int value;
        try {
            value = DICE_COMMISSION.get();
        } catch (IllegalStateException e) {
            value = DEFAULT_DICE_COMMISSION;
        }
        return Math.max(diceCommissionFloor(), Math.min(value, diceCommissionCeiling()));
    }
}
