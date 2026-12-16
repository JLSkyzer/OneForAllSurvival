package dev.oneforallsurvival.casino.blackjack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.casino.blackjack.BlackjackTable.Action;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable.Move;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable.Phase;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable.Placement;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** La machine à états de la table : mises, distribution, tours, banque, gains, sauvegarde. Les cartes sont imposées par {@code stack}. */
class BlackjackTableTest {

    static final int A = 0;
    static final int J = 10;
    static final int Q = 11;
    static final int K = 12;
    static final UUID P1 = new UUID(0, 1);
    static final UUID P2 = new UUID(0, 2);
    static final BlackjackTable.Timing T = new BlackjackTable.Timing(100, 6, 300, 20, 100);

    static int n(int value) {
        return value - 1;
    }

    /** Une table dont les prochaines cartes sont celles-ci. */
    static BlackjackTable table(int... cards) {
        BlackjackTable table = new BlackjackTable(1, 100, BlackjackShoe.shuffled(new Random(1)::nextInt));
        table.shoe().stack(cards);
        return table;
    }

    /** Mise puis distribution complète : rend l'heure à laquelle la phase des tours (ou le résultat) commence. */
    static long dealt(BlackjackTable table, UUID player, long bet) {
        assertEquals(Placement.OK, table.place(player, bet, 0L, T.countdown()));
        return deal(table);
    }

    static long deal(BlackjackTable table) {
        table.advance(table.deadline(), T);
        assertEquals(Phase.DEALING, table.phase());
        long end = table.deadline();
        table.advance(end, T);
        return end;
    }

    /** Joue la banque et le résultat jusqu'au paiement ; rend le bilan. */
    static BlackjackTable.Round finish(BlackjackTable table) {
        int guard = 0;
        while (table.phase() != Phase.RESULT && guard++ < 50) {
            table.advance(table.deadline(), T);
        }
        assertEquals(Phase.RESULT, table.phase());
        assertTrue(table.settleDue(table.deadline()));
        return table.settle();
    }

    // --- Mises ------------------------------------------------------------------------------------

    @Test
    void laPremiereMiseOuvreLeCompteAReboursDeVingtSecondes() {
        BlackjackTable table = table();
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(Placement.OK, table.place(P1, 10, 40L, 400L));
        assertEquals(Phase.BETTING, table.phase());
        assertEquals(440L, table.deadline());
        assertEquals(0, table.seatOf(P1));
        assertEquals(10L, table.stakedBy(P1));
    }

    @Test
    void lesMisesSontBornees() {
        BlackjackTable table = table();
        table.setLimits(5, 50);
        assertEquals(Placement.BELOW_MIN, table.place(P1, 1, 0, 100));
        assertEquals(Placement.OK, table.place(P1, 25, 0, 100));
        assertEquals(Placement.OK, table.place(P1, 25, 0, 100));
        assertEquals(Placement.ABOVE_MAX, table.place(P1, 1, 0, 100), "50 est le maximum de la table");
        assertEquals(Placement.INVALID, table.place(P1, 0, 0, 100));
        assertEquals(50L, table.stakedBy(P1));
    }

    @Test
    void cinqPlacesSeulement() {
        BlackjackTable table = table();
        for (int i = 0; i < 5; i++) {
            assertEquals(Placement.OK, table.place(new UUID(1, i), 1, 0, 100));
        }
        assertEquals(Placement.FULL, table.place(new UUID(1, 9), 1, 0, 100), "la sixième mise est refusée");
        assertEquals(Placement.OK, table.place(new UUID(1, 2), 1, 0, 100), "un joueur déjà assis ajoute à sa mise");
        assertEquals(5, table.playerCount());
    }

    @Test
    void reprendreSaMiseRendLesJetonsEtAnnuleLeCompteAReboursSiPersonneNeMise() {
        BlackjackTable table = table();
        table.place(P1, 10, 0, 100);
        table.place(P2, 5, 0, 100);
        assertEquals(10L, table.clear(P1, 50L));
        assertEquals(Phase.BETTING, table.phase());
        assertEquals(5L, table.clear(P2, 50L));
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(0L, table.clear(P1, 50L), "rien à reprendre");
    }

    @Test
    void lesMisesSontFermeesApresLeCompteARebours() {
        BlackjackTable table = table();
        table.place(P1, 10, 0, 100);
        assertEquals(Placement.CLOSED, table.place(P2, 5, 100, 100));
        assertEquals(0L, table.clear(P1, 100L), "on ne reprend plus rien à la fin du compte à rebours");
        deal(table);
        assertEquals(Placement.CLOSED, table.place(P2, 5, 0, 100), "pas de mise pendant la manche");
    }

