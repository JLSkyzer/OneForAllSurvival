package dev.oneforallsurvival.farm.cellar;

import net.minecraft.util.StringRepresentable;

/**
 * Les deux postes de la cave de l'agriculteur : le tonneau de fermentation (jusqu'à trois ingrédients, quatre cases de
 * sortie : le produit et les récipients rendus) et la presse à fromage (une case d'entrée, une de sortie). Les deux
 * lisent le même type de recette, filtré par le poste.
 */
public enum CellarStation implements StringRepresentable {
    BARREL("barrel", 3, 4),
    PRESS("press", 1, 1);

    private final String key;
    private final int inputs;
    private final int outputs;

    CellarStation(String key, int inputs, int outputs) {
        this.key = key;
        this.inputs = inputs;
        this.outputs = outputs;
    }

    /** Le nom dans le JSON des recettes (champ {@code station}). */
    @Override
    public String getSerializedName() {
        return key;
    }

    public int inputs() {
        return inputs;
    }

    public int outputs() {
        return outputs;
    }

    /** Le total de cases du poste : entrées d'abord, puis sorties. */
    public int slots() {
        return inputs + outputs;
    }

    public static CellarStation byKey(String key) {
        for (CellarStation station : values()) {
            if (station.key.equals(key)) {
                return station;
            }
        }
        throw new IllegalArgumentException("poste inconnu : " + key);
    }
}
