package dev.oneforallsurvival.casino.slots;

import java.util.Locale;

/**
 * Les sept symboles des rouleaux de la machine à sous (cahier du casino, feature 120). L'ordre est celui de la planche
 * dessinée ({@code textures/gui/casino_slots.png}, une case par symbole) : ne pas le changer sans refaire la planche.
 * {@link #PLUM} (la prune) est le symbole vide : il ne paie jamais, et c'est son poids que le serveur règle pour atteindre
 * le taux de retour demandé ({@link SlotOdds}).
 */
public enum SlotSymbol {
    CHERRY, LEMON, BELL, BAR, SEVEN, DIAMOND, PLUM;

    public int id() {
        return ordinal();
    }

    /** Fin de la clé de langue du symbole. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static SlotSymbol byId(int id) {
        SlotSymbol[] all = values();
        return id >= 0 && id < all.length ? all[id] : PLUM;
    }
}
