package dev.oneforallsurvival.casino.blackjack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * L'état d'une table de blackjack (cahier du casino, feature 118), sans le monde : les places, les mains, le sabot, la banque et
 * la machine à états de la manche, avec le calcul des gains (JUnit). Les montants sont en unités de jeton. Le temps est en
 * tics, donné par l'appelant. Fil du serveur seulement. Les jetons eux-mêmes (retrait, paiement) sont l'affaire de
 * {@link BlackjackTables} : ici on ne fait que compter.
 *
 * <p>Cycle : {@code IDLE} (aucune mise) → {@code BETTING} (la première mise ouvre le compte à rebours) → {@code DEALING} (les
 * cartes arrivent une à une) → {@code PLAYING} (chaque main à son tour : tirer, rester, doubler, partager ; temps limité) →
 * {@code DEALER} (la banque retourne sa carte et tire jusqu'à 17) → {@code RESULT} (les mains sont jugées, le paiement suit à la
 * fin de la phase) → {@code IDLE}.
 */
public final class BlackjackTable {

    public enum Phase { IDLE, BETTING, DEALING, PLAYING, DEALER, RESULT }

    public enum Action { HIT, STAND, DOUBLE, SPLIT }

    public enum Placement { OK, CLOSED, INVALID, BELOW_MIN, ABOVE_MAX, FULL }

    public enum Move { OK, NOT_YOUR_TURN, ILLEGAL }

    public static final int SEATS = 5;

    /** Les durées de la manche, en tics (réglées par la configuration du serveur). */
    public record Timing(long countdown, long dealStep, long turn, long dealerStep, long result) {}

    /** Ce que la table rend à un joueur : ce qu'il a misé (doubles et partages compris) et ce qu'il reçoit (mises rendues comprises). */
    public record Share(UUID player, long staked, long paid) {}

    /** Le bilan d'une manche : un {@link Share} par joueur, dans l'ordre des places. */
    public record Round(int dealerTotal, List<Share> shares) {
        public long staked() {
            return shares.stream().mapToLong(Share::staked).sum();
        }

        public long paid() {
            return shares.stream().mapToLong(Share::paid).sum();
        }
    }

    /** Une main d'un joueur. */
    public static final class Hand {
        private final List<Integer> cards = new ArrayList<>();
        private final List<Long> dealtAt = new ArrayList<>();
        private long stake;
        private boolean doubled;
        private boolean fromSplit;
        private boolean done;

        public List<Integer> cards() {
            return Collections.unmodifiableList(cards);
        }

        /** Le tic où chaque carte a été (ou sera) posée : le client en tire l'animation. */
        public List<Long> dealtAt() {
            return Collections.unmodifiableList(dealtAt);
        }

        public long stake() {
            return stake;
        }

        public boolean doubled() {
            return doubled;
        }

        public boolean fromSplit() {
            return fromSplit;
        }

        public boolean done() {
            return done;
        }

        /** Un blackjack d'entrée : deux cartes à 21, jamais après un partage. */
        public boolean natural() {
            return !fromSplit && BlackjackRules.blackjack(cards);
        }

        public int total() {
            return BlackjackRules.total(cards);
        }

        void add(int card, long at) {
            cards.add(card);
            dealtAt.add(at);
        }
    }

    /** Une place : un joueur, sa mise de départ et ses mains (une, ou deux après un partage). */
    public static final class Seat {
        private final UUID player;
        private long bet;
        private final List<Hand> hands = new ArrayList<>();

        Seat(UUID player) {
            this.player = player;
        }

        public UUID player() {
            return player;
        }

        public long bet() {
            return bet;
        }

        public List<Hand> hands() {
            return Collections.unmodifiableList(hands);
        }

        /** Tout ce que ce joueur a mis sur la table, doubles et partages compris (avant la distribution : sa mise). */
        public long staked() {
            return hands.isEmpty() ? bet : hands.stream().mapToLong(Hand::stake).sum();
        }
    }

    private long min;
    private long max;
    private Phase phase = Phase.IDLE;
    private long deadline;
    private final Seat[] seats = new Seat[SEATS];
    private final Hand dealer = new Hand();
    private boolean holeRevealed;
    private long holeRevealedAt;
    private int turnSeat = -1;
    private int turnHand = -1;
    private final BlackjackShoe shoe;
    /** Mélange le sabot avant la manche quand il est aux trois quarts. */
    private java.util.function.IntUnaryOperator shuffleSource;

