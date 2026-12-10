package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Les règles pures de l'état des blessures durables : quelle partie accepte quel genre, au plus un état par partie et
 * par famille. Aucune règle de genre (seuils, gravité) : chacun la porte dans ses propres règles. Les listes rendues
 * sont neuves et non modifiables ; l'argument n'est jamais touché.
 */
public final class WoundRules {

    private WoundRules() {}

    /** L'hémorragie interne n'existe qu'au torse, la fracture que sur un membre (bras, jambe, pied). */
    public static boolean allowed(EnumPlayerPart part, WoundKind kind) {
        return switch (kind) {
            case BLEED_INTERNAL -> part == EnumPlayerPart.BODY;
            case FRACTURE -> part != EnumPlayerPart.HEAD && part != EnumPlayerPart.BODY;
            case BLEED_LIGHT, BLEED_SEVERE, INFECTION -> true;
        };
    }

    /** L'état de cette famille sur cette partie, s'il y en a un. */
    public static Optional<Wound> find(List<Wound> wounds, EnumPlayerPart part, WoundKind.Family family) {
        return wounds.stream().filter(w -> w.part() == part && w.kind().family() == family).findFirst();
    }

    /** La liste avec cet état en plus ; vide (rien à changer) s'il est refusé ou si la famille est déjà prise. */
    public static Optional<List<Wound>> add(List<Wound> wounds, Wound wound) {
        if (!allowed(wound.part(), wound.kind())
                || find(wounds, wound.part(), wound.kind().family()).isPresent()) {
            return Optional.empty();
        }
        List<Wound> out = new ArrayList<>(wounds);
        out.add(wound);
        return Optional.of(List.copyOf(out));
    }

    /** La liste où cet état prend la place de celui de sa famille sur sa partie ; vide s'il n'y en a pas ou refusé. */
    public static Optional<List<Wound>> replace(List<Wound> wounds, Wound wound) {
        Optional<Wound> old = find(wounds, wound.part(), wound.kind().family());
        if (old.isEmpty() || !allowed(wound.part(), wound.kind())) {
            return Optional.empty();
        }
        List<Wound> out = new ArrayList<>(wounds);
        out.set(out.indexOf(old.get()), wound);
        return Optional.of(List.copyOf(out));
    }

    /** La liste sans les états qui répondent au filtre. */
    public static List<Wound> without(List<Wound> wounds, Predicate<Wound> filter) {
        return wounds.stream().filter(filter.negate()).toList();
    }
}
