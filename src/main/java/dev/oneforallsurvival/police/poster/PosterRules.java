package dev.oneforallsurvival.police.poster;

/** Les bornes de ce qu'un policier écrit sur un avis de recherche, sans Minecraft (essais JUnit). */
public final class PosterRules {

    public static final int NAME = 32;
    public static final int REASON = 80;
    public static final int DESCRIPTION = 200;
    public static final int REWARD = 48;

    /** Ce qui est écrit sur l'avis. */
    public record Text(String name, String reason, String description, String reward) {

        /** Sans caractères de contrôle ni de mise en forme, rogné aux bornes. */
        public Text clean() {
            return new Text(cut(name, NAME), cut(reason, REASON), cut(description, DESCRIPTION),
                    cut(reward, REWARD));
        }

        /** Un avis dit au moins qui et pourquoi. */
        public boolean complete() {
            return !name.isEmpty() && !reason.isEmpty();
        }
    }

    private PosterRules() {}

    static String cut(String text, int max) {
        String value = text == null ? "" : text.codePoints()
                .filter(c -> !Character.isISOControl(c) && c != '§')
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString().strip();
        if (value.length() <= max) {
            return value;
        }
        int end = Character.isHighSurrogate(value.charAt(max - 1)) ? max - 1 : max;
        return value.substring(0, end).strip();
    }
}
