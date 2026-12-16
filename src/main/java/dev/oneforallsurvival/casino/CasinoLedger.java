package dev.oneforallsurvival.casino;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * Le registre d'un casino (feature 117) : ventes et rachats de jetons, dépôts et retraits, pose et retrait du coffre,
 * statuts, lancers des jeux et alertes de trésorerie. Il vit avec le compte, dans le même fichier de données du monde.
 * Les plus anciennes lignes tombent au-delà du plafond donné à {@link #add}.
 */
public final class CasinoLedger {

    public enum Kind {
        /** Jetons vendus : montant en cuivres payés, détail = unités de jeton. */
        SALE,
        /** Jetons rachetés : montant en cuivres payés par le coffre, détail = unités de jeton. */
        BUYBACK,
        /** Rachat refusé faute de pièces : montant en cuivres manquants. */
        REFUSED,
        DEPOSIT, WITHDRAW, PLACED, REMOVED, STATUS_ADDED, STATUS_REMOVED,
        /** Un lancer d'un jeu : montant = unités payées, détail = table, numéro, unités misées. */
        ROUND,
        /** Alerte de trésorerie envoyée. */
        ALERT,
        /** Trésorerie rétablie. */
        RECOVERED
    }

    public static final int PAGE_SIZE = 10;
    private static final int MAX_NAME = 32;
    private static final int MAX_DETAIL = 200;

    /** @param actor qui a agi, ou nul (alerte, jeu) ; @param amount un montant, selon le genre. */
    public record Line(long epochMillis, @Nullable UUID actor, String actorName, Kind kind, long amount, String detail) {
        public Line {
            actorName = clip(actorName, MAX_NAME);
            detail = clip(detail, MAX_DETAIL);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("t", epochMillis);
            if (actor != null) {
                tag.putUUID("who", actor);
            }
            tag.putString("name", actorName);
            tag.putString("kind", kind.name());
            tag.putLong("sum", amount);
            tag.putString("why", detail);
            return tag;
        }

        @Nullable
        static Line load(CompoundTag tag) {
            Kind kind;
            try {
                kind = Kind.valueOf(tag.getString("kind").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
            return new Line(tag.getLong("t"), tag.hasUUID("who") ? tag.getUUID("who") : null, tag.getString("name"),
                    kind, tag.getLong("sum"), tag.getString("why"));
        }
    }

    private static String clip(@Nullable String text, int max) {
        String value = text == null ? "" : text;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private final ArrayDeque<Line> lines = new ArrayDeque<>();

    public void add(Line line, int maxLines) {
        lines.addLast(line);
        while (lines.size() > Math.max(1, maxLines)) {
            evictOne();
        }
    }

    /** Les traces de gestion (retrait, pose, statut) ne tombent qu'après toutes les lignes de mouvement : un va-et-vient de jetons ne les efface pas. */
    private void evictOne() {
        java.util.Iterator<Line> it = lines.iterator();
        while (it.hasNext()) {
            Kind kind = it.next().kind();
            if (kind == Kind.SALE || kind == Kind.BUYBACK || kind == Kind.REFUSED || kind == Kind.ROUND
                    || kind == Kind.ALERT || kind == Kind.RECOVERED) {
                it.remove();
                return;
            }
        }
        lines.removeFirst();
    }

    public int size() {
        return lines.size();
    }

    public int pageCount() {
        return Math.max(1, (lines.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Une page, la plus récente d'abord. */
    public List<Line> page(int page) {
        List<Line> out = new ArrayList<>(PAGE_SIZE);
        if (page < 0) {
            return out;
        }
        long skip = (long) page * PAGE_SIZE;
        Iterator<Line> newestFirst = lines.descendingIterator();
        for (long i = 0; i < skip && newestFirst.hasNext(); i++) {
            newestFirst.next();
        }
        while (out.size() < PAGE_SIZE && newestFirst.hasNext()) {
            out.add(newestFirst.next());
        }
        return out;
    }

    /** Les {@code max} dernières lignes d'un genre, la plus récente d'abord. */
    public List<Line> latest(Kind kind, int max) {
        List<Line> out = new ArrayList<>();
        Iterator<Line> newestFirst = lines.descendingIterator();
        while (out.size() < max && newestFirst.hasNext()) {
            Line line = newestFirst.next();
            if (line.kind() == kind) {
                out.add(line);
            }
        }
        return out;
    }

    public ListTag save() {
        ListTag list = new ListTag();
        for (Line line : lines) {
            list.add(line.save());
        }
        return list;
    }

    public static CasinoLedger load(ListTag list) {
        CasinoLedger ledger = new CasinoLedger();
        for (int i = 0; i < list.size(); i++) {
            Line line = Line.load(list.getCompound(i));
            if (line != null) {
                ledger.lines.addLast(line);
            }
        }
        return ledger;
    }
}
