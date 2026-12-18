package dev.oneforallsurvival.smoking.hookah.client;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Le geste du fumeur qui aspire : le bras monte le bec jusqu'à la bouche. Tout est calculé dans le repère du modèle du
 * joueur (en pixels, y vers le bas, l'avant en -z), pour que le bras, le bec et le bout du fil tombent au même endroit.
 */
final class HookahMouth {

    private static final float ARM_PITCH = -1.5F;
    private static final float ARM_TURN = 0.85F;
    /** Le bas du bec vu depuis l'épaule, dans le repère du bras levé (bec dans la main droite). */
    private static final float END_X = 0.29F;
    private static final float END_Y = 13.08F;
    private static final float END_Z = -1.19F;

    private HookahMouth() {}

    /** L'inclinaison du bras, qui suit la tête sans passer derrière elle. Angles en radians. */
    static float armPitch(float headPitch) {
        return ARM_PITCH + Mth.clamp(headPitch, -0.7F, 0.7F);
    }

    /** La rotation du bras vers la bouche ; {@code side} vaut 1 à droite, -1 à gauche. */
    static float armYaw(float headYaw, int side) {
        return -ARM_TURN * side + Mth.clamp(headYaw, -0.8F, 0.8F);
    }

    /** Le bas du bec, par rapport au cou du modèle, en pixels : là où le fil s'accroche. */
    static Vector3f hoseEnd(float headPitch, float headYaw, int side) {
        return new Vector3f(END_X * side, END_Y, END_Z)
                .rotateX(armPitch(headPitch))
                .rotateY(armYaw(headYaw, side))
                .add(-5.0F * side, 2.0F, 0.0F);
    }
}
