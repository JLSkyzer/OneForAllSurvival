package dev.oneforallsurvival.medical;

import java.util.Set;

/**
 * La règle pure qui range un dégât dans une nature (lot P4). Les groupes viennent des tags de dégâts
 * {@code oneforallsurvival:nature/*} ; un coup de joueur ({@code melee}) est tranchant avec une arme du tag
 * {@code oneforallsurvival:sharp_weapons}, contondant sinon. Ordre : électricité, projectile, brûlure, chute, puis le coup
 * porté, puis les groupes tranchant et contondant ; rien de reconnu : indéterminée.
 */
public final class NatureRules {

    private NatureRules() {}

    public static WoundNature classify(Set<WoundNature> tagged, boolean melee, boolean sharpItem) {
        for (WoundNature n : new WoundNature[] {WoundNature.ELECTRIC, WoundNature.PROJECTILE, WoundNature.BURN,
                WoundNature.FALL}) {
            if (tagged.contains(n)) {
                return n;
            }
        }
        if (melee) {
            return sharpItem ? WoundNature.SLASHING : WoundNature.BLUNT;
        }
        if (tagged.contains(WoundNature.SLASHING)) {
            return WoundNature.SLASHING;
        }
        return tagged.contains(WoundNature.BLUNT) ? WoundNature.BLUNT : WoundNature.UNKNOWN;
    }
}
