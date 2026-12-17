package dev.oneforallsurvival.casino.fairness;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Ce que le serveur retient d'un jeu du casino : le réglage secret, la trace de ses changements (que le gérant ne peut pas
 * effacer), les 500 dernières parties avec leur écart à un jeu honnête, et le tour de cartes en cours au blackjack.
 */
public final class FairBook {

    /** Les « 500 dernières parties » du cahier. */
    public static final int MAX_ROUNDS = 500;
    public static final int MAX_CHANGES = 500;
    /** La trace est gardée au moins ce temps (le rapport liste 30 jours). */
    public static final long CHANGES_KEPT_MILLIS = 30L * 24L * 3600L * 1000L;

    /** Un changement du réglage : qui, quand, quel sens, quelle force. */
    public record Change(long time, @Nullable UUID who, String whoName, RigSetting setting, String note) {
        CompoundTag toTag() {
            CompoundTag tag = setting.toTag();
            tag.putLong("t", time);
            if (who != null) {
                tag.putUUID("who", who);
            }
            tag.putString("name", whoName);
            tag.putString("note", note);
            return tag;
        }

        static Change fromTag(CompoundTag tag) {
            return new Change(tag.getLong("t"), tag.hasUUID("who") ? tag.getUUID("who") : null, tag.getString("name"),
                    RigSetting.fromTag(tag), tag.getString("note"));
        }
    }

    /** La part d'un joueur dans une partie ; {@code name} vide : il cachait son nom. */
    public record Part(UUID id, String name, long stake, long paid, double dev, double var) {
        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("id", id);
            tag.putString("name", name);
            tag.putLong("in", stake);
            tag.putLong("out", paid);
            tag.putDouble("dev", dev);
            tag.putDouble("var", var);
            return tag;
        }

