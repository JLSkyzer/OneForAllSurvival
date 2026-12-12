package dev.oneforallsurvival.hospital.surgery;

import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.Wound;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** Les règles pures de l'opération (lot M5, tâche 9) : l'ordre des instruments, le coût d'une erreur, quoi opérer. */
public final class OperationRules {

    /** Ce que fait un instrument présenté à une étape. */
    public enum StepResult { RIGHT, WRONG, DONE, NOT_AN_INSTRUMENT }

    /** Une opération que les blessures d'un patient demandent, et la partie à opérer. */
    public record Need(OperationType type, EnumPlayerPart part) {}

    private OperationRules() {}

    /**
     * L'instrument présenté à l'étape {@code index} (à compter de zéro) : {@code DONE} si c'est le bon et le dernier,
     * {@code RIGHT} si c'est le bon, {@code WRONG} sinon (même s'il vient plus tard). Sans instrument (nul),
     * {@code NOT_AN_INSTRUMENT} : rien ne compte.
     *
     * @throws IllegalArgumentException si l'étape n'existe pas
     */
    public static StepResult step(OperationType type, int index, @Nullable ResourceLocation instrument) {
        if (index < 0 || index >= type.steps().size()) {
            throw new IllegalArgumentException(type.id() + " : pas d'étape " + index);
        }
        if (instrument == null) {
            return StepResult.NOT_AN_INSTRUMENT;
        }
        if (!type.steps().get(index).equals(instrument)) {
            return StepResult.WRONG;
        }
        return index == type.steps().size() - 1 ? StepResult.DONE : StepResult.RIGHT;
    }

    /**
     * Les points de partie qu'une erreur retire à une partie qui en a {@code partHealth} : au plus {@code wrongCost},
     * et jamais de quoi la faire descendre sous {@code floor}. Zéro pour une partie au plancher ou dessous.
     */
    public static float cost(float partHealth, float floor, float wrongCost) {
        return Math.max(0f, Math.min(wrongCost, partHealth - floor));
    }

    /**
     * Les opérations que ces blessures demandent, une par type, dans l'ordre des types (le plus urgent d'abord) : la
     * première blessure du type, de la tête aux pieds de First Aid, est celle qu'on opère.
     */
    public static List<Need> needed(List<Wound> wounds, List<OperationType> types) {
        List<Need> out = new ArrayList<>();
        for (OperationType type : types) {
            wounds.stream().filter(type.treats()::matches).map(Wound::part).min(Comparator.naturalOrder())
                    .ifPresent(part -> out.add(new Need(type, part)));
        }
        return out;
    }

    /**
     * La partie la plus touchée (vie la plus basse au regard de son maximum) parmi celles qui peuvent encore perdre :
     * la tête et le torse gardent {@code criticalFloor}, les autres peuvent descendre à zéro.
     */
    public static Optional<EnumPlayerPart> worstPart(List<PartState> parts, float criticalFloor) {
        EnumPlayerPart worst = null;
        float lowest = Float.MAX_VALUE;
        for (PartState part : parts) {
            float floor = floorOf(part.part(), criticalFloor);
            float ratio = part.current() / part.max();
            if (part.current() > floor && ratio < lowest) {
                worst = part.part();
                lowest = ratio;
            }
        }
        return Optional.ofNullable(worst);
    }

    /** Le plancher propre à une partie : celui des parties qui tuent (tête, torse), zéro ailleurs. */
    public static float floorOf(EnumPlayerPart part, float criticalFloor) {
        return part == EnumPlayerPart.HEAD || part == EnumPlayerPart.BODY ? criticalFloor : 0f;
    }
}
