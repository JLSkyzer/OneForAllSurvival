package dev.oneforallsurvival.casino.slots;

import java.util.UUID;
import java.util.function.IntUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;

/**
 * L'état d'une machine à sous (cahier du casino, feature 120), sans rien du monde : ses bornes de mise, sa cagnotte, la mise en
 * train de tourner et les cases où les rouleaux sont arrêtés. Tout s'écrit en données du monde ({@link #toTag}) : une machine qui
 * tourne au moment d'un arrêt du serveur finit son tour au redémarrage et paie.
 *
 * <p><b>Un tour.</b> Le joueur tire le levier avec une mise : sa part pour le jackpot (par mille de la mise) entre dans la
 * cagnotte, le serveur tire les trois symboles ({@link #drawSymbols}, le seul endroit où le hasard décide, où le lot de la triche
 * se branchera), la table de gains ({@link SlotPaytable}) donne le multiple ou le jackpot, et tout est noté dans {@link Spin}. Les
 * rouleaux s'animent ensuite sans rien décider. Le paiement a lieu à la fin du tour ({@link #settle}).
 *
 * <p><b>La cagnotte</b> est une réserve de la machine, comptée en millièmes de jeton pour que 2 % d'une petite mise ne se perdent
 * pas. Elle ne se perd jamais : tout ce qui y entre sort au jackpot, au prorata de la mise (toute mise d'au moins
 * {@code fullStake} jetons gagne la cagnotte entière, une mise plus petite en proportion : c'est ce qui rend le taux de retour
 * égal pour toutes les mises). Le reste d'une cagnotte partiellement payée y reste, et elle ne descend jamais sous le montant de départ (ce
 * montant est offert par la maison, hors du taux de retour).
 */
public final class SlotMachine {

    public enum Phase { IDLE, SPINNING }

    public enum Placement { OK, BUSY, BELOW_MIN, ABOVE_MAX }

    /** Les réglages d'un tour, lus de la configuration par le serveur. */
    public record Settings(SlotOdds odds, int jackpotPermille, long seedUnits, long fullStakeUnits, int spinTicks,
            int resultTicks) {}

    /** Un tour en cours : tout est décidé au levier. {@code paid} = jetons rendus au joueur, mise non comprise. */
    public record Spin(UUID player, long stake, SlotSymbol[] symbols, int[] stops, long startedAt, int spinTicks,
            int resultTicks, int multiple, boolean jackpot, long paid) {

        public long settleAt() {
            return startedAt + spinTicks + resultTicks;
        }
    }

    /** Le compte d'un tour payé. */
    public record Settlement(UUID player, long staked, long paid, SlotSymbol[] symbols, boolean jackpot, int multiple) {}

    public static final long MILLI = 1_000L;
    /** Plafond de la cagnotte (millièmes de jeton), pour que les produits restent dans un long. */
    public static final long MAX_POOL_MILLI = 1_000_000_000_000L;

    private long min;
    private long max;
    private long poolMilli;
    private final int[] lastStops = new int[SlotReels.REELS];
    @Nullable
    private Spin spin;