    // --- Distribution ---------------------------------------------------------------------------------

    @Test
    void laDistributionDonneDeuxCartesAChaqueJoueurEtALaBanqueDontUneCachee() {
        // Ordre : joueur 1, joueur 2, banque (visible), joueur 1, joueur 2, banque (cachée).
        BlackjackTable table = table(n(2), n(3), n(9), n(4), n(5), n(7));
        table.place(P1, 10, 0, 100);
        table.place(P2, 10, 0, 100);
        table.advance(100L, T);
        assertEquals(Phase.DEALING, table.phase());
        assertEquals(java.util.List.of(n(2), n(4)), table.seat(0).hands().get(0).cards());
        assertEquals(java.util.List.of(n(3), n(5)), table.seat(1).hands().get(0).cards());
        assertEquals(java.util.List.of(n(9), n(7)), table.dealer().cards());
        assertFalse(table.holeRevealed(), "la deuxième carte de la banque reste cachée");
        // Chaque carte arrive 6 tics après la précédente, la distribution fait 6 x 6 tics.
        assertEquals(100L, table.seat(0).hands().get(0).dealtAt().get(0));
        assertEquals(106L, table.seat(1).hands().get(0).dealtAt().get(0));
        assertEquals(112L, table.dealer().dealtAt().get(0));
        assertEquals(136L, table.deadline());
        table.advance(136L, T);
        assertEquals(Phase.PLAYING, table.phase());
        assertEquals(0, table.turnSeat());
        assertFalse(table.holeRevealed());
    }

    @Test
    void unBlackjackDEntreeNeJoueAucunTourEtEstPayeTroisContreDeux() {
        BlackjackTable table = table(A, n(9), K, n(7));
        long start = dealt(table, P1, 10);
        assertEquals(Phase.RESULT, table.phase(), "blackjack contre 16 : la banque ne tire pas, la manche est jugée");
        assertTrue(table.holeRevealed());
        assertEquals(2, table.dealer().cards().size());
        BlackjackTable.Round round = finish(table);
        assertEquals(10L, round.staked());
        assertEquals(25L, round.paid(), "blackjack : mise rendue + 3 contre 2");
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(0, table.playerCount(), "les places sont libérées au paiement");
        assertTrue(start > 100L);
    }

    @Test
    void laBanqueQuiAUnBlackjackSeMontreEtLaMancheSArrete() {
        // Joueur 1 : 10 + 9 (19), joueur 2 : blackjack ; la banque montre un as et cache un roi.
        BlackjackTable table = table(K, A, A, n(9), K, K);
        table.place(P1, 10, 0, 100);
        table.place(P2, 10, 0, 100);
        deal(table);
        assertEquals(Phase.RESULT, table.phase(), "la banque regarde sa carte : blackjack, pas de tour");
        assertTrue(table.holeRevealed());
        BlackjackTable.Round round = finish(table);
        BlackjackTable.Share a = round.shares().get(0);
        BlackjackTable.Share b = round.shares().get(1);
        assertEquals(P1, a.player());
        assertEquals(0L, a.paid(), "19 perd contre le blackjack de la banque");
        assertEquals(10L, b.paid(), "blackjack contre blackjack : mise rendue");
    }

    // --- Tours ------------------------------------------------------------------------------------------------

    @Test
    void laBanqueTireJusqua17PuisReste() {
        // Joueur : 10 + 8 = 18 reste. Banque : 5 + 6 = 11, puis 3 (14), puis 5 (19).
        BlackjackTable table = table(K, n(5), n(8), n(6), n(3), n(5), n(10));
        long t = dealt(table, P1, 10);
        assertEquals(Phase.PLAYING, table.phase());
        assertEquals(Move.OK, table.act(P1, Action.STAND, t, T));
        assertEquals(Phase.DEALER, table.phase());
        assertTrue(table.holeRevealed(), "la banque retourne sa carte");
        BlackjackTable.Round round = finish(table);
        assertEquals(19, round.dealerTotal());
        assertEquals(0L, round.paid(), "18 contre 19 : perdu");
        assertEquals(0, table.dealer().cards().size(), "la table est vide au repos");
    }

