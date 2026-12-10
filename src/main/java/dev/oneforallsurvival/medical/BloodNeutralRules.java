package dev.oneforallsurvival.medical;

import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

/**
 * Le groupe sanguin n'existe pas (lot M3, tâche 5) : tout le monde porte le même, et toute poche convient. Règles
 * pures de {@link BloodNeutral}.
 */
public final class BloodNeutralRules {

    /** Les huit groupes d'Hospitals, tels qu'il les écrit dans la variable du joueur. */
    public static final List<String> TYPES = List.of("O-", "O+", "A-", "A+", "B-", "B+", "AB-", "AB+");
    /** Le groupe de tout le monde, jamais montré. */
    public static final String CANONICAL = "O-";

    private static final List<String> BAGS = TYPES.stream().map(BloodNeutralRules::bagId).toList();

    private BloodNeutralRules() {}

    /** Une case de l'inventaire ; {@code tagged} : la pile porte des données (nom donné à l'enclume, par exemple). */
    public record Slot(String item, int count, boolean tagged) {}

    /** L'identifiant de la poche pleine d'un groupe. */
    public static String bagId(String type) {
        String rhesus = type.endsWith("+") ? "positive" : "negative";
        return "hospitals:bloodbag" + type.substring(0, type.length() - 1).toLowerCase(Locale.ROOT) + rhesus;
    }

    /** Une poche pleine, quel que soit son groupe. */
    public static boolean isBag(String item) {
        return BAGS.contains(item);
    }

    /**
     * La case dont le kit de perfusion prendra une poche : une poche commune sans données s'il y en a une (rien à
     * changer), sinon la plus grosse pile de poches, quelle qu'elle soit.
     */
    public static OptionalInt pickBag(List<Slot> slots, String canonicalBag) {
        int best = -1;
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.count() <= 0 || !isBag(slot.item())) {
                continue;
            }
            if (slot.item().equals(canonicalBag) && !slot.tagged()) {
                return OptionalInt.of(i);
            }
            if (best < 0 || slot.count() > slots.get(best).count()) {
                best = i;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }
}
