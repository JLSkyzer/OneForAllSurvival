package dev.oneforallsurvival.casino;

import net.minecraft.nbt.CompoundTag;

/**
 * La règle « pas d'avalanche » de l'alerte de trésorerie d'un casino (feature 121), pure (JUnit) : la première alerte
 * part tout de suite, les suivantes sont comptées et regroupées dans un rappel toutes les {@code reminderMillis}, tant que
 * le coffre reste à court ; quand il couvre de nouveau, un dernier message annonce que la trésorerie est rétablie.
 */
public final class AlertState {

    public enum Kind { NONE, FIRST, REMINDER, RECOVERED }

    /** Ce qu'il faut faire : le genre de message et, pour un rappel, combien d'évènements il regroupe. */
    public record Step(Kind kind, int grouped) {
        static final Step NONE = new Step(Kind.NONE, 0);
    }

    private boolean shortNow;
    /** La somme qu'un rachat refusé a demandée : le coffre doit au moins la couvrir pour être « rétabli ». */
    private long refusedNeed;
    private long lastSentAt = Long.MIN_VALUE;
    private int suppressed;

    public boolean isShort() {
        return shortNow;
    }

    public long refusedNeed() {
        return refusedNeed;
    }

    public int suppressed() {
        return suppressed;
    }

    /** Un évènement de manque (rachat refusé, jetons au-dessus du coffre). */
    public Step onShortage(long now, long need) {
        refusedNeed = Math.max(refusedNeed, Math.max(0L, need));
        if (!shortNow) {
            shortNow = true;
            lastSentAt = now;
            suppressed = 0;
            return new Step(Kind.FIRST, 0);
        }
        suppressed++;
        return Step.NONE;
    }

    /** Le rappel groupé, s'il est dû : au moins un évènement tu depuis le dernier message et le délai écoulé. */
    public Step onTick(long now, long reminderMillis) {
        if (shortNow && suppressed > 0 && now - lastSentAt >= reminderMillis) {
            int grouped = suppressed;
            suppressed = 0;
            lastSentAt = now;
            return new Step(Kind.REMINDER, grouped);
        }
        return Step.NONE;
    }

    /** Le coffre couvre de nouveau : message de fin, une seule fois. */
    public Step onRecovered() {
        if (!shortNow) {
            return Step.NONE;
        }
        shortNow = false;
        refusedNeed = 0L;
        suppressed = 0;
        return new Step(Kind.RECOVERED, 0);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("short", shortNow);
        tag.putLong("need", refusedNeed);
        tag.putLong("sent", lastSentAt);
        tag.putInt("quiet", suppressed);
        return tag;
    }

    static AlertState load(CompoundTag tag) {
        AlertState state = new AlertState();
        state.shortNow = tag.getBoolean("short");
        state.refusedNeed = tag.getLong("need");
        state.lastSentAt = tag.contains("sent") ? tag.getLong("sent") : Long.MIN_VALUE;
        state.suppressed = tag.getInt("quiet");
        return state;
    }
}
