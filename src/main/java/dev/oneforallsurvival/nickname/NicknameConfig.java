package dev.oneforallsurvival.nickname;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages des surnoms. Fichier SERVER ({@code oneforallsurvival-nickname.toml}), section {@code nickname}. Les lecteurs
 * retombent sur les valeurs par défaut tant que le fichier n'est pas chargé.
 */
public final class NicknameConfig {

    private static final int DEFAULT_MIN = 3;
    private static final int DEFAULT_MAX = 20;
    private static final int DEFAULT_COOLDOWN_MINUTES = 10;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.IntValue MIN_LENGTH;
    private static final ForgeConfigSpec.IntValue MAX_LENGTH;
    private static final ForgeConfigSpec.IntValue COOLDOWN_MINUTES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Surnoms (/nickname) : le nom au-dessus de la tête, dans la liste des joueurs et dans le chat.")
                .push("nickname");
        MIN_LENGTH = builder
                .comment("Nombre minimal de caractères d'un surnom.")
                .defineInRange("minLength", DEFAULT_MIN, 1, 32);
        MAX_LENGTH = builder
                .comment("Nombre maximal de caractères d'un surnom.")
                .defineInRange("maxLength", DEFAULT_MAX, 1, 32);
        COOLDOWN_MINUTES = builder
                .comment("Minutes à attendre entre deux changements de surnom d'un joueur (0 : aucun délai).",
                        "L'équipe (/nickname set) n'est pas soumise au délai.")
                .defineInRange("cooldownMinutes", DEFAULT_COOLDOWN_MINUTES, 0, 10_080);
        builder.pop();
        SPEC = builder.build();
    }

    private NicknameConfig() {}

    public static NicknamePolicy.Settings settings() {
        int min = read(MIN_LENGTH, DEFAULT_MIN);
        int max = Math.max(min, read(MAX_LENGTH, DEFAULT_MAX));
        return new NicknamePolicy.Settings(min, max, read(COOLDOWN_MINUTES, DEFAULT_COOLDOWN_MINUTES) * 60_000L);
    }

    private static int read(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }
}
