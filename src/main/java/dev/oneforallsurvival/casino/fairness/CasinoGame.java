package dev.oneforallsurvival.casino.fairness;

import java.util.Locale;
import javax.annotation.Nullable;

/** Les quatre jeux du casino que le gérant peut truquer (lot C8, feature 122) ; l'identifiant est sauvegardé et envoyé. */
public enum CasinoGame {
    ROULETTE, BLACKJACK, DICE, SLOTS;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Clé de traduction du nom du jeu. */
    public String nameKey() {
        return "gui.oneforallsurvival.casino.fair.game." + id();
    }

    /** Le duel de dés n'a pas de banque : « en faveur du casino » est sans objet (cahier du casino, feature 122). */
    public boolean allows(RigSetting.Mode mode) {
        return this != DICE || mode != RigSetting.Mode.HOUSE;
    }

    @Nullable
    public static CasinoGame byId(String id) {
        for (CasinoGame game : values()) {
            if (game.id().equals(id)) {
                return game;
            }
        }
        return null;
    }
}
