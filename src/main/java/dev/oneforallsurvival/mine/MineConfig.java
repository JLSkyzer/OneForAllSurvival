package dev.oneforallsurvival.mine;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages de la mine. Fichier SERVER ({@code oneforallsurvival-mine.toml}). Les lecteurs retombent sur les valeurs
 * par défaut tant que le fichier n'est pas chargé.
 */
public final class MineConfig {

    public static final int DEFAULT_SIZE = 1000;
    public static final int DEFAULT_RESET_HOUR = 4;
    public static final int DEFAULT_RESET_INTERVAL_HOURS = 24;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue SIZE;
    private static final ForgeConfigSpec.IntValue RESET_HOUR;
    private static final ForgeConfigSpec.IntValue RESET_INTERVAL_HOURS;
    private static final ForgeConfigSpec.ConfigValue<String> ACCESS_ROLE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        SIZE = builder
                .comment("Côté de la zone jouable de la mine, en blocs, centrée sur la plate-forme d'arrivée (1000 = de -500 à +500).",
                        "Appliqué à la création de chaque mine : une mine déjà générée garde sa taille jusqu'au prochain reset.")
                .defineInRange("size", DEFAULT_SIZE, 16, 20000);
        RESET_HOUR = builder
                .comment("Heure (0 à 23, heure du serveur) du reset de la mine.")
                .defineInRange("resetHour", DEFAULT_RESET_HOUR, 0, 23);
        RESET_INTERVAL_HOURS = builder
                .comment("Intervalle entre deux resets, en heures (24 = tous les jours à resetHour).",
                        "Un diviseur de 24 (6, 8, 12) ou un multiple de 24 garde des heures fixes d'un jour à l'autre.")
                .defineInRange("resetIntervalHours", DEFAULT_RESET_INTERVAL_HOURS, 1, 720);
        ACCESS_ROLE = builder
                .comment("Identifiant du rôle qui peut utiliser le portail de la mine (ex. \"engineer\"). Vide = tout le monde.",
                        "L'équipe (niveau 2 et plus) passe toujours.")
                .define("accessRole", "");
        SPEC = builder.build();
    }

    private MineConfig() {}

    public static int size() {
        return SPEC.isLoaded() ? SIZE.get() : DEFAULT_SIZE;
    }

    public static int resetHour() {
        return SPEC.isLoaded() ? RESET_HOUR.get() : DEFAULT_RESET_HOUR;
    }

    public static int resetIntervalHours() {
        return SPEC.isLoaded() ? RESET_INTERVAL_HOURS.get() : DEFAULT_RESET_INTERVAL_HOURS;
    }

    /** Le rôle exigé pour le portail ; chaîne vide quand il est ouvert à tous. */
    public static String accessRole() {
        String role = SPEC.isLoaded() ? ACCESS_ROLE.get() : "";
        return role == null ? "" : role.trim();
    }
}
