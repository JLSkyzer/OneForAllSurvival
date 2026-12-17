package dev.oneforallsurvival.casino.fairness;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Le rapport du contrôleur d'équité (cahier du casino, feature 123) : le réglage et son historique sur 30 jours, les chiffres
 * des 500 dernières parties avec leur verdict, et les joueurs qui gagnent trop. Il voyage en NBT (écran, procès-verbal).
 */
public record FairReport(String casino, CasinoGame game, String position, long time, String officer, String caseNumber,
        RigSetting setting, String setBy, long setAt, List<Line> history, int rounds, long stake, long paid, double expected,
        double z, FairMath.Verdict verdict, List<Winner> winners) {

    /** Un changement listé ; {@code removedGame} : sur un jeu du même genre du même casino, retiré depuis. */
    public record Line(long time, String who, RigSetting setting, String note, boolean removedGame) {}

    /** Un joueur dont les gains sortent nettement de la normale ({@code name} vide : masqué). */
    public record Winner(UUID id, String name, int rounds, long stake, long paid, double z) {}

    /** Au plus ce nombre de changements dans le rapport (le compte total reste juste par les plus récents d'abord). */
    public static final int MAX_HISTORY = 40;
    public static final int MAX_WINNERS = 5;

    /** Le taux de retour réel, en pour cent (0 sans mise). */
    public double returnPercent() {
        return stake <= 0L ? 0.0D : 100.0D * paid / stake;
    }

    /** Le taux normal, en pour cent ; négatif s'il dépend de la façon de jouer. */
    public double normalPercent() {
        return expected < 0.0D || stake <= 0L ? -1.0D : 100.0D * expected / stake;
    }

    public static FairReport of(FairBook book, List<FairBook> removed, String position, long time, String officer) {
        RigSetting setting = book.setting();
        String setBy = "";
        long setAt = 0L;
        List<Line> history = new ArrayList<>();
        for (FairBook.Change c : book.changes()) {
            if (c.setting().equals(setting)) {
                setBy = c.whoName();
                setAt = c.time();
            }
            add(history, c, false, time);
        }
        for (FairBook old : removed) {
            old.changes().forEach(c -> add(history, c, true, time));
        }
        history.sort(Comparator.comparingLong(Line::time).reversed());
        List<Line> listed = shortened(history);

        long stake = 0L;
        long paid = 0L;
        double expected = 0.0D;
        boolean known = true;
        FairMath.Score total = FairMath.Score.ZERO;
        FairMath.Score reels = FairMath.Score.ZERO;
        Map<UUID, Tally> players = new LinkedHashMap<>();
        List<FairBook.Played> played = book.rounds();
        for (FairBook.Played round : played) {
            stake += round.stake();
            paid += round.paid();
            known &= round.expected() >= 0.0D;
            expected += round.expected();
            total = total.plus(new FairMath.Score(round.dev(), round.var()));
            reels = reels.plus(new FairMath.Score(round.reelDev(), round.reelVar()));
            for (FairBook.Part part : round.parts()) {
                players.computeIfAbsent(part.id(), id -> new Tally()).add(part);
            }
        }
        List<Winner> winners = new ArrayList<>();
        players.forEach((id, t) -> {
            double z = t.score.z();
            if (t.rounds >= FairMath.MIN_PLAYER_ROUNDS && z >= FairMath.WINNER_Z) {
                winners.add(new Winner(id, t.name, t.rounds, t.stake, t.paid, z));
            }
        });
        winners.sort(Comparator.comparingDouble(Winner::z).reversed());
        total = FairMath.strongest(total, reels);
        return new FairReport(book.casino, book.game, position, time, officer, "", setting, setBy, setAt, listed,
                played.size(), stake, paid, known ? expected : -1.0D, total.z(),
                FairMath.verdict(total, played.size()),
                winners.size() > MAX_WINNERS ? new ArrayList<>(winners.subList(0, MAX_WINNERS)) : winners);
    }

    /**
     * Les changements les plus récents, plus le dernier emploi de chaque réglage truqué plus ancien : enchaîner les changements
     * ne fait pas sortir une triche du rapport.
     */
    private static List<Line> shortened(List<Line> history) {
        if (history.size() <= MAX_HISTORY) {
            return history;
        }
        List<Line> kept = new ArrayList<>(history.subList(0, MAX_HISTORY));
        Set<RigSetting> seen = new HashSet<>();
        kept.forEach(line -> seen.add(line.setting()));
        for (Line line : history.subList(MAX_HISTORY, history.size())) {
            if (line.setting().rigged() && seen.add(line.setting())) {
                kept.add(line);
            }
        }
        return kept;
    }

    private static void add(List<Line> history, FairBook.Change c, boolean removedGame, long now) {
        if (now - c.time() <= FairBook.CHANGES_KEPT_MILLIS) {
            history.add(new Line(c.time(), c.whoName(), c.setting(), c.note(), removedGame));
        }
    }

    private static final class Tally {
        private String name = "";
        private int rounds;
        private long stake;
        private long paid;
        private FairMath.Score score = FairMath.Score.ZERO;

        private void add(FairBook.Part part) {
            // Le dernier nom vu à visage découvert.
            if (!part.name().isEmpty()) {
                name = part.name();
            }
            rounds++;
            stake += part.stake();
            paid += part.paid();
            score = score.plus(new FairMath.Score(part.dev(), part.var()));
        }
    }

    public FairReport sealed(String number) {
        return new FairReport(casino, game, position, time, officer, number, setting, setBy, setAt, history, rounds, stake,
                paid, expected, z, verdict, winners);
    }

    // --- NBT ---------------------------------------------------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("casino", casino);
        tag.putString("game", game.id());
        tag.putString("pos", position);
        tag.putLong("t", time);
        tag.putString("officer", officer);
        tag.putString("case", caseNumber);
        tag.put("setting", setting.toTag());
        tag.putString("setBy", setBy);
        tag.putLong("setAt", setAt);
        ListTag list = new ListTag();
        for (Line line : history) {
            CompoundTag one = line.setting().toTag();
            one.putLong("t", line.time());
            one.putString("who", line.who());
            one.putString("note", line.note());
            one.putBoolean("gone", line.removedGame());
            list.add(one);
        }
        tag.put("history", list);
        tag.putInt("rounds", rounds);
        tag.putLong("stake", stake);
        tag.putLong("paid", paid);
        tag.putDouble("expected", expected);
        tag.putDouble("z", z);
        tag.putString("verdict", verdict.name());
        ListTag who = new ListTag();
        for (Winner w : winners) {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", w.id());
            one.putString("name", w.name());
            one.putInt("rounds", w.rounds());
            one.putLong("stake", w.stake());
            one.putLong("paid", w.paid());
            one.putDouble("z", w.z());
            who.add(one);
        }
        tag.put("winners", who);
        return tag;
    }

    /** Nul si la pile ne porte pas un rapport lisible. */
    @javax.annotation.Nullable
    public static FairReport fromTag(CompoundTag tag) {
        CasinoGame game = CasinoGame.byId(tag.getString("game"));
        if (game == null) {
            return null;
        }
        List<Line> history = new ArrayList<>();
        for (Tag raw : tag.getList("history", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            history.add(new Line(one.getLong("t"), one.getString("who"), RigSetting.fromTag(one), one.getString("note"),
                    one.getBoolean("gone")));
        }
        List<Winner> winners = new ArrayList<>();
        for (Tag raw : tag.getList("winners", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            if (one.hasUUID("id")) {
                winners.add(new Winner(one.getUUID("id"), one.getString("name"), one.getInt("rounds"),
                        one.getLong("stake"), one.getLong("paid"), one.getDouble("z")));
            }
        }
        return new FairReport(tag.getString("casino"), game, tag.getString("pos"), tag.getLong("t"),
                tag.getString("officer"), tag.getString("case"), RigSetting.fromTag(tag.getCompound("setting")),
                tag.getString("setBy"), tag.getLong("setAt"), history, tag.getInt("rounds"), tag.getLong("stake"),
                tag.getLong("paid"), tag.getDouble("expected"), tag.getDouble("z"),
                RigSetting.parse(FairMath.Verdict.class, tag.getString("verdict"), FairMath.Verdict.TOO_FEW), winners);
    }
}
