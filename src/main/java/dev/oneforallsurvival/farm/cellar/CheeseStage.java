package dev.oneforallsurvival.farm.cellar;

import net.minecraft.util.StringRepresentable;

/** L'âge d'une meule : jeune, affinée, vieille. */
public enum CheeseStage implements StringRepresentable {
    YOUNG("young"),
    AGED("aged"),
    OLD("old");

    private final String key;

    CheeseStage(String key) {
        this.key = key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }
}
