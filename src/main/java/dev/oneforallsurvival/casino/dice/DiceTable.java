package dev.oneforallsurvival.casino.dice;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * L'état d'une table de dés (cahier du casino, feature 119), sans le monde : les deux places, les mises, les lancers et la machine
 * à états du duel, avec le calcul du pot, de la commission et du gagnant (JUnit). Les montants sont en unités de jeton. Le temps
 * est en tics, donné par l'appelant. Fil du serveur seulement. Les jetons eux-mêmes (retrait, paiement) sont l'affaire de
 * {@link DiceTables} : ici on ne fait que compter.
 *
 * <p>Cycle : {@code IDLE} (personne) → {@code OFFER} (le premier joueur a posé sa mise, le second doit poser la même) →
 * {@code ROLLING} (la mise est égalée : chacun lance ses deux dés, 60 s au plus) → soit {@code RESULT} (totaux différents, ou un
 * joueur n'a pas lancé : le pot est payé à la fin de la phase), soit {@code TIE} (totaux égaux : on relance, retour à
 * {@code ROLLING}) → {@code IDLE}.
 *
 * <p>Place 0 : le premier joueur, qui fixe la mise. Place 1 : le second, qui doit l'égaler exactement (en plusieurs gestes s'il
 * le veut) ; tant qu'il n'a rien posé, la mise du premier se complète et se reprend, après quoi elle ne bouge plus.
 */
public final class DiceTable {

    public enum Phase { IDLE, OFFER, ROLLING, TIE, RESULT }

    public enum Placement { OK, CLOSED, INVALID, BELOW_MIN, ABOVE_MAX, FULL, OVER_STAKE, LOCKED }

    public enum Release { OK, NOTHING, LOCKED, CLOSED }

    public static final int SEATS = 2;

    /** Les durées du duel, en tics (réglées par la configuration du serveur). */
    public record Timing(long offer, long roll, long tie, long result) {}

    /** Ce que la table rend à un joueur : ce qu'il a misé et ce qu'il reçoit (mise rendue comprise). */
    public record Share(UUID player, long staked, long paid) {}

    /**
     * Le bilan d'un duel : un {@link Share} par joueur, dans l'ordre des places. {@code refund} : rien n'a été joué, les mises sont
     * rendues telles quelles (offre expirée, personne n'a lancé, joueurs partis). Sinon {@code winner} est la place gagnante,
     * {@code commission} ce que garde le casino, {@code forfeit} vrai si le perdant n'a pas lancé.
     */
    public record Round(boolean refund, int percent, long commission, int winner, boolean forfeit, int ties, int[] totals,
            List<Share> shares) {
        public long staked() {
            return shares.stream().mapToLong(Share::staked).sum();
        }

        public long paid() {
            return shares.stream().mapToLong(Share::paid).sum();
        }
    }

    /** Une place : un joueur, sa mise et son lancer (deux dés, 0 tant qu'il n'a pas lancé). */
    public static final class Seat {
        private final UUID player;
        private long stake;
        private int first;
        private int second;
        private long thrownAt;

        Seat(UUID player) {
            this.player = player;
        }

        public UUID player() {
            return player;
        }

        public long stake() {
            return stake;
        }

        public boolean thrown() {
            return first > 0;
        }

        public int first() {
            return first;
        }

        public int second() {
            return second;
        }

        public int total() {
            return thrown() ? DiceRules.total(first, second) : 0;
        }

        /** Le tic du lancer : le client en tire l'animation. */
        public long thrownAt() {
            return thrownAt;
        }
    }

    private long min;
    private long max;
    /** Le pourcentage de commission réglé pour les prochains duels. */
    private int percent;
    /** Le pourcentage du duel en cours : fixé à l'ouverture de l'offre, ce que les deux joueurs ont vu avant d'accepter. */
    private int lockedPercent;
    private Phase phase = Phase.IDLE;
    private long deadline;
    private final Seat[] seats = new Seat[SEATS];
    private int ties;
    private int winner = -1;
    private boolean forfeit;

