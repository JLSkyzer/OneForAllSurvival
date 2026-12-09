package dev.oneforallsurvival.police;

import ichttt.mods.firstaid.api.CapabilityExtendedHealthSystem;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import net.minecraft.world.entity.player.Player;

/**
 * Toute la référence à First Aid de la matraque. Cette classe n'est atteinte que derrière
 * {@code ModList.get().isLoaded("firstaid")} : sans First Aid, elle n'est jamais chargée. First Aid tue un joueur dès que
 * sa tête ou son torse tombe à zéro, quelle que soit sa vie totale.
 */
final class BatonFirstAid {

    /** Point de membre que la tête et le torse gardent toujours (même règle que la clôture). */
    static final float LIMB_MARGIN = 1.0f;

    private BatonFirstAid() {}

    /** La vie, en points de membre, du plus faible entre la tête et le torse ; {@code NaN} sans modèle de corps. */
    static float weakestCriticalLimb(Player player) {
        AbstractPlayerDamageModel model = player.getCapability(CapabilityExtendedHealthSystem.INSTANCE).orElse(null);
        if (model == null) {
            return Float.NaN;
        }
        return Math.min(model.HEAD.currentHealth, model.BODY.currentHealth);
    }
}
