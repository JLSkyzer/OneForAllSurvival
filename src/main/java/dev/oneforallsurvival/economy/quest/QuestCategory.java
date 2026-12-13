package dev.oneforallsurvival.economy.quest;

import java.util.Locale;
import java.util.Optional;

/** Les gestes qu'une quête peut demander ; la clé est celle du fichier de données. */
public enum QuestCategory {
    BREAK(TargetKind.BLOCK),
    PLACE(TargetKind.BLOCK),
    KILL(TargetKind.ENTITY),
    HARVEST(TargetKind.BLOCK),
    FISH(TargetKind.ITEM),
    COOK(TargetKind.ITEM),
    PRESERVE(TargetKind.ITEM),
    BREED(TargetKind.ENTITY),
    JOB(TargetKind.ACTION),
    /** Livraison nette au grenier communal. */
    DELIVER(TargetKind.ITEM);

    /** Ce que désigne la cible d'une quête : le registre où la chercher. */
    public enum TargetKind { BLOCK, ENTITY, ITEM, ACTION }

    private final TargetKind targetKind;

    QuestCategory(TargetKind targetKind) {
        this.targetKind = targetKind;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<QuestCategory> byKey(String key) {
        for (QuestCategory category : values()) {
            if (category.key().equals(key)) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }

    public TargetKind targetKind() {
        return targetKind;
    }

}