    public DiceTable(long min, long max, int percent) {
        this.min = Math.max(1L, min);
        this.max = Math.max(this.min, max);
        this.percent = DiceRules.clampPercent(percent);
        this.lockedPercent = this.percent;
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

    /** La commission réglée (prochains duels). */
    public int percent() {
        return percent;
    }

    public void setPercent(int percent) {
        this.percent = DiceRules.clampPercent(percent);
        if (phase == Phase.IDLE) {
            this.lockedPercent = this.percent;
        }
    }

    /** La commission du duel en cours ou de l'offre ouverte. */
    public int lockedPercent() {
        return phase == Phase.IDLE ? percent : lockedPercent;
    }

    public Phase phase() {
        return phase;
    }

    /** Le tic de fin de la phase en cours (expiration de l'offre, fin du délai de lancer, fin de l'égalité, fin du résultat). */
    public long deadline() {
        return deadline;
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
        return index < 0 ? 0L : seats[index].stake;
    }

    public long stakedTotal() {
        long total = 0L;
        for (Seat seat : seats) {
            if (seat != null) {
                total += seat.stake;
            }
        }
        return total;
    }

    /** La mise à égaler : celle du premier joueur, 0 sans offre. */
    public long offered() {
        return seats[0] == null ? 0L : seats[0].stake;
    }

    /** Le pot du duel : les deux mises. */
    public long pot() {
        return stakedTotal();
    }

    public int ties() {
        return ties;
    }

    /** La place gagnante (phase de résultat), sinon -1. */
    public int winner() {
        return phase == Phase.RESULT ? winner : -1;
    }

    /** Le résultat est un abandon : le perdant n'a pas lancé. */
    public boolean forfeited() {
        return phase == Phase.RESULT && forfeit;
    }

    /** Le duel est lancé : les deux mises sont égales et chacun lance. */
    public boolean dueling() {
        return phase == Phase.ROLLING || phase == Phase.TIE || phase == Phase.RESULT;
    }

    // ---------------------------------------------------------------------------------------------
    // Mises
    // ---------------------------------------------------------------------------------------------

    /** Les mises sont-elles ouvertes (poser comme reprendre) ? */
    public boolean open(long now) {
        return phase == Phase.IDLE || (phase == Phase.OFFER && now < deadline);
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
        if (index == 0) {
            if (seats[1] != null) {
                return Placement.LOCKED;
            }
            return seats[0].stake + units > max ? Placement.ABOVE_MAX : Placement.OK;
        }
        if (index == 1) {
            return seats[1].stake + units > seats[0].stake ? Placement.OVER_STAKE : Placement.OK;
        }
        if (seats[0] == null) {
            if (units > max) {
                return Placement.ABOVE_MAX;
            }
            return units < min ? Placement.BELOW_MIN : Placement.OK;
        }
        if (seats[1] != null) {
            return Placement.FULL;
        }
        return units > seats[0].stake ? Placement.OVER_STAKE : Placement.OK;
    }

    /**
     * Pose la mise si elle est permise. La première mise d'une table au repos ouvre l'offre (délai de {@code offerTicks}) ; la mise
     * du second joueur qui égale la première lance le duel.
     */
    public Placement place(UUID player, long units, long now, Timing timing) {
        Placement result = check(player, units, now);
        if (result != Placement.OK) {
            return result;
        }
        int index = seatOf(player);
        if (index < 0) {
            index = seats[0] == null ? 0 : 1;
            seats[index] = new Seat(player);
        }
        seats[index].stake += units;
        if (phase == Phase.IDLE) {
            phase = Phase.OFFER;
            deadline = now + Math.max(1L, timing.offer());
            lockedPercent = percent;
        }
        if (seats[0] != null && seats[1] != null && seats[1].stake == seats[0].stake) {
            startDuel(now, timing);
        }
        return Placement.OK;
    }

    private void startDuel(long now, Timing timing) {
        phase = Phase.ROLLING;
        deadline = now + Math.max(1L, timing.roll());
        ties = 0;
        winner = -1;
        forfeit = false;
        clearRolls();
    }

    private void clearRolls() {
        for (Seat seat : seats) {
            if (seat != null) {
                seat.first = 0;
                seat.second = 0;
                seat.thrownAt = 0L;
            }
        }
    }

    /** Pourrait-on reprendre la mise de ce joueur ? */
    public Release releasable(UUID player, long now) {
        if (!open(now)) {
            return Release.CLOSED;
        }
        int index = seatOf(player);
        if (index < 0) {
            return Release.NOTHING;
        }
        return index == 0 && seats[1] != null ? Release.LOCKED : Release.OK;
    }

    /** Retire la mise de ce joueur ; rend les unités retirées (0 si rien, si la mise est verrouillée ou fermée). */
    public long clear(UUID player, long now) {
        if (releasable(player, now) != Release.OK) {
            return 0L;
        }
        int index = seatOf(player);
        long units = seats[index].stake;
        seats[index] = null;
        if (phase == Phase.OFFER && seats[0] == null) {
            phase = Phase.IDLE;
            lockedPercent = percent;
        }
        return units;
    }

    // ---------------------------------------------------------------------------------------------
    // Lancer
    // ---------------------------------------------------------------------------------------------

    /** Ce joueur peut-il lancer ses dés maintenant ? */
    public boolean canThrow(UUID player, long now) {
        int index = seatOf(player);
        return phase == Phase.ROLLING && now < deadline && index >= 0 && !seats[index].thrown();
    }

    /**
     * Lance les deux dés de ce joueur : deux faces tirées avec {@code faces} (jamais par le client). Quand les deux ont lancé, les
     * totaux sont comparés : le plus grand gagne, une égalité relance (phase {@code TIE}). Rend faux si le lancer n'est pas permis.
     */
    public boolean throwDice(UUID player, long now, Timing timing, IntSupplier faces) {
        if (!canThrow(player, now)) {
            return false;
        }
        Seat seat = seats[seatOf(player)];
        int a = faces.getAsInt();
        int b = faces.getAsInt();
        if (!DiceRules.validFace(a) || !DiceRules.validFace(b)) {
            throw new IllegalStateException("face de dé hors de 1 à 6 : " + a + ", " + b);
        }
        seat.first = a;
        seat.second = b;
        seat.thrownAt = now;
        if (seats[0].thrown() && seats[1].thrown()) {
            int cmp = DiceRules.compare(seats[0].total(), seats[1].total());
            if (cmp == 0) {
                phase = Phase.TIE;
                deadline = now + Math.max(1L, timing.tie());
            } else {
                winner = cmp > 0 ? 0 : 1;
                forfeit = false;
                phase = Phase.RESULT;
                deadline = now + Math.max(1L, timing.result());
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Le temps
    // ---------------------------------------------------------------------------------------------

    /** Une transition attend : offre expirée, délai de lancer écoulé, fin de l'égalité. */
    public boolean due(long now) {
        return switch (phase) {
            case OFFER, ROLLING, TIE -> now >= deadline;
            default -> false;
        };
    }

    /** Le paiement attend : le résultat est affiché depuis assez longtemps. */
    public boolean settleDue(long now) {
        return phase == Phase.RESULT && now >= deadline;
    }

    /**
     * Fait la transition due à l'heure {@code now}. Rend un bilan de remboursement si le duel est annulé (offre expirée, personne
     * n'a lancé), nul sinon : une égalité relance, un joueur qui n'a pas lancé perd (résultat par abandon, payé au tic du paiement).
     */
    public Round advance(long now, Timing timing) {
        if (!due(now)) {
            return null;
        }
        switch (phase) {
            case OFFER -> {
                return cancel();
            }
            case ROLLING -> {
                boolean first = seats[0].thrown();
                boolean second = seats[1].thrown();
                if (!first && !second) {
                    return cancel();
                }
                forfeitBy(first ? 1 : 0, now, timing);
            }
            case TIE -> {
                ties++;
                clearRolls();
                phase = Phase.ROLLING;
                deadline = now + Math.max(1L, timing.roll());
            }
            default -> { }
        }
        return null;
    }

    /**
     * Les joueurs qui ne sont plus en ligne : une offre dont un joueur est parti est annulée (mises rendues) ; pendant le duel, celui
     * qui est parti sans avoir lancé perd (si les deux sont partis sans lancer, rien n'est joué, les mises sont rendues). Rend un
     * bilan de remboursement si le duel est annulé, nul sinon.
     */
    public Round abandon(Set<UUID> online, long now, Timing timing) {
        if (phase == Phase.OFFER) {
            for (Seat seat : seats) {
                if (seat != null && !online.contains(seat.player)) {
                    return cancel();
                }
            }
            return null;
        }
        if (phase != Phase.ROLLING) {
            return null;
        }
        boolean goneFirst = !seats[0].thrown() && !online.contains(seats[0].player);
        boolean goneSecond = !seats[1].thrown() && !online.contains(seats[1].player);
        if (goneFirst && goneSecond) {
            return cancel();
        }
        if (goneFirst || goneSecond) {
            forfeitBy(goneFirst ? 0 : 1, now, timing);
        }
        return null;
    }

    private void forfeitBy(int loser, long now, Timing timing) {
        winner = 1 - loser;
        forfeit = true;
        phase = Phase.RESULT;
        deadline = now + Math.max(1L, timing.result());
    }

    /** Annule le duel : chacun récupère sa mise, la table repart au repos. */
    private Round cancel() {
        List<Share> shares = new ArrayList<>();
        for (Seat seat : seats) {
            if (seat != null) {
                shares.add(new Share(seat.player, seat.stake, seat.stake));
            }
        }
        Round round = new Round(true, lockedPercent, 0L, -1, false, ties, new int[SEATS], shares);
        reset();
        return round;
    }

    /** Juge le duel et remet la table au repos. Sans effet, nul, hors de la phase de résultat. */
    public Round settle() {
        if (phase != Phase.RESULT || winner < 0 || seats[0] == null || seats[1] == null) {
            return null;
        }
        long pot = pot();
        long commission = DiceRules.commission(pot, lockedPercent);
        List<Share> shares = new ArrayList<>();
        for (int i = 0; i < SEATS; i++) {
            shares.add(new Share(seats[i].player, seats[i].stake, i == winner ? pot - commission : 0L));
        }
        Round round = new Round(false, lockedPercent, commission, winner, forfeit, ties,
                new int[] {seats[0].total(), seats[1].total()}, shares);
        reset();
        return round;
    }

    /** Les mises de chaque joueur, rendues telles quelles ; la table repart au repos (bloc cassé en dehors du résultat). */
    public Map<UUID, Long> refundAll() {
        Map<UUID, Long> out = new LinkedHashMap<>();
        for (Seat seat : seats) {
            if (seat != null) {
                out.put(seat.player, seat.stake);
            }
        }
        reset();
        return out;
    }

    private void reset() {
        for (int i = 0; i < SEATS; i++) {
            seats[i] = null;
        }
        phase = Phase.IDLE;
        deadline = 0L;
        ties = 0;
        winner = -1;
        forfeit = false;
        lockedPercent = percent;
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("min", min);
        tag.putLong("max", max);
        tag.putInt("percent", percent);
        tag.putInt("lockedPercent", lockedPercent);
        tag.putString("phase", phase.name());
        tag.putLong("deadline", deadline);
        tag.putInt("ties", ties);
        tag.putInt("winner", winner);
        tag.putBoolean("forfeit", forfeit);
        ListTag list = new ListTag();
        for (int i = 0; i < SEATS; i++) {
            if (seats[i] == null) {
                continue;
            }
            CompoundTag seat = new CompoundTag();
            seat.putInt("index", i);
            seat.putUUID("id", seats[i].player);
            seat.putLong("stake", seats[i].stake);
            seat.putInt("first", seats[i].first);
            seat.putInt("second", seats[i].second);
            seat.putLong("at", seats[i].thrownAt);
            list.add(seat);
        }
        tag.put("seats", list);
        return tag;
    }

    /** Relit une table sauvegardée ; un état incohérent est ramené à une offre expirée, que le prochain tic rembourse. */
    public static DiceTable fromTag(CompoundTag tag) {
        DiceTable table = new DiceTable(tag.getLong("min"), tag.getLong("max"), tag.getInt("percent"));
        table.lockedPercent = DiceRules.clampPercent(tag.getInt("lockedPercent"));
        try {
            table.phase = Phase.valueOf(tag.getString("phase"));
        } catch (IllegalArgumentException e) {
            table.phase = Phase.IDLE;
        }
        table.deadline = tag.getLong("deadline");
        table.ties = Math.max(0, tag.getInt("ties"));
        table.winner = tag.getInt("winner");
        table.forfeit = tag.getBoolean("forfeit");
        for (Tag raw : tag.getList("seats", Tag.TAG_COMPOUND)) {
            CompoundTag seatTag = (CompoundTag) raw;
            int index = seatTag.getInt("index");
            if (index < 0 || index >= SEATS || !seatTag.hasUUID("id") || table.seats[index] != null) {
                continue;
            }
            Seat seat = new Seat(seatTag.getUUID("id"));
            seat.stake = Math.max(0L, seatTag.getLong("stake"));
            int a = seatTag.getInt("first");
            int b = seatTag.getInt("second");
            if (DiceRules.validFace(a) && DiceRules.validFace(b)) {
                seat.first = a;
                seat.second = b;
                seat.thrownAt = seatTag.getLong("at");
            }
            table.seats[index] = seat;
        }
        table.repair();
        return table;
    }

    /** Ramène à une phase cohérente un état relu qui ne l'est pas. Aucune mise n'est perdue : elles sont rendues. */
    private void repair() {
        if (seats[0] == null && seats[1] != null) {
            seats[0] = seats[1];
            seats[1] = null;
        }
        if (!hasBets()) {
            reset();
            return;
        }
        if (phase == Phase.IDLE) {
            phase = Phase.OFFER;
            deadline = 0L;
        }
        boolean equal = seats[0] != null && seats[1] != null && seats[0].stake == seats[1].stake && seats[0].stake > 0L;
        if (dueling() && !equal) {
            phase = Phase.OFFER;
            deadline = 0L;
            clearRolls();
        }
        if (phase == Phase.RESULT && (winner < 0 || winner >= SEATS)) {
            phase = Phase.OFFER;
            deadline = 0L;
            clearRolls();
        }
        if (phase == Phase.TIE && !(seats[0].thrown() && seats[1].thrown())) {
            phase = Phase.ROLLING;
        }
    }
}