    public SlotMachine(long min, long max, long seedUnits) {
        this.min = min;
        this.max = max;
        this.poolMilli = Math.max(0L, seedUnits) * MILLI;
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    public Phase phase() {
        return spin == null ? Phase.IDLE : Phase.SPINNING;
    }

    public long min() {
        return min;
    }

    public long max() {
        return max;
    }

    public void setLimits(long min, long max) {
        this.min = min;
        this.max = max;
    }

    public long poolMilli() {
        return poolMilli;
    }

    /** La cagnotte affichée, en jetons entiers. */
    public long poolUnits() {
        return poolMilli / MILLI;
    }

    public int[] lastStops() {
        return lastStops.clone();
    }

    @Nullable
    public Spin spin() {
        return spin;
    }

    // ---------------------------------------------------------------------------------------------
    // Le tour
    // ---------------------------------------------------------------------------------------------

    public Placement check(long stake) {
        if (spin != null) {
            return Placement.BUSY;
        }
        if (stake < min) {
            return Placement.BELOW_MIN;
        }
        return stake > max ? Placement.ABOVE_MAX : Placement.OK;
    }

    /** Le seul endroit où le hasard décide d'un tour : trois symboles tirés au poids. */
    public static SlotSymbol[] drawSymbols(SlotOdds odds, IntUnaryOperator random) {
        return odds.draw(random);
    }

    /**
     * Le levier : prend la mise, nourrit la cagnotte, tire les symboles et décide du gain. {@code random} est le générateur sûr du
     * serveur (essais : un générateur fixé). Rend le tour, déjà enregistré dans la machine ; vide si la mise est refusée.
     */
    @Nullable
    public Spin pull(UUID player, long stake, long now, Settings settings, IntUnaryOperator random) {
        return pull(player, stake, now, settings, random, odds -> drawSymbols(odds, random));
    }

    /** Comme le précédent, les symboles venant de {@code draw} (la triche des jeux, lot C8). */
    @Nullable
    public Spin pull(UUID player, long stake, long now, Settings settings, IntUnaryOperator random,
            java.util.function.Function<SlotOdds, SlotSymbol[]> draw) {
        if (check(stake) != Placement.OK) {
            return null;
        }
        poolMilli = Math.min(MAX_POOL_MILLI, poolMilli + stake * settings.jackpotPermille());
        SlotSymbol[] symbols = draw.apply(settings.odds());
        int[] stops = new int[SlotReels.REELS];
        for (int i = 0; i < stops.length; i++) {
            stops[i] = SlotReels.stopFor(symbols[i], random);
        }
        SlotPaytable.Win win = SlotPaytable.evaluate(symbols);
        long paid;
        if (win.jackpot()) {
            long share = Math.min(stake, settings.fullStakeUnits());
            paid = poolMilli * share / settings.fullStakeUnits() / MILLI;
            poolMilli -= paid * MILLI;
            poolMilli = Math.max(poolMilli, Math.max(0L, settings.seedUnits()) * MILLI);
        } else {
            paid = stake * win.multiple();
        }
        spin = new Spin(player, stake, symbols, stops, now, settings.spinTicks(), settings.resultTicks(), win.multiple(),
                win.jackpot(), paid);
        return spin;
    }

    /** Le tour a fini de tourner et d'afficher son résultat : il est temps de payer. */
    public boolean settleDue(long now) {
        return spin != null && now >= spin.settleAt();
    }

    /** Clôt le tour : les rouleaux restent sur leurs cases et le compte du tour est rendu. Nul s'il n'y en a pas. */
    @Nullable
    public Settlement settle() {
        if (spin == null) {
            return null;
        }
        Spin done = spin;
        spin = null;
        System.arraycopy(done.stops(), 0, lastStops, 0, SlotReels.REELS);
        return new Settlement(done.player(), done.stake(), done.paid(), done.symbols(), done.jackpot(), done.multiple());
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("min", min);
        tag.putLong("max", max);
        tag.putLong("pool", poolMilli);
        tag.putIntArray("last", lastStops);
        if (spin != null) {
            CompoundTag s = new CompoundTag();
            s.putUUID("player", spin.player());
            s.putLong("stake", spin.stake());
            int[] ids = new int[SlotReels.REELS];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = spin.symbols()[i].id();
            }
            s.putIntArray("symbols", ids);
            s.putIntArray("stops", spin.stops());
            s.putLong("at", spin.startedAt());
            s.putInt("spin", spin.spinTicks());
            s.putInt("result", spin.resultTicks());
            s.putInt("multiple", spin.multiple());
            s.putBoolean("jackpot", spin.jackpot());
            s.putLong("paid", spin.paid());
            tag.put("spin", s);
        }
        return tag;
    }

    public static SlotMachine fromTag(CompoundTag tag, long defaultMin, long defaultMax, long seedUnits) {
        SlotMachine machine = new SlotMachine(tag.contains("min") ? tag.getLong("min") : defaultMin,
                tag.contains("max") ? tag.getLong("max") : defaultMax, seedUnits);
        if (tag.contains("pool")) {
            machine.poolMilli = Math.max(0L, Math.min(MAX_POOL_MILLI, tag.getLong("pool")));
        }
        int[] last = tag.getIntArray("last");
        for (int i = 0; i < Math.min(last.length, SlotReels.REELS); i++) {
            machine.lastStops[i] = Math.floorMod(last[i], SlotReels.length());
        }
        if (tag.contains("spin", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag s = tag.getCompound("spin");
            int[] ids = s.getIntArray("symbols");
            int[] stops = s.getIntArray("stops");
            if (s.hasUUID("player") && ids.length == SlotReels.REELS && stops.length == SlotReels.REELS) {
                SlotSymbol[] symbols = new SlotSymbol[SlotReels.REELS];
                for (int i = 0; i < symbols.length; i++) {
                    symbols[i] = SlotSymbol.byId(ids[i]);
                    stops[i] = Math.floorMod(stops[i], SlotReels.length());
                }
                machine.spin = new Spin(s.getUUID("player"), s.getLong("stake"), symbols, stops, s.getLong("at"),
                        s.getInt("spin"), s.getInt("result"), s.getInt("multiple"), s.getBoolean("jackpot"),
                        s.getLong("paid"));
            }
        }
        return machine;
    }
}
