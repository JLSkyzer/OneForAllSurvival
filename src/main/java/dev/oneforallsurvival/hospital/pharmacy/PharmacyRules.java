package dev.oneforallsurvival.hospital.pharmacy;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Les règles de la pesée, sans rien du jeu : ce qu'il y a dans les cases contre la composition d'une famille. */
public final class PharmacyRules {

    public enum Match {
        /** Tout y est (le surplus reste dans les cases). */
        OK,
        /** Il manque un ingrédient, ou sa quantité. */
        MISSING,
        /** Une case porte un objet qui n'est pas de la composition. */
        WRONG
    }

    /** Ce qu'une case contient : l'objet, ses tags, le nombre (0 : case vide). */
    public record Content(ResourceLocation item, Set<ResourceLocation> tags, int count) {}

    private PharmacyRules() {}

    private static boolean fits(PharmacyData.Ingredient ingredient, Content content) {
        return ingredient.item() != null ? ingredient.item().equals(content.item())
                : content.tags().contains(ingredient.tag());
    }

    public static Match matches(PharmacyData.Family family, List<Content> slots) {
        for (Content content : slots) {
            if (content.count() > 0 && family.ingredients().stream().noneMatch(i -> fits(i, content))) {
                return Match.WRONG;
            }
        }
        for (PharmacyData.Ingredient ingredient : family.ingredients()) {
            int found = slots.stream().filter(c -> c.count() > 0 && fits(ingredient, c)).mapToInt(Content::count).sum();
            if (found < ingredient.count()) {
                return Match.MISSING;
            }
        }
        return Match.OK;
    }

    /**
     * La famille que ces cases composent ; quand plusieurs conviennent (le pavot est aussi une fleur), la plus exigeante,
     * puis la première des données.
     */
    public static Optional<PharmacyData.Family> find(List<PharmacyData.Family> families, List<Content> slots) {
        PharmacyData.Family best = null;
        int most = 0;
        for (PharmacyData.Family family : families) {
            int total = family.ingredients().stream().mapToInt(PharmacyData.Ingredient::count).sum();
            if (total > most && matches(family, slots) == Match.OK) {
                best = family;
                most = total;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Combien sortir de chaque case pour une pesée de cette famille (les cases doivent convenir). */
    public static int[] take(PharmacyData.Family family, List<Content> slots) {
        int[] taken = new int[slots.size()];
        for (PharmacyData.Ingredient ingredient : family.ingredients()) {
            int left = ingredient.count();
            for (int i = 0; i < slots.size() && left > 0; i++) {
                Content content = slots.get(i);
                int free = content.count() - taken[i];
                if (free > 0 && fits(ingredient, content)) {
                    int n = Math.min(left, free);
                    taken[i] += n;
                    left -= n;
                }
            }
        }
        return taken;
    }
}
