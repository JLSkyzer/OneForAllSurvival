package dev.oneforallsurvival.farm.care;

import dev.oneforallsurvival.farm.FarmConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.Animal;

/** Le texte de la lecture exacte d'un animal d'élevage (agriculteur seulement), en une ligne de barre d'action. */
public final class AnimalCareReport {

    private AnimalCareReport() {}

    public static Component describe(Animal animal) {
        long since = AnimalCare.sinceMeal(animal);
        long minutes = since / 1200L;
        return Component.translatable("message.oneforallsurvival.livestock.report", animal.getName(),
                Component.translatable("message.oneforallsurvival.livestock.state." + AnimalCare.hunger(animal).name().toLowerCase()),
                minutes,
                Component.translatable(AnimalCare.watered(animal) ? "message.oneforallsurvival.livestock.yes"
                        : "message.oneforallsurvival.livestock.no"),
                Component.translatable(AnimalCare.spaced(animal) ? "message.oneforallsurvival.livestock.yes"
                        : "message.oneforallsurvival.livestock.no"));
    }

    /** Pour les essais : la faim due au temps seul, sans eau ni espace. */
    public static AnimalCareRules.Hunger rawState(Animal animal) {
        return AnimalCareRules.raw(AnimalCare.sinceMeal(animal), FarmConfig.careSettings());
    }
}