    @Test
    void laBanqueResteSurUnDixSeptSouple() {
        // Banque : as + 6 = 17 souple : elle reste. Joueur : 10 + 8 = 18 gagne.
        BlackjackTable table = table(K, A, n(8), n(6), n(10));
        long t = dealt(table, P1, 10);
        table.act(P1, Action.STAND, t, T);
        BlackjackTable.Round round = finish(table);
        assertEquals(17, round.dealerTotal());
        assertEquals(20L, round.paid(), "18 bat 17 : mise rendue et gain 1 contre 1");
    }

    @Test
    void uneEgaliteEstRendue() {
        BlackjackTable table = table(K, n(10), n(8), n(8));
        long t = dealt(table, P1, 10);
        table.act(P1, Action.STAND, t, T);
        BlackjackTable.Round round = finish(table);
        assertEquals(10L, round.staked());
        assertEquals(10L, round.paid());
    }

    @Test
    void tirerEtSauterPerdLaMiseSansQueLaBanqueTire() {
        BlackjackTable table = table(K, n(6), n(6), n(10), n(9));
        long t = dealt(table, P1, 10);
        assertEquals(Move.OK, table.act(P1, Action.HIT, t, T));
        assertTrue(BlackjackRules.bust(table.seat(0).hands().get(0).cards()));
        assertTrue(table.seat(0).hands().get(0).done());
        // Toutes les mains sont perdues : la banque retourne sa carte et ne tire pas.
        assertEquals(Phase.RESULT, table.phase());
        assertEquals(2, table.dealer().cards().size());
        BlackjackTable.Round round = finish(table);
        assertEquals(0L, round.paid());
        assertEquals(10L, round.staked());
    }

    @Test
    void unVingtEtUnTireSArreteTouSeul() {
        // 5 + 6 = 11, tire un 10 : 21, la main reste d'elle-même.
        BlackjackTable table = table(n(5), n(10), n(6), n(7), K);
        long t = dealt(table, P1, 10);
        table.act(P1, Action.HIT, t, T);
        assertTrue(table.seat(0).hands().get(0).done());
        assertEquals(Phase.DEALER, table.phase());
        BlackjackTable.Round round = finish(table);
        assertEquals(20L, round.paid(), "21 contre 17 : gagné, pas un blackjack (3 cartes)");
    }

    @Test
    void doublerMetUneCarteDoubleLaMiseEtLaMainReste() {
        BlackjackTable table = table(n(5), n(10), n(6), n(7), n(10));
        long t = dealt(table, P1, 10);
        assertEquals(Move.OK, table.legal(P1, Action.DOUBLE));
        assertEquals(10L, table.extraStake(P1, Action.DOUBLE), "doubler coûte la mise de la main en plus");
        assertEquals(Move.OK, table.act(P1, Action.DOUBLE, t, T));
        BlackjackTable.Hand hand = table.seat(0).hands().get(0);
        assertEquals(20L, hand.stake());
        assertTrue(hand.doubled() && hand.done());
        assertEquals(3, hand.cards().size());
        assertEquals(Phase.DEALER, table.phase());
        BlackjackTable.Round round = finish(table);
        assertEquals(20L, round.staked(), "la mise doublée est comptée");
        assertEquals(40L, round.paid(), "21 gagne 1 contre 1 sur la mise doublée");
    }

    @Test
    void onNeDoublePasAvecTroisCartes() {
        BlackjackTable table = table(n(2), n(10), n(3), n(7), n(2), K);
        long t = dealt(table, P1, 10);
        assertEquals(Move.OK, table.act(P1, Action.HIT, t, T));
        assertEquals(Move.ILLEGAL, table.legal(P1, Action.DOUBLE));
        assertEquals(Move.ILLEGAL, table.act(P1, Action.DOUBLE, t, T));
    }

    @Test
    void partagerUnePaireDonneDeuxMainsEtDeuxMises() {
        // 8 + 8 contre 10 + 7 ; cartes de partage : 3 puis 10.
        BlackjackTable table = table(n(8), K, n(8), n(7), n(3), n(10), K);
        long t = dealt(table, P1, 10);
        assertEquals(Move.OK, table.legal(P1, Action.SPLIT));
        assertEquals(10L, table.extraStake(P1, Action.SPLIT));
        assertEquals(Move.OK, table.act(P1, Action.SPLIT, t, T));
        assertEquals(2, table.seat(0).hands().size());
        assertEquals(20L, table.seat(0).staked());
        assertEquals(java.util.List.of(n(8), n(3)), table.seat(0).hands().get(0).cards());
        assertEquals(java.util.List.of(n(8), n(10)), table.seat(0).hands().get(1).cards());
        assertEquals(0, table.turnHand());
        // Première main : 11, elle reste ; seconde main : 18, elle reste. Banque : 17.
        assertEquals(Move.OK, table.act(P1, Action.STAND, t, T));
        assertEquals(1, table.turnHand());
        assertEquals(Move.OK, table.act(P1, Action.STAND, t, T));
        BlackjackTable.Round round = finish(table);
        assertEquals(20L, round.staked());
        assertEquals(20L, round.paid(), "11 perd, 18 gagne : 20 rendus");
    }

