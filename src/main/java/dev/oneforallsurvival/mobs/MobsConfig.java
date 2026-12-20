package dev.oneforallsurvival.mobs;

import java.util.List;
import java.util.Set;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages des mobs. Fichier SERVER ({@code oneforallsurvival-mobs.toml}). Les lecteurs retombent sur les valeurs
 * par défaut tant que le fichier n'est pas chargé.
 */
public final class MobsConfig {

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> FORBIDDEN_ENTITIES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        FORBIDDEN_ENTITIES = builder
                .comment("Entités (namespace:id) interdites : elles n'entrent jamais dans le monde (apparition naturelle,",
                        "générateur, œuf, /summon) et celles déjà présentes disparaissent au chargement de leur chunk.",
                        "Un identifiant d'un mod absent est ignoré. Liste vide : plus rien n'est interdit.")
                .defineListAllowEmpty("forbiddenEntities", ForbiddenMobs.DEFAULTS, o -> o instanceof String);
        SPEC = builder.build();
    }

    private MobsConfig() {}

    public static Set<String> forbiddenEntities() {
        try {
            return ForbiddenMobs.parse(FORBIDDEN_ENTITIES.get());
        } catch (IllegalStateException e) {
            return ForbiddenMobs.parse(ForbiddenMobs.DEFAULTS);
        }
    }
}
