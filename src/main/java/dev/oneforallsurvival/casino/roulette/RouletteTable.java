package dev.oneforallsurvival.casino.roulette;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'état d'une table de roulette (cahier du casino, feature 114), sans Minecraft : les mises de chaque joueur, les bornes,
 * le compte à rebours, le numéro tiré et le calcul des gains (JUnit). Les montants sont en unités de jeton. Le temps est
 * en tics, donné par l'appelant. Fil du serveur seulement.
 *
 * <p>Cycle : {@code IDLE} (aucune mise) → {@code BETTING} (au moins une mise : le compte à rebours court, les mises
 * s'ajoutent et se retirent) → {@code RESULT} (mises fermées, numéro tiré, gains à payer) → {@code IDLE}. La phase
 * {@code RESULT} couvre le lancer de la roue puis l'affichage du numéro (feature 115) : tirage d'abord, paiement à la fin.
 * La table garde de quoi redessiner le lancer : son départ, sa graine et sa durée.
 */
public final class RouletteTable {

    public enum Phase { IDLE, BETTING, RESULT }

    public enum Placement { OK, CLOSED, INVALID, BELOW_MIN, ABOVE_MAX }

    /** Ce que la table rend à un joueur : ce qu'il a misé et ce qu'il reçoit (mise rendue comprise pour une mise gagnante). */
    public record Share(UUID player, long staked, long paid) {}

    /** Le bilan d'un lancer : un {@link Share} par joueur, dans l'ordre des premières mises. */
    public record Round(int number, List<Share> shares) {
        public long staked() {
            return shares.stream().mapToLong(Share::staked).sum();
        }

        public long paid() {
            return shares.stream().mapToLong(Share::paid).sum();
        }
    }

    public static final int HISTORY = 12;

    private long min;
    private long max;
    private Phase phase = Phase.IDLE;
    private long deadline;
    private int winning = -1;
    private long spinStart;
    private int spinSeed;
    private int spinTicks;
    private final Deque<Integer> history = new ArrayDeque<>();
    private final Map<UUID, Map<RouletteBet, Long>> bets = new LinkedHashMap<>();

    /** La couleur des jetons de chaque joueur qui mise : la plus petite libre à sa première mise, gardée tant qu'il mise. */
    private final Map<UUID, Integer> colors = new LinkedHashMap<>();

    public RouletteTable(long min, long max) {
        this.min = Math.max(1L, min);
        this.max = Math.max(this.min, max);
    }

    public long min() {
        return min;
    }

    public long max() {
        return max;
    }

    /** Règle les bornes d'une mise sur une case ; l'appelant a déjà vérifié les bornes de l'équipe. */
    public void setLimits(long min, long max) {
        this.min = Math.max(1L, min);
        this.max = Math.max(this.min, max);
    }

    public Phase phase() {
        return phase;
    }

    /** Le tic de fin de la phase en cours (compte à rebours ou affichage du résultat). */
    public long deadline() {
        return deadline;
    }

    /** Le dernier numéro tiré, ou -1 si la table n'a encore rien tiré. */
    public int winning() {
        return winning;
    }

    /** Le tic du départ du dernier lancer. */
    public long spinStart() {
        return spinStart;
    }

    /** La graine du dernier lancer : elle ne change que le dessin, jamais le numéro. */
    public int spinSeed() {
        return spinSeed;
    }

    /** La durée en tics du dernier lancer de la roue (0 : la table n'a jamais lancé). */
    public int spinTicks() {
        return spinTicks;
    }

    /** La roue tourne encore : le numéro ne doit pas se lire. */
    public boolean spinning(long now) {
        return phase == Phase.RESULT && now < spinStart + spinTicks;
    }

    public List<Integer> history() {
        return new ArrayList<>(history);
    }

    public boolean hasBets() {
        return !bets.isEmpty();
    }

    public int playerCount() {
        return bets.size();
    }

    /** La couleur des jetons de ce joueur sur la table, ou -1 s'il n'a rien misé. */
    public int colorOf(UUID player) {
        Integer color = colors.get(player);
        return color == null ? -1 : color;
    }

    /** Remet la couleur enregistrée d'un joueur qui mise (après un redémarrage). */
    public void restoreColor(UUID player, int color) {
        if (bets.containsKey(player) && color >= 0) {
            colors.put(player, color);
        }
    }

    private void giveColor(UUID player) {
        if (!colors.containsKey(player)) {
            int color = 0;
            while (colors.containsValue(color)) {
                color++;
            }
            colors.put(player, color);
        }
    }

    /** Les mises de ce joueur, dans l'ordre de pose. */
    public Map<RouletteBet, Long> betsOf(UUID player) {
        Map<RouletteBet, Long> own = bets.get(player);
        return own == null ? Map.of() : Collections.unmodifiableMap(own);
    }

    public long stakedBy(UUID player) {
        return betsOf(player).values().stream().mapToLong(Long::longValue).sum();
    }

    public long stakedTotal() {
        return bets.keySet().stream().mapToLong(this::stakedBy).sum();
    }

    public List<UUID> players() {
        return new ArrayList<>(bets.keySet());
    }

    // ---------------------------------------------------------------------------------------------
    // Mises
    // ---------------------------------------------------------------------------------------------

    /** Ce que donnerait cette mise, sans rien changer. */
    public Placement check(UUID player, RouletteBet bet, long units, long now) {
        if (phase == Phase.RESULT || (phase == Phase.BETTING && now >= deadline)) {
            return Placement.CLOSED;
        }
        if (bet == null || units <= 0L) {
            return Placement.INVALID;
        }
        long next = betsOf(player).getOrDefault(bet, 0L) + units;
        if (next > max) {
            return Placement.ABOVE_MAX;
        }
        if (next < min) {
            return Placement.BELOW_MIN;
        }
        return Placement.OK;
    }

    /** Pose la mise si elle est permise ; la première mise d'une table au repos ouvre le compte à rebours. */
    public Placement place(UUID player, RouletteBet bet, long units, long now, long countdownTicks) {
        Placement result = check(player, bet, units, now);
        if (result != Placement.OK) {
            return result;
        }
        bets.computeIfAbsent(player, k -> new LinkedHashMap<>()).merge(bet, units, Long::sum);
        giveColor(player);
        if (phase == Phase.IDLE) {
            phase = Phase.BETTING;
            deadline = now + Math.max(1L, countdownTicks);
        }
        return Placement.OK;
    }

    /** Les mises sont-elles encore ouvertes (retrait compris) ? */
    public boolean open(long now) {
        return phase != Phase.RESULT && !(phase == Phase.BETTING && now >= deadline);
    }

    /** Retire tout ce que ce joueur a misé sur cette case ; rend les unités retirées (0 si rien ou si les mises sont fermées). */
    public long clear(UUID player, RouletteBet bet, long now) {
        if (!open(now)) {
            return 0L;
        }
        Map<RouletteBet, Long> own = bets.get(player);
        Long units = own == null ? null : own.remove(bet);
        if (units == null) {
            return 0L;
        }
        forgetIfEmpty(player);
        return units;
    }

    /** Retire toutes les mises de ce joueur ; rend les unités retirées. */
    public long clearAll(UUID player, long now) {
        if (!open(now)) {
            return 0L;
        }
        long units = stakedBy(player);
        bets.remove(player);
        afterRemoval();
        return units;
    }

    private void forgetIfEmpty(UUID player) {
        Map<RouletteBet, Long> own = bets.get(player);
        if (own != null && own.isEmpty()) {
            bets.remove(player);
        }
        afterRemoval();
    }

    private void afterRemoval() {
        colors.keySet().retainAll(bets.keySet());
        if (bets.isEmpty() && phase == Phase.BETTING) {
            phase = Phase.IDLE;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Lancer
    // ---------------------------------------------------------------------------------------------

    /** Le compte à rebours est fini : il faut tirer. */
    /** Ferme les mises à {@code now} sans attendre le compte à rebours (essais et bancs) : le lancer part à l'heure réelle. */
    public void hasten(long now) {
        if (phase == Phase.BETTING && now < deadline) {
            deadline = now;
        }
    }

    public boolean drawDue(long now) {
        return phase == Phase.BETTING && now >= deadline;
    }

    /** Ferme les mises, enregistre le numéro tiré par le serveur et ouvre l'affichage du résultat, sans lancer de roue. */
    public Round close(int number, long now, long resultTicks) {
        return close(number, now, 0, 0, resultTicks);
    }

    /**
     * Ferme les mises, enregistre le numéro tiré par le serveur et ouvre le lancer : la roue tourne {@code spin} tics avec
     * la graine {@code seed}, puis le numéro reste affiché {@code resultTicks} tics avant le paiement.
     */
    public Round close(int number, long now, int seed, int spin, long resultTicks) {
        if (phase != Phase.BETTING) {
            throw new IllegalStateException("pas de mise ouverte : " + phase);
        }
        if (number < 0 || number >= RouletteBet.NUMBERS) {
            throw new IllegalArgumentException("numéro hors de la roue : " + number);
        }
        winning = number;
        spinStart = now;
        spinSeed = seed;
        spinTicks = Math.max(0, spin);
        history.addFirst(number);
        while (history.size() > HISTORY) {
            history.removeLast();
        }
        phase = Phase.RESULT;
        deadline = now + spinTicks + Math.max(0L, resultTicks);
        return round();
    }

    /** L'affichage du résultat est fini : il faut payer. */
    public boolean settleDue(long now) {
        return phase == Phase.RESULT && now >= deadline;
    }

    /** Le bilan du lancer en cours, recalculé des mises et du numéro tiré (il survit à un redémarrage du serveur). */
    public Round round() {
        List<Share> shares = new ArrayList<>();
        for (Map.Entry<UUID, Map<RouletteBet, Long>> entry : bets.entrySet()) {
            long staked = 0L;
            long paid = 0L;
            for (Map.Entry<RouletteBet, Long> bet : entry.getValue().entrySet()) {
                staked += bet.getValue();
                if (phase == Phase.RESULT && bet.getKey().covers(winning)) {
                    paid += bet.getValue() * (bet.getKey().multiplier() + 1L);
                }
            }
            shares.add(new Share(entry.getKey(), staked, paid));
        }
        return new Round(winning, shares);
    }

    /** Paie : rend le bilan, efface les mises et remet la table au repos. */
    public Round settle() {
        if (phase != Phase.RESULT) {
            throw new IllegalStateException("pas de lancer à payer : " + phase);
        }
        Round round = round();
        bets.clear();
        colors.clear();
        phase = Phase.IDLE;
        return round;
    }

    /** Annule le tour en cours (table retirée) : rend ce que chacun a misé et remet la table au repos. */
    public Map<UUID, Long> refundAll() {
        Map<UUID, Long> out = new LinkedHashMap<>();
        bets.keySet().forEach(player -> out.put(player, stakedBy(player)));
        bets.clear();
        colors.clear();
        phase = Phase.IDLE;
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Reprise après un redémarrage
    // ---------------------------------------------------------------------------------------------

    /** Remet le dernier lancer enregistré (départ, graine, durée). */
    public void restoreSpin(long start, int seed, int ticks) {
        this.spinStart = start;
        this.spinSeed = seed;
        this.spinTicks = Math.max(0, ticks);
    }

    /** Remet un état enregistré (la phase, l'échéance, le dernier numéro, les mises). */
    public void restore(Phase phase, long deadline, int winning, List<Integer> history,
            Map<UUID, Map<RouletteBet, Long>> saved) {
        this.phase = phase;
        this.deadline = deadline;
        this.winning = winning;
        this.history.clear();
        this.history.addAll(history);
        this.bets.clear();
        this.colors.clear();
        saved.forEach((player, own) -> {
            if (!own.isEmpty()) {
                bets.put(player, new LinkedHashMap<>(own));
                giveColor(player);
            }
        });
        if (bets.isEmpty() && this.phase != Phase.RESULT) {
            this.phase = Phase.IDLE;
        } else if (!bets.isEmpty() && this.phase == Phase.IDLE) {
            this.phase = Phase.BETTING;
        }
    }
}
