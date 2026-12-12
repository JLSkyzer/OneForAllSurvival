package dev.oneforallsurvival.hospital.surgery;

import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Un type d'opération, en données ({@code data/<ns>/hospital/operations/<nom>.json}) : le mal qu'il traite, la suite
 * d'instruments à manier dans l'ordre (un même instrument peut y revenir) et, au besoin, ce qu'un mauvais instrument
 * coûte à la place du réglage {@code operationWrongCost}.
 *
 * @param id        l'identifiant, d'après le nom du fichier
 * @param treats    le mal traité
 * @param steps     les objets à manier, dans l'ordre (jamais vide)
 * @param wrongCost points de vie perdus par un mauvais instrument, ou nul pour le réglage du serveur
 */
public record OperationType(ResourceLocation id, Treats treats, List<ResourceLocation> steps,
        @Nullable Float wrongCost) {

    /** Le mal qu'une opération traite ; l'ordre est celui de l'urgence (la première proposée). */
    public enum Treats {
        INTERNAL_BLEEDING,
        OPEN_FRACTURE,
        SEVERE_INFECTION;

        /** Cette blessure est-elle de celles qu'on opère ainsi ? */
        public boolean matches(Wound wound) {
            return switch (this) {
                case INTERNAL_BLEEDING -> wound.kind() == WoundKind.BLEED_INTERNAL;
                case OPEN_FRACTURE -> wound.kind() == WoundKind.FRACTURE && (wound.a() & FractureRules.OPEN) != 0;
                case SEVERE_INFECTION -> InfectionRules.stage(wound)
                        .map(stage -> stage == InfectionRules.Stage.SEVERE).orElse(false);
            };
        }

        /** Le nom des données ({@code internal_bleeding}). */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Optional<Treats> named(String name) {
            for (Treats treats : values()) {
                if (treats.key().equals(name)) {
                    return Optional.of(treats);
                }
            }
            return Optional.empty();
        }
    }

    public OperationType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(treats, "treats");
        steps = List.copyOf(steps);
        if (steps.isEmpty()) {
            throw new IllegalArgumentException(id + " : aucune étape");
        }
        if (wrongCost != null && (!Float.isFinite(wrongCost) || wrongCost < 0f)) {
            throw new IllegalArgumentException(id + " : coût d'erreur invalide : " + wrongCost);
        }
    }

    /** La clé de traduction de son nom. */
    public String nameKey() {
        return "operation.oneforallsurvival." + id.getPath();
    }
}