        static Part fromTag(CompoundTag tag) {
            return new Part(tag.getUUID("id"), tag.getString("name"), tag.getLong("in"), tag.getLong("out"),
                    tag.getDouble("dev"), tag.getDouble("var"));
        }
    }

    /**
     * Une partie payée. {@code expected} : ce qu'un jeu honnête aurait rendu en moyenne pour ces mises, négatif s'il dépend de
     * la façon de jouer (blackjack). {@code dev} : écart de la partie, positif en faveur des joueurs. {@code reelDev} : seconde
     * mesure de la machine à sous (les rouleaux), zéro aux autres jeux.
     */
    public record Played(long time, long stake, long paid, double expected, double dev, double var, List<Part> parts,
            double reelDev, double reelVar) {
        public Played(long time, long stake, long paid, double expected, double dev, double var, List<Part> parts) {
            this(time, stake, paid, expected, dev, var, parts, 0.0D, 0.0D);
        }

        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("t", time);
            tag.putLong("in", stake);
            tag.putLong("out", paid);
            tag.putDouble("mu", expected);
            tag.putDouble("dev", dev);
            tag.putDouble("var", var);
            ListTag list = new ListTag();
            parts.forEach(part -> list.add(part.toTag()));
            tag.put("parts", list);
            tag.putDouble("rdev", reelDev);
            tag.putDouble("rvar", reelVar);
            return tag;
        }

        static Played fromTag(CompoundTag tag) {
            List<Part> parts = new ArrayList<>();
            for (Tag raw : tag.getList("parts", Tag.TAG_COMPOUND)) {
                if (((CompoundTag) raw).hasUUID("id")) {
                    parts.add(Part.fromTag((CompoundTag) raw));
                }
            }
            return new Played(tag.getLong("t"), tag.getLong("in"), tag.getLong("out"), tag.getDouble("mu"),
                    tag.getDouble("dev"), tag.getDouble("var"), parts,
                    tag.getDouble("rdev"), tag.getDouble("rvar"));
        }
    }

    public final String casino;
    public final CasinoGame game;
    private RigSetting setting = RigSetting.NORMAL;
    private boolean removed;
    private final ArrayDeque<Change> changes = new ArrayDeque<>();
    private final ArrayDeque<Played> rounds = new ArrayDeque<>();
    /** Les cartes du tour en cours (blackjack) : le score de chaque joueur, et celui de la banque sous {@code null}. */
    private final Map<UUID, FairMath.Score> cards = new LinkedHashMap<>();
    private FairMath.Score bank = FairMath.Score.ZERO;

    public FairBook(String casino, CasinoGame game) {
        this.casino = casino;
        this.game = game;
    }

    public RigSetting setting() {
        return setting;
    }

    public boolean removed() {
        return removed;
    }

    public List<Change> changes() {
        return new ArrayList<>(changes);
    }

    public List<Played> rounds() {
        return new ArrayList<>(rounds);
    }

    /**
     * Change le réglage et le note. Faux si rien ne change, ou si la trace est pleine de changements de moins de 30 jours
     * (aucune ligne récente n'est jamais effacée ; l'équipe passe outre avec {@code force}).
     */
    public boolean change(RigSetting next, long time, @Nullable UUID who, String whoName, String note, boolean force) {
        if (next.equals(setting)) {
            return false;
        }
        if (changes.size() >= MAX_CHANGES) {
            if (time - changes.peekFirst().time() > CHANGES_KEPT_MILLIS) {
                changes.removeFirst();
            } else if (!force) {
                return false;
            }
        }
        setting = next;
        changes.addLast(new Change(time, who, whoName, next, note));
        return true;
    }

    /** Le jeu est retiré du monde : le réglage revient à la normale, la trace reste. */
    public void retire(long time) {
        change(RigSetting.NORMAL, time, null, "", "removed", true);
        removed = true;
        clearCards();
    }

    public void add(Played round) {
        rounds.addLast(round);
        while (rounds.size() > MAX_ROUNDS) {
            rounds.removeFirst();
        }
    }

    // --- Les cartes du tour de blackjack -----------------------------------------------------------------------------

    /** Note une carte reçue : {@code owner} nul pour la banque. */
    public void card(@Nullable UUID owner, FairMath.Score score) {
        if (owner == null) {
            bank = bank.plus(score);
        } else {
            cards.merge(owner, score, FairMath.Score::plus);
        }
    }

    public FairMath.Score bankCards() {
        return bank;
    }

    public FairMath.Score cardsOf(UUID player) {
        return cards.getOrDefault(player, FairMath.Score.ZERO);
    }

    public void clearCards() {
        cards.clear();
        bank = FairMath.Score.ZERO;
    }

    // --- Sauvegarde --------------------------------------------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("casino", casino);
        tag.putString("game", game.id());
        tag.put("setting", setting.toTag());
        tag.putBoolean("removed", removed);
        ListTag trace = new ListTag();
        changes.forEach(c -> trace.add(c.toTag()));
        tag.put("changes", trace);
        ListTag played = new ListTag();
        rounds.forEach(r -> played.add(r.toTag()));
        tag.put("rounds", played);
        ListTag pending = new ListTag();
        cards.forEach((id, score) -> {
            CompoundTag one = scoreTag(score);
            one.putUUID("id", id);
            pending.add(one);
        });
        tag.put("cards", pending);
        tag.put("bank", scoreTag(bank));
        return tag;
    }

    private static CompoundTag scoreTag(FairMath.Score score) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("dev", score.dev());
        tag.putDouble("var", score.var());
        return tag;
    }

    private static FairMath.Score scoreOf(CompoundTag tag) {
        return new FairMath.Score(tag.getDouble("dev"), tag.getDouble("var"));
    }

    @Nullable
    public static FairBook fromTag(CompoundTag tag) {
        CasinoGame game = CasinoGame.byId(tag.getString("game"));
        if (game == null) {
            return null;
        }
        FairBook book = new FairBook(tag.getString("casino"), game);
        book.setting = RigSetting.fromTag(tag.getCompound("setting"));
        book.removed = tag.getBoolean("removed");
        tag.getList("changes", Tag.TAG_COMPOUND).forEach(raw -> book.changes.addLast(Change.fromTag((CompoundTag) raw)));
        tag.getList("rounds", Tag.TAG_COMPOUND).forEach(raw -> book.rounds.addLast(Played.fromTag((CompoundTag) raw)));
        for (Tag raw : tag.getList("cards", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            if (one.hasUUID("id")) {
                book.cards.put(one.getUUID("id"), scoreOf(one));
            }
        }
        book.bank = scoreOf(tag.getCompound("bank"));
        return book;
    }
}
