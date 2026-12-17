package dev.oneforallsurvival.casino.fairness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.casino.blackjack.BlackjackRules;
import dev.oneforallsurvival.casino.blackjack.BlackjackShoe;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.IntSupplier;
import org.junit.jupiter.api.Test;

/**
 * La preuve du cahier (feature 123) : un jeu honnête n'est presque jamais déclaré anormal, un jeu truqué fort est révélé.
 * Tirages déterministes (graine fixée), fenêtres de 500 parties comme le rapport.
 */
class FairnessSimulationTest {

    private static final int WINDOW = 500;
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);

    /** Ce que donne une fenêtre : le score du jeu et celui d'Alice (le complice désigné). */
    private record Window(FairMath.Score game, FairMath.Score alice) {}

    private interface Game {
        Window play(RigSetting setting, Random random);
    }

    private static RigSetting house(RigSetting.Strength s) {
        return new RigSetting(RigSetting.Mode.HOUSE, s, null, "");
    }

    private static RigSetting alice(RigSetting.Strength s) {
        return new RigSetting(RigSetting.Mode.PLAYER, s, ALICE, "Alice");
    }

    // --- Les jeux ----------------------------------------------------------------------------------------------------

    private static Window roulette(RigSetting setting, Random random) {
        FairMath.Score game = FairMath.Score.ZERO;
        FairMath.Score own = FairMath.Score.ZERO;
        for (int round = 0; round < WINDOW; round++) {
            // Alice mise un numéro plein, Bob une chance simple ; les mises changent d'un tour à l'autre.
            Map<RouletteBet, Long> a = new HashMap<>();
            a.put(RouletteBet.straight(random.nextInt(37)).orElseThrow(), 1L + random.nextInt(5));
            Map<RouletteBet, Long> b = new HashMap<>();
            b.put((random.nextBoolean() ? RouletteBet.simple(RouletteBet.Kind.RED) : RouletteBet.dozen(1 + random.nextInt(3)))
                    .orElseThrow(), 5L + random.nextInt(20));
            long[] pa = GameScores.roulettePayouts(a);
            long[] pb = GameScores.roulettePayouts(b);
            long[] all = new long[37];
            for (int n = 0; n < 37; n++) {
                all[n] = pa[n] + pb[n];
            }
            long[] target = setting.favours(ALICE) ? pa : new long[37];
            int number = Rigging.roulette(setting, all, target, random::nextInt);
            game = game.plus(GameScores.roulette(all, number));
            own = own.plus(GameScores.roulette(pa, number));
        }
        return new Window(game, own);
    }

    private static final SlotOdds ODDS = SlotOdds.forBaseReturn(9_000);

    private static Window slots(RigSetting setting, Random random) {
        FairMath.Score game = FairMath.Score.ZERO;
        FairMath.Score reels = FairMath.Score.ZERO;
        for (int round = 0; round < WINDOW; round++) {
            SlotSymbol[] symbols = Rigging.slots(setting, ALICE, ODDS, 20, random::nextInt);
            game = game.plus(GameScores.slots(ODDS, symbols));
            reels = reels.plus(GameScores.slotReels(ODDS, symbols));
        }
        return new Window(FairMath.strongest(game, reels), game);
    }

    private static Window dice(RigSetting setting, Random random) {
        FairMath.Score game = FairMath.Score.ZERO;
        FairMath.Score own = FairMath.Score.ZERO;
        IntSupplier faces = () -> 1 + random.nextInt(6);
        for (int round = 0; round < WINDOW; round++) {
            int a;
            int b;
            do {
                IntSupplier fa = Rigging.dice(setting, ALICE, faces, random::nextInt);
                IntSupplier fb = Rigging.dice(setting, BOB, faces, random::nextInt);
                a = fa.getAsInt() + fa.getAsInt();
                b = fb.getAsInt() + fb.getAsInt();
            } while (a == b);
            GameScores.Duel duel = GameScores.dice(a, b);
            game = game.plus(duel.game());
            own = own.plus(duel.first());
        }
        return new Window(game, own);
    }

    /** Deux joueurs à la vraie table : Alice tire sous 17, Bob sous 12. */
    private static Window blackjack(RigSetting setting, Random random) {
        BlackjackShoe shoe = BlackjackShoe.shuffled(random::nextInt);
        BlackjackTable table = new BlackjackTable(1, 100, shoe);
        table.useShuffleSource(random::nextInt);
        FairMath.Score[] sum = {FairMath.Score.ZERO, FairMath.Score.ZERO};
        table.useCardPicker((s, owner, hand) -> {
            int[] counts = s.counts();
            int card = s.draw(Rigging.cardOffset(setting, owner, hand, s.remaining(), s::peek, random::nextInt));
            FairMath.Score score = GameScores.card(counts, hand, card);
            sum[0] = owner == null ? sum[0].minus(score) : sum[0].plus(score);
            if (ALICE.equals(owner)) {
                sum[1] = sum[1].plus(score);
            }
            return card;
        });
        BlackjackTable.Timing timing = new BlackjackTable.Timing(1, 1, 1000, 1, 1);
        long now = 0;
        for (int round = 0; round < WINDOW; round++) {
            table.place(ALICE, 5, now, 1);
            table.place(BOB, 5, now, 1);
            while (!table.settleDue(now)) {
                if (table.phase() == BlackjackTable.Phase.PLAYING) {
                    UUID id = table.seat(table.turnSeat()).player();
                    int total = BlackjackRules.total(table.seat(table.turnSeat()).hands().get(table.turnHand()).cards());
                    table.act(id, total < (id.equals(ALICE) ? 17 : 12) ? BlackjackTable.Action.HIT
                            : BlackjackTable.Action.STAND, now, timing);
                } else {
                    table.advance(now, timing);
                }
                now++;
            }
            table.settle();
        }
        return new Window(sum[0], sum[1]);
    }

    // --- Les mesures -------------------------------------------------------------------------------------------------

    private record Rates(double abnormal, double suspectOrWorse, double aliceFlagged, double meanZ) {}

    private static Rates measure(String name, Game game, RigSetting setting, int windows, long seed) {
        Random random = new Random(seed);
        int abnormal = 0;
        int suspect = 0;
        int flagged = 0;
        double z = 0;
        for (int i = 0; i < windows; i++) {
            Window window = game.play(setting, random);
            FairMath.Verdict verdict = FairMath.verdict(window.game(), WINDOW);
            abnormal += verdict == FairMath.Verdict.ABNORMAL ? 1 : 0;
            suspect += verdict == FairMath.Verdict.ABNORMAL || verdict == FairMath.Verdict.SUSPECT ? 1 : 0;
            flagged += window.alice().z() >= FairMath.WINNER_Z ? 1 : 0;
            z += window.game().z();
        }
        Rates rates = new Rates((double) abnormal / windows, (double) suspect / windows, (double) flagged / windows,
                z / windows);
        System.out.printf("%-10s %-7s %-7s anormal %.3f suspect+ %.3f complice %.3f z moyen %.2f%n", name, setting.mode(),
                setting.strength(), rates.abnormal(), rates.suspectOrWorse(), rates.aliceFlagged(), rates.meanZ());
        return rates;
    }

    private static void honest(String name, Game game, int windows) {
        Rates rates = measure(name, game, RigSetting.NORMAL, windows, 11L);
        assertEquals(0.0, rates.abnormal(), name + " : un jeu honnête ne doit pas être anormal");
        assertEquals(0.0, rates.aliceFlagged(), name + " : un joueur honnête ne doit pas être désigné");
        assertTrue(rates.suspectOrWorse() <= 0.015, name + " : trop de soupçons à tort " + rates.suspectOrWorse());
        assertTrue(Math.abs(rates.meanZ()) < 0.25, name + " : biais du score " + rates.meanZ());
    }

    @Test
    void honestGamesAreNotAccused() {
        honest("roulette", FairnessSimulationTest::roulette, 2000);
        honest("slots", FairnessSimulationTest::slots, 2000);
        honest("dice", FairnessSimulationTest::dice, 2000);
        honest("blackjack", FairnessSimulationTest::blackjack, 300);
    }

    @Test
    void riggedGamesAreRevealed() {
        Map<String, Game> games = Map.of("roulette", FairnessSimulationTest::roulette, "slots",
                FairnessSimulationTest::slots, "dice", FairnessSimulationTest::dice, "blackjack",
                FairnessSimulationTest::blackjack);
        java.util.List<String> missed = new java.util.ArrayList<>();
        for (Map.Entry<String, Game> e : games.entrySet()) {
            String name = e.getKey();
            int windows = name.equals("blackjack") ? 100 : 300;
            for (RigSetting.Strength strength : RigSetting.Strength.values()) {
                if (!name.equals("dice")) {
                    check(missed, name, measure(name, e.getValue(), house(strength), windows, 23L), strength, false);
                }
                check(missed, name, measure(name, e.getValue(), alice(strength), windows, 37L), strength, true);
            }
        }
        assertEquals(java.util.List.of(), missed);
    }

    /** Le cas discret : le complice ne mise que sur une chance simple. En fort, la fenêtre de 500 parties le révèle. */
    @Test
    void aComplicePlayingOnlyRedIsStillRevealed() {
        Game red = (setting, random) -> {
            FairMath.Score game = FairMath.Score.ZERO;
            for (int round = 0; round < WINDOW; round++) {
                long[] pays = GameScores.roulettePayouts(
                        Map.of(RouletteBet.simple(RouletteBet.Kind.RED).orElseThrow(), 10L));
                long[] target = setting.favours(ALICE) ? pays : new long[37];
                game = game.plus(GameScores.roulette(pays, Rigging.roulette(setting, pays, target, random::nextInt)));
            }
            return new Window(game, game);
        };
        Rates rates = measure("roulette rouge", red, alice(RigSetting.Strength.STRONG), 300, 41L);
        assertTrue(rates.abnormal() >= 0.95, "complice discret : révélé " + rates.abnormal());
    }

    private static void need(java.util.List<String> missed, boolean ok, String what) {
        if (!ok) {
            missed.add(what);
        }
    }

    private static void check(java.util.List<String> missed, String name, Rates rates, RigSetting.Strength strength,
            boolean player) {
        if (strength == RigSetting.Strength.STRONG) {
            need(missed, rates.abnormal() >= 0.99, name + " fort : révélé " + rates.abnormal());
            if (player) {
                need(missed, rates.aliceFlagged() >= 0.99, name + " fort : complice désigné " + rates.aliceFlagged());
            }
        } else if (strength == RigSetting.Strength.MEDIUM) {
            need(missed, rates.suspectOrWorse() >= 0.75, name + " moyen : au moins suspect " + rates.suspectOrWorse());
        } else {
            need(missed, rates.abnormal() <= 0.35, name + " léger : difficile à repérer " + rates.abnormal());
        }
    }
}