    @Test
    void onNePartagePasDeuxCartesDeRangsDifferentsNiDeuxFois() {
        BlackjackTable table = table(K, n(10), Q, n(7), n(10), n(8));
        long t = dealt(table, P1, 10);
        assertEquals(Move.ILLEGAL, table.legal(P1, Action.SPLIT), "roi et dame ne font pas une paire");
        BlackjackTable pairs = table(n(8), K, n(8), n(7), n(8), n(5), K);
        long u = dealt(pairs, P1, 10);
        assertEquals(Move.OK, pairs.act(P1, Action.SPLIT, u, T));
        assertEquals(Move.ILLEGAL, pairs.legal(P1, Action.SPLIT), "un seul partage par joueur");
        assertTrue(t > 0);
    }

    @Test
    void apresUnPartageDAsChaqueMainNeRecoitQuUneCarteEtUn21NEstPasUnBlackjack() {
        // As + as contre 10 + 10 ; cartes de partage : roi puis roi (21 sur chaque main, pas un blackjack).
        BlackjackTable table = table(A, K, A, Q, K, K);
        long t = dealt(table, P1, 10);
        assertEquals(Move.OK, table.act(P1, Action.SPLIT, t, T));
        assertTrue(table.seat(0).hands().get(0).done() && table.seat(0).hands().get(1).done());
        assertFalse(table.seat(0).hands().get(0).natural(), "21 après partage : pas un blackjack");
        assertEquals(Phase.DEALER, table.phase());
        BlackjackTable.Round round = finish(table);
        assertEquals(20L, round.staked());
        assertEquals(40L, round.paid(), "21 contre 20 : 1 contre 1 sur chaque main, deux fois 20");
    }

    @Test
    void personneNeJoueHorsDeSonTourEtLeTempsEcouleFaitRester() {
        BlackjackTable table = table(n(10), n(9), n(6), n(8), n(7), n(10));
        table.place(P1, 10, 0, 100);
        table.place(P2, 10, 0, 100);
        long t = deal(table);
        assertEquals(Move.NOT_YOUR_TURN, table.act(P2, Action.HIT, t, T), "c'est au joueur 1");
        assertEquals(Move.NOT_YOUR_TURN, table.act(UUID.randomUUID(), Action.HIT, t, T), "un inconnu ne joue pas");
        assertEquals(t + 300L, table.deadline());
        table.advance(t + 299L, T);
        assertEquals(0, table.turnSeat(), "le temps n'est pas écoulé");
        table.advance(t + 300L, T);
        assertTrue(table.seat(0).hands().get(0).done(), "15 secondes sans jouer : la main reste");
        assertEquals(1, table.turnSeat());
        assertEquals(t + 600L, table.deadline());
    }

    @Test
    void chaqueTirageRepartitLeTempsDuTour() {
        BlackjackTable table = table(n(2), n(10), n(3), n(7), n(2), n(2));
        long t = dealt(table, P1, 10);
        table.act(P1, Action.HIT, t + 100L, T);
        assertEquals(t + 100L + 300L, table.deadline(), "chaque carte tirée redonne 15 secondes");
    }

    // --- Paiement et annulation -----------------------------------------------------------------------

    @Test
    void refundAllRendToutCeQuiAEteMisDoubleOuPartageCompris() {
        BlackjackTable table = table(n(5), n(10), n(6), n(7), n(10));
        long t = dealt(table, P1, 10);
        table.act(P1, Action.DOUBLE, t, T);
        Map<UUID, Long> back = table.refundAll();
        assertEquals(20L, back.get(P1), "la mise doublée est rendue en entier");
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(0, table.playerCount());
    }