    public BlackjackTable(long min, long max) {
        this(min, max, new BlackjackShoe());
    }

    public BlackjackTable(long min, long max, BlackjackShoe shoe) {
        this.min = Math.max(1L, min);
        this.max = Math.max(this.min, max);
        this.shoe = shoe;
    }

    /** Qui choisit la carte suivante du sabot : {@code owner} nul pour la banque, {@code hand} la main qui la reçoit. */
    public interface CardPicker {
        int draw(BlackjackShoe shoe, UUID owner, List<Integer> hand);
    }

    private CardPicker picker;

    /** Le serveur y branche la triche et le livre d'équité (lot C8) ; nul : la carte du dessus. */
    public void useCardPicker(CardPicker picker) {
        this.picker = picker;
    }

    /** Remplace le générateur du mélange (essais seulement : aucun paquet n'y accède) ; nul : le générateur sûr. */
    public void useShuffleSource(java.util.function.IntUnaryOperator random) {
        this.shuffleSource = random;
    }

    public BlackjackShoe shoe() {
        return shoe;
    }

    public long min() {
        return min;
    }

    public long max() {
        return max;
    }

    public void setLimits(long min, long max) {
        this.min = Math.max(1L, min);
        this.max = Math.max(this.min, max);
    }

    public Phase phase() {
        return phase;
    }

    /** Le tic de fin de la phase en cours (compte à rebours, distribution, tour, pas de la banque, résultat). */
    public long deadline() {
        return deadline;
    }

    public Hand dealer() {
        return dealer;
    }

    /** La carte cachée de la banque a été retournée. */
    public boolean holeRevealed() {
        return holeRevealed;
    }

    public long holeRevealedAt() {
        return holeRevealedAt;
    }

    /** La place dont c'est le tour, ou -1. */
    public int turnSeat() {
        return phase == Phase.PLAYING ? turnSeat : -1;
    }

    public int turnHand() {
        return phase == Phase.PLAYING ? turnHand : -1;
    }

    public Seat seat(int index) {
        return index >= 0 && index < SEATS ? seats[index] : null;
    }

    public int seatOf(UUID player) {
        for (int i = 0; i < SEATS; i++) {
            if (seats[i] != null && seats[i].player.equals(player)) {
                return i;
            }
        }
        return -1;
    }

    public int playerCount() {
        int n = 0;
        for (Seat seat : seats) {
            if (seat != null) {
                n++;
            }
        }
        return n;
    }

    public boolean hasBets() {
        return playerCount() > 0;
    }

    public List<UUID> players() {
        List<UUID> out = new ArrayList<>();
        for (Seat seat : seats) {
            if (seat != null) {
                out.add(seat.player);
            }
        }
        return out;
    }

    public long stakedBy(UUID player) {
        int index = seatOf(player);
        return index < 0 ? 0L : seats[index].staked();
    }

    public long stakedTotal() {
        long total = 0L;
        for (Seat seat : seats) {
            if (seat != null) {
                total += seat.staked();
            }
        }
        return total;
    }

    // ---------------------------------------------------------------------------------------------
    // Mises
    // ---------------------------------------------------------------------------------------------

    /** Les mises sont-elles ouvertes (poser comme reprendre) ? */
    public boolean open(long now) {
        return phase == Phase.IDLE || (phase == Phase.BETTING && now < deadline);
    }

    /** Ce que donnerait cette mise, sans rien changer. */
    public Placement check(UUID player, long units, long now) {
        if (!open(now)) {
            return Placement.CLOSED;
        }
        if (units <= 0L) {
            return Placement.INVALID;
        }
        int index = seatOf(player);
        if (index < 0 && playerCount() >= SEATS) {
            return Placement.FULL;
        }
        long next = (index < 0 ? 0L : seats[index].bet) + units;
        if (next > max) {
            return Placement.ABOVE_MAX;
        }
        if (next < min) {
            return Placement.BELOW_MIN;
        }
        return Placement.OK;
    }

