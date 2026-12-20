package dev.oneforallsurvival.medical;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Ce que fait un objet de soin, d'après ses données ({@code data/<ns>/medical_items/*.json}) et son tag de niveau.
 *
 * @param item        l'objet
 * @param level       premiers secours ou soin médical (tag)
 * @param heal        points rendus à la partie soignée, en points de partie de First Aid (une partie ordinaire en a 4) ;
 *                    les soins de Medical Remedies, donnés en vie vanilla, y sont écrits convertis
 *                    ({@link CareRules#fromVanilla})
 * @param useTicks    durée du geste
 * @param capFraction plafond des premiers secours, en fraction du maximum de la partie (1 pour un soin médical)
 * @param effects     effets donnés au patient
 * @param clears      effets retirés au patient
 * @param ownFlow     vrai si le mod soigne par son propre chemin (objet de Medical Remedies ou du mod, qui vise ce
 *                    que le joueur regarde accroupi) ; faux si l'objet garde son geste à lui (écran de First Aid sur
 *                    soi, fiole bue, gestes d'Hospitals)
 * @param returns     l'objet rendu au soignant après un usage (seringue vide, flacon), ou nul (tâche 4)
 * @param treats      les blessures durables que l'objet traite (lot M4), vide pour un soin de vie seule
 */
public record CareItem(ResourceLocation item, CareLevel level, float heal, int useTicks, float capFraction,
        List<EffectGrant> effects, List<ResourceLocation> clears, boolean ownFlow, @Nullable ResourceLocation returns,
        java.util.Set<CareTreat> treats) {

    public CareItem {
        effects = List.copyOf(effects);
        clears = List.copyOf(clears);
        treats = java.util.Set.copyOf(treats);
    }

    /**
     * Le même objet entre les mains d'un médecin : aucun plafond de premiers secours ({@link CareRules#capFor}), et un
     * objet qui arrête le saignement léger arrête aussi le grave ({@link BleedingRules#treatsFor}).
     */
    public CareItem forHands(boolean doctorHands) {
        float cap = CareRules.capFor(capFraction, doctorHands);
        java.util.Set<CareTreat> treated = BleedingRules.treatsFor(treats, doctorHands);
        return cap == capFraction && treated == treats ? this : new CareItem(item, level, heal, useTicks, cap, effects,
                clears, ownFlow, returns, treated);
    }

    /** Un effet donné : identifiant, durée en tics, niveau (0 = I). */
    /** L'objet donne ou retire-t-il au moins un effet ? */
    public boolean hasEffects() {
        return !effects.isEmpty() || !clears.isEmpty();
    }

    /**
     * Un soin chiffré, ou qui traite une blessure d'une partie, fait choisir une partie ; un objet à effets seuls
     * (collyre) agit sur tout le corps.
     */
    public boolean choosesPart() {
        return heal > 0f || !treats.isEmpty();
    }

    public record EffectGrant(ResourceLocation effect, int ticks, int amplifier) {
    }
}