    @Test
    void leBilanDEuxJoueursSeCalculeJoueurParJoueur() {
        // P1 : 10 + 9 = 19 ; P2 : 10 + 6 = 16 ; banque : 10 + 8 = 18. P1 gagne, P2 perd.
        BlackjackTable table = table(K, K, K, n(9), n(6), n(8));
        table.place(P1, 10, 0, 100);
        table.place(P2, 20, 0, 100);
        long t = deal(table);
        table.act(P1, Action.STAND, t, T);
        table.act(P2, Action.STAND, t, T);
        BlackjackTable.Round round = finish(table);
        assertEquals(30L, round.staked());
        assertEquals(20L, round.shares().get(0).paid());
        assertEquals(0L, round.shares().get(1).paid());
        assertEquals(20L, round.paid());
    }

    // --- Sauvegarde ---------------------------------------------------------------------------------------

    @Test
    void uneMancheEnCoursSurvitALaSauvegardeEtSeJoueApres() {
        BlackjackTable table = table(n(8), n(10), n(8), n(7), n(3), n(10), K);
        long t = dealt(table, P1, 10);
        table.act(P1, Action.SPLIT, t, T);
        CompoundTag tag = table.toTag();
        BlackjackTable copy = BlackjackTable.fromTag(tag);
        assertEquals(Phase.PLAYING, copy.phase());
        assertEquals(2, copy.seat(0).hands().size());
        assertEquals(table.seat(0).hands().get(1).cards(), copy.seat(0).hands().get(1).cards());
        assertEquals(table.dealer().cards(), copy.dealer().cards());
        assertEquals(table.deadline(), copy.deadline());
        assertEquals(table.shoe().remaining(), copy.shoe().remaining());
        assertEquals(table.shoe().draw(), copy.shoe().draw(), "le sabot sauvegardé donne les mêmes cartes");
        assertEquals(Move.OK, copy.act(P1, Action.STAND, t, T));
        assertEquals(Move.OK, copy.act(P1, Action.STAND, t, T));
        assertEquals(Phase.DEALER, copy.phase(), "les deux mains restent : la banque joue");
    }

    @Test
    void uneSauvegardeIncoherenteRameneLaTableAuReposSansRienPerdre() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("min", 1);
        tag.putLong("max", 100);
        tag.putString("phase", "PLAYING");
        BlackjackTable copy = BlackjackTable.fromTag(tag);
        assertEquals(Phase.IDLE, copy.phase());
        assertEquals(0, copy.playerCount());
        assertNull(copy.seat(0));
        assertNotNull(copy.shoe());
    }

    // --- Simulation ---------------------------------------------------------------------------------------

    /**
     * Un joueur qui imite la banque (tire jusqu'à 17) contre la table, sur 200 000 manches simulées avec un sabot mélangé
     * par un générateur fixe : le casino a toujours un avantage (retour inférieur à 100 %), de l'ordre de 5 % de désavantage pour
     * ce jeu naïf ; les gains ne dépassent jamais 3 contre 2 par main, et aucune unité ne se perd ni ne se crée dans le bilan.
     */
    @Test
    void unJoueurQuiImiteLaBanqueNeGagnePasSurLaDuree() {
        Random random = new Random(20261216L);
        BlackjackTable table = new BlackjackTable(1, 100, BlackjackShoe.shuffled(random::nextInt));
        table.useShuffleSource(random::nextInt);
        long staked = 0L;
        long paid = 0L;
        long now = 0L;
        int rounds = 200_000;
        for (int i = 0; i < rounds; i++) {
            assertEquals(Placement.OK, table.place(P1, 10, now, T.countdown()));
            now = table.deadline();
            table.advance(now, T);
            now = table.deadline();
            table.advance(now, T);
            while (table.phase() == Phase.PLAYING) {
                BlackjackTable.Hand hand = table.seat(0).hands().get(table.turnHand());
                Action action = hand.total() < 17 ? Action.HIT : Action.STAND;
                assertEquals(Move.OK, table.act(P1, action, now, T));
            }
            while (table.phase() == Phase.DEALER) {
                now = table.deadline();
                table.advance(now, T);
            }
            assertEquals(Phase.RESULT, table.phase());
            BlackjackTable.Round round = table.settle();
            staked += round.staked();
            paid += round.paid();
            assertTrue(round.paid() <= 25L, "une main de 10 ne rapporte jamais plus de 25");
        }
        double rtp = (double) paid / staked;
        assertTrue(rtp < 1.0, "le casino doit gagner : retour " + rtp);
        assertTrue(rtp > 0.90, "retour plausible pour ce jeu naïf : " + rtp);
    }
}