    /** Pose la mise si elle est permise ; la première mise d'une table au repos ouvre le compte à rebours. */
    public Placement place(UUID player, long units, long now, long countdownTicks) {
        Placement result = check(player, units, now);
        if (result != Placement.OK) {
            return result;
        }
        int index = seatOf(player);
        if (index < 0) {
            index = firstFreeSeat();
            seats[index] = new Seat(player);
        }
        seats[index].bet += units;
        if (phase == Phase.IDLE) {
            phase = Phase.BETTING;
            deadline = now + Math.max(1L, countdownTicks);
        }
        return Placement.OK;
    }

    private int firstFreeSeat() {
        for (int i = 0; i < SEATS; i++) {
            if (seats[i] == null) {
                return i;
            }
        }
        throw new IllegalStateException("table pleine");
    }

    /** Retire la mise de ce joueur ; rend les unités retirées (0 si rien ou si les mises sont fermées). */
    public long clear(UUID player, long now) {
        if (!open(now)) {
            return 0L;
        }
        int index = seatOf(player);
        if (index < 0) {
            return 0L;
        }
        long units = seats[index].bet;
        seats[index] = null;
        if (phase == Phase.BETTING && !hasBets()) {
            phase = Phase.IDLE;
        }
        return units;
    }

    // ---------------------------------------------------------------------------------------------
    // Le temps
    // ---------------------------------------------------------------------------------------------

    /** Une transition attend : fin du compte à rebours, de la distribution, d'un tour, d'un pas de la banque. */
    public boolean due(long now) {
        return switch (phase) {
            case BETTING, DEALING, PLAYING, DEALER -> now >= deadline;
            default -> false;
        };
    }

    /** Fait la transition due à l'heure {@code now} (sans effet si aucune n'est due). */
    public void advance(long now, Timing timing) {
        if (!due(now)) {
            return;
        }
        switch (phase) {
            case BETTING -> startDeal(now, timing);
            case DEALING -> afterDeal(now, timing);
            case PLAYING -> {
                // Le temps du tour est écoulé : la main reste.
                currentHand().done = true;
                nextTurn(now, timing);
            }
            case DEALER -> dealerStep(now, timing);
            default -> { }
        }
    }

    private void startDeal(long now, Timing timing) {
        if (shoe.needsShuffle()) {
            if (shuffleSource == null) {
                shoe.shuffle();
            } else {
                shoe.shuffle(shuffleSource);
            }
        }
        dealer.cards.clear();
        dealer.dealtAt.clear();
        holeRevealed = false;
        holeRevealedAt = 0L;
        long at = now;
        for (Seat seat : seats) {
            if (seat != null) {
                seat.hands.clear();
                Hand hand = new Hand();
                hand.stake = seat.bet;
                seat.hands.add(hand);
            }
        }
        for (int card = 0; card < 2; card++) {
            for (Seat seat : seats) {
                if (seat != null) {
                    seat.hands.get(0).add(drawCard(seat.player, seat.hands.get(0)), at);
                    at += timing.dealStep;
                }
            }
            dealer.add(drawCard(null, dealer), at);
            at += timing.dealStep;
        }
        phase = Phase.DEALING;
        deadline = at;
    }

    /**
     * Le point où se choisit une carte (cahier : « les cartes sont tirées par le serveur »). Toute carte posée sur la table
     * vient d'ici ; c'est aussi le seul endroit à modifier pour que la table favorise quelqu'un (lot de la triche).
     */
    private int drawCard(UUID owner, Hand hand) {
        return picker == null ? shoe.draw() : picker.draw(shoe, owner, java.util.Collections.unmodifiableList(hand.cards));
    }

    private void afterDeal(long now, Timing timing) {
        if (BlackjackRules.dealerPeeks(dealer.cards.get(0)) && dealer.natural()) {
            // La banque a un blackjack : elle le montre, la manche s'arrête (les doubles et les partages n'ont pas eu lieu).
            holeRevealed = true;
            holeRevealedAt = now;
            phase = Phase.RESULT;
            deadline = now + timing.result;
            return;
        }
        for (Seat seat : seats) {
            if (seat != null) {
                for (Hand hand : seat.hands) {
                    hand.done = hand.natural();
                }
            }
        }
        phase = Phase.PLAYING;
        turnSeat = -1;
        turnHand = -1;
        nextTurn(now, timing, 0, 0);
    }

    /** Passe à la main suivante (après celle qui vient de finir), ou à la banque. */
    private void nextTurn(long now, Timing timing) {
        nextTurn(now, timing, turnSeat, turnHand + 1);
    }

