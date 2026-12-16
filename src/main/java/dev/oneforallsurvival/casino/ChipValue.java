package dev.oneforallsurvival.casino;

import java.util.Optional;
import net.minecraft.world.item.Item;

/** Les trois valeurs de jeton de casino (cahier du casino, feature 111) : 1, 5 et 25 pièces d'argent. */
public enum ChipValue {
    ONE("casino_chip_1", 1L),
    FIVE("casino_chip_5", 5L),
    TWENTY_FIVE("casino_chip_25", 25L);

    private final String id;
    private final long units;

    ChipValue(String id, long units) {
        this.id = id;
        this.units = units;
    }

    /** Identifiant de l'objet, sans l'espace de noms. */
    public String id() {
        return id;
    }

    /** Valeur en « unités de jeton » (une unité = le prix d'un jeton de 1, 1 pièce d'argent par défaut). */
    public long units() {
        return units;
    }

    public Item item() {
        return CasinoRegistry.chipItem(this);
    }

    public static Optional<ChipValue> fromItem(Item item) {
        for (ChipValue value : values()) {
            if (value.item() == item) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
