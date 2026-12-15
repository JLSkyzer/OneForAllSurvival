package dev.oneforallsurvival.farm.cellar;

import net.minecraft.util.StringRepresentable;

/** Ce que fait un poste de la cave : rien, il travaille (couvercle fermé), ou un produit fini l'attend. */
public enum CellarState implements StringRepresentable {
    IDLE("idle"),
    WORKING("working"),
    READY("ready");

    private final String key;

    CellarState(String key) {
        this.key = key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }
}