    private void nextTurn(long now, Timing timing, int fromSeat, int fromHand) {
        int handIndex = fromHand;
        for (int s = fromSeat; s < SEATS; s++) {
            if (seats[s] != null) {
                for (int h = handIndex; h < seats[s].hands.size(); h++) {
                    Hand hand = seats[s].hands.get(h);
                    if (!hand.done && hand.total() >= BlackjackRules.TARGET) {
                        hand.done = true;
                    }
                    if (!hand.done) {
                        turnSeat = s;
                        turnHand = h;
                        phase = Phase.PLAYING;
                        deadline = now + timing.turn;
                        return;
                    }
                }
            }
            handIndex = 0;
        }
        startDealer(now, timing);
    }

    private Hand currentHand() {
        return seats[turnSeat].hands.get(turnHand);
    }

    private void startDealer(long now, Timing timing) {
        holeRevealed = true;
        holeRevealedAt = now;
        turnSeat = -1;
        turnHand = -1;
        if (anyLiveHand()) {
            phase = Phase.DEALER;
            deadline = now + timing.dealerStep;
        } else {
            phase = Phase.RESULT;
            deadline = now + timing.result;
        }
    }

    private boolean anyLiveHand() {
        for (Seat seat : seats) {
            if (seat != null) {
                for (Hand hand : seat.hands) {
                    if (!BlackjackRules.bust(hand.cards) && !hand.natural()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void dealerStep(long now, Timing timing) {
        if (dealer.total() < BlackjackRules.DEALER_STANDS_ON) {
            dealer.add(drawCard(null, dealer), now);
            deadline = now + timing.dealerStep;
        } else {
            phase = Phase.RESULT;
            deadline = now + timing.result;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Les gestes d'un joueur
    // ---------------------------------------------------------------------------------------------

    /** Le geste est-il permis à ce joueur maintenant (son tour, et la règle du geste) ? */
    public Move legal(UUID player, Action action) {
        int index = seatOf(player);
        if (phase != Phase.PLAYING || index < 0 || index != turnSeat) {
            return Move.NOT_YOUR_TURN;
        }
        Seat seat = seats[index];
        Hand hand = seat.hands.get(turnHand);
        return switch (action) {
            case HIT, STAND -> Move.OK;
            case DOUBLE -> hand.cards.size() == 2 && !hand.doubled ? Move.OK : Move.ILLEGAL;
            case SPLIT -> seat.hands.size() == 1 && BlackjackRules.pair(hand.cards) ? Move.OK : Move.ILLEGAL;
        };
    }

    /** Les jetons que ce geste coûte en plus (doubler : la mise de la main ; partager : la mise de départ ; sinon 0). */
    public long extraStake(UUID player, Action action) {
        int index = seatOf(player);
        if (index < 0 || phase != Phase.PLAYING || index != turnSeat) {
            return 0L;
        }
        return switch (action) {
            case DOUBLE -> seats[index].hands.get(turnHand).stake;
            case SPLIT -> seats[index].bet;
            default -> 0L;
        };
    }

    /** Joue le geste ; l'appelant a déjà pris les jetons que {@link #extraStake} annonce. */
    public Move act(UUID player, Action action, long now, Timing timing) {
        Move legal = legal(player, action);
        if (legal != Move.OK) {
            return legal;
        }
        Seat seat = seats[turnSeat];
        Hand hand = seat.hands.get(turnHand);
        switch (action) {
            case HIT -> hand.add(drawCard(seat.player, hand), now);
            case STAND -> hand.done = true;
            case DOUBLE -> {
                hand.stake *= 2L;
                hand.doubled = true;
                hand.add(drawCard(seat.player, hand), now);
                hand.done = true;
            }
            case SPLIT -> split(seat, hand, now, timing);
            default -> { }
        }
        if (BlackjackRules.total(hand.cards) >= BlackjackRules.TARGET) {
            // 21 ou plus : la main reste d'elle-même (ou saute).
            hand.done = true;
        }
        if (hand.done) {
            nextTurn(now, timing);
        } else {
            deadline = now + timing.turn;
        }
        return Move.OK;
    }

    private void split(Seat seat, Hand first, long now, Timing timing) {
        int a = first.cards.get(0);
        int b = first.cards.get(1);
        long atA = first.dealtAt.get(0);
        long atB = first.dealtAt.get(1);
        Hand second = new Hand();
        second.stake = seat.bet;
        second.fromSplit = true;
        first.cards.clear();
        first.dealtAt.clear();
        first.stake = seat.bet;
        first.fromSplit = true;
        first.add(a, atA);
        second.add(b, atB);
        first.add(drawCard(seat.player, first), now);
        second.add(drawCard(seat.player, second), now + timing.dealStep);
        seat.hands.add(second);
        if (BlackjackRules.rank(a) == BlackjackRules.ACE) {
            // Après un partage d'as, chaque main ne reçoit qu'une carte.
            first.done = true;
            second.done = true;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Résultat et paiement
    // ---------------------------------------------------------------------------------------------

    /** L'affichage du résultat est fini : il faut payer. */
    public boolean settleDue(long now) {
        return phase == Phase.RESULT && now >= deadline;
    }

    /** Ce que rapporte cette main contre la banque, une fois la manche jouée (nul avant le résultat). */
    public BlackjackRules.Outcome outcomeOf(int seat, int hand) {
        if (phase != Phase.RESULT || seats[seat] == null) {
            return null;
        }
        Hand h = seats[seat].hands.get(hand);
        return BlackjackRules.outcome(h.cards, h.natural(), dealer.cards);
    }

    /** Le bilan de la manche, recalculé des mains (il survit à un redémarrage du serveur). */
    public Round round() {
        List<Share> shares = new ArrayList<>();
        for (int s = 0; s < SEATS; s++) {
            Seat seat = seats[s];
            if (seat == null) {
                continue;
            }
            long staked = 0L;
            long paid = 0L;
            for (int h = 0; h < seat.hands.size(); h++) {
                Hand hand = seat.hands.get(h);
                staked += hand.stake;
                BlackjackRules.Outcome outcome = outcomeOf(s, h);
                if (outcome != null) {
                    paid += BlackjackRules.payout(outcome, hand.stake);
                }
            }
            shares.add(new Share(seat.player, seat.hands.isEmpty() ? seat.bet : staked, paid));
        }
        return new Round(dealer.total(), shares);
    }

    /** Paie : rend le bilan, libère les places et remet la table au repos. */
    public Round settle() {
        if (phase != Phase.RESULT) {
            throw new IllegalStateException("pas de manche à payer : " + phase);
        }
        Round round = round();
        reset();
        return round;
    }

    /** Annule la manche en cours (table retirée) : rend ce que chacun a mis et remet la table au repos. */
    public Map<UUID, Long> refundAll() {
        Map<UUID, Long> out = new LinkedHashMap<>();
        for (Seat seat : seats) {
            if (seat != null) {
                out.put(seat.player, seat.staked());
            }
        }
        reset();
        return out;
    }

    private void reset() {
        for (int i = 0; i < SEATS; i++) {
            seats[i] = null;
        }
        dealer.cards.clear();
        dealer.dealtAt.clear();
        holeRevealed = false;
        holeRevealedAt = 0L;
        turnSeat = -1;
        turnHand = -1;
        phase = Phase.IDLE;
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("min", min);
        tag.putLong("max", max);
        tag.putString("phase", phase.name());
        tag.putLong("deadline", deadline);
        tag.putBoolean("holeRevealed", holeRevealed);
        tag.putLong("holeRevealedAt", holeRevealedAt);
        tag.putInt("turnSeat", turnSeat);
        tag.putInt("turnHand", turnHand);
        tag.put("dealer", handTag(dealer));
        ListTag list = new ListTag();
        for (int i = 0; i < SEATS; i++) {
            if (seats[i] == null) {
                continue;
            }
            CompoundTag seat = new CompoundTag();
            seat.putInt("index", i);
            seat.putUUID("id", seats[i].player);
            seat.putLong("bet", seats[i].bet);
            ListTag hands = new ListTag();
            seats[i].hands.forEach(hand -> hands.add(handTag(hand)));
            seat.put("hands", hands);
            list.add(seat);
        }
        tag.put("seats", list);
        tag.putIntArray("shoe", shoe.remainingCards());
        tag.putInt("shoeDealt", shoe.dealt());
        return tag;
    }

    private static CompoundTag handTag(Hand hand) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("cards", hand.cards.stream().mapToInt(Integer::intValue).toArray());
        tag.putLongArray("at", hand.dealtAt.stream().mapToLong(Long::longValue).toArray());
        tag.putLong("stake", hand.stake);
        tag.putBoolean("doubled", hand.doubled);
        tag.putBoolean("split", hand.fromSplit);
        tag.putBoolean("done", hand.done);
        return tag;
    }

    private static Hand handFrom(CompoundTag tag) {
        Hand hand = new Hand();
        int[] cards = tag.getIntArray("cards");
        long[] at = tag.getLongArray("at");
        for (int i = 0; i < cards.length; i++) {
            if (BlackjackRules.valid(cards[i])) {
                hand.add(cards[i], i < at.length ? at[i] : 0L);
            }
        }
        hand.stake = Math.max(0L, tag.getLong("stake"));
        hand.doubled = tag.getBoolean("doubled");
        hand.fromSplit = tag.getBoolean("split");
        hand.done = tag.getBoolean("done");
        return hand;
    }

    /** Relit une table sauvegardée ; un état incohérent (pas de mise, pas de banque) ramène la table au repos. */
    public static BlackjackTable fromTag(CompoundTag tag) {
        BlackjackShoe shoe = new BlackjackShoe();
        shoe.restore(tag.getIntArray("shoe"), tag.getInt("shoeDealt"));
        BlackjackTable table = new BlackjackTable(tag.getLong("min"), tag.getLong("max"), shoe);
        try {
            table.phase = Phase.valueOf(tag.getString("phase"));
        } catch (IllegalArgumentException e) {
            table.phase = Phase.IDLE;
        }
        table.deadline = tag.getLong("deadline");
        table.holeRevealed = tag.getBoolean("holeRevealed");
        table.holeRevealedAt = tag.getLong("holeRevealedAt");
        table.turnSeat = tag.getInt("turnSeat");
        table.turnHand = tag.getInt("turnHand");
        Hand saved = handFrom(tag.getCompound("dealer"));
        table.dealer.cards.addAll(saved.cards);
        table.dealer.dealtAt.addAll(saved.dealtAt);
        for (Tag raw : tag.getList("seats", Tag.TAG_COMPOUND)) {
            CompoundTag seatTag = (CompoundTag) raw;
            int index = seatTag.getInt("index");
            if (index < 0 || index >= SEATS || !seatTag.hasUUID("id") || table.seats[index] != null) {
                continue;
            }
            Seat seat = new Seat(seatTag.getUUID("id"));
            seat.bet = Math.max(0L, seatTag.getLong("bet"));
            for (Tag h : seatTag.getList("hands", Tag.TAG_COMPOUND)) {
                seat.hands.add(handFrom((CompoundTag) h));
            }
            table.seats[index] = seat;
        }
        table.repair();
        return table;
    }

    /** Ramène à une phase cohérente un état relu qui ne l'est pas. */
    private void repair() {
        boolean dealt = dealer.cards.size() >= 2;
        if (!hasBets()) {
            phase = Phase.IDLE;
        } else if (phase == Phase.IDLE) {
            phase = Phase.BETTING;
        }
        if (phase == Phase.DEALING || phase == Phase.PLAYING || phase == Phase.DEALER || phase == Phase.RESULT) {
            boolean handsOk = true;
            for (Seat seat : seats) {
                if (seat != null && seat.hands.isEmpty()) {
                    handsOk = false;
                }
            }
            if (!dealt || !handsOk) {
                // Distribution incomplète : on repart des mises (aucune n'est perdue).
                for (Seat seat : seats) {
                    if (seat != null) {
                        seat.hands.clear();
                    }
                }
                dealer.cards.clear();
                dealer.dealtAt.clear();
                holeRevealed = false;
                phase = hasBets() ? Phase.BETTING : Phase.IDLE;
            }
        }
        if (phase == Phase.PLAYING && (turnSeat < 0 || turnSeat >= SEATS || seats[turnSeat] == null
                || turnHand < 0 || turnHand >= seats[turnSeat].hands.size())) {
            // Un tour qui ne désigne personne : la banque joue.
            turnSeat = -1;
            turnHand = -1;
            phase = Phase.DEALER;
            holeRevealed = true;
        }
    }
}
