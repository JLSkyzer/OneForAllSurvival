package dev.oneforallsurvival.smoking.hookah;

import net.minecraft.world.phys.Vec3;

/**
 * Les trois chichas : combien de tuyaux, combien de tabac à chicha par charge (avec un charbon de bois) et combien de
 * bouffées elle donne, partagées entre les fumeurs.
 */
public enum HookahKind {
    /** La petite (feature 124) : un tuyau, à l'avant. */
    SINGLE(1, 1, 30),
    /** Deux prises opposées. */
    DOUBLE(2, 2, 60),
    /** La grande (feature 139) : une prise par face. */
    GRAND(4, 2, 100);

    private final int hoses;
    private final int tobacco;
    private final int puffs;

    HookahKind(int hoses, int tobacco, int puffs) {
        this.hoses = hoses;
        this.tobacco = tobacco;
        this.puffs = puffs;
    }

    public int hoses() {
        return hoses;
    }

    public int tobacco() {
        return tobacco;
    }

    public int puffs() {
        return puffs;
    }

    /** De combien de quarts de tour (sens horaire vu de dessus, depuis l'avant du bloc) la prise est tournée. */
    public int quarterTurns(int outlet) {
        return this == DOUBLE ? outlet * 2 : outlet;
    }

    /** Hauteur des prises, en blocs depuis le bas. */
    public double outletHeight() {
        return this == GRAND ? 0.80D : 0.52D;
    }

    /** Hauteur du dessus du charbon. */
    public double coalHeight() {
        return this == GRAND ? 1.50D : 0.94D;
    }

    /** La hauteur du bloc : la grande dépasse le cube. */
    public double height() {
        return this == GRAND ? 1.5D : 0.94D;
    }

    /**
     * Le bout de la prise, dans le repère du bloc (0 à 1), pour un bloc tourné de {@code facingTurns} quarts de tour
     * depuis le nord.
     */
    public Vec3 outlet(int outlet, int facingTurns) {
        int turns = Math.floorMod(quarterTurns(outlet) + facingTurns, 4);
        double reach = 0.17D;
        double x = turns == 1 ? reach : turns == 3 ? -reach : 0.0D;
        double z = turns == 0 ? -reach : turns == 2 ? reach : 0.0D;
        return new Vec3(0.5D + x, outletHeight(), 0.5D + z);
    }
}
