package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Le texte de la fiche du stéthoscope (lot M2, tâche 7), pur : le nom d'un effet avec son niveau et son temps, et la
 * liste des effets rangée en lignes qui tiennent dans une largeur donnée (testée sans le jeu, {@code DiagnosisLayoutTest}).
 * La silhouette et les lignes des parties sont celles de {@link CareScreenLayout}.
 */
public final class DiagnosisLayout {

    public static final String KEY_TITLE = "screen.oneforallsurvival.diagnosis.title";
    public static final String KEY_PATIENT = "screen.oneforallsurvival.diagnosis.patient";
    public static final String KEY_SELF = "screen.oneforallsurvival.diagnosis.self";
    public static final String KEY_DOWNED = "screen.oneforallsurvival.diagnosis.state.downed";
    public static final String KEY_WOUNDED = "screen.oneforallsurvival.diagnosis.state.wounded";
    public static final String KEY_FINE = "screen.oneforallsurvival.diagnosis.state.fine";
    public static final String KEY_CONVALESCENCE = "screen.oneforallsurvival.diagnosis.convalescence";
    public static final String KEY_NO_CONVALESCENCE = "screen.oneforallsurvival.diagnosis.no_convalescence";
    public static final String KEY_EFFECTS = "screen.oneforallsurvival.diagnosis.effects";
    public static final String KEY_NO_EFFECTS = "screen.oneforallsurvival.diagnosis.no_effects";
    public static final String KEY_CLOSE = "screen.oneforallsurvival.diagnosis.close";

    private static final String SEPARATOR = ", ";

    private DiagnosisLayout() {}

    /** Un temps en secondes : « m:ss » (comme le temps de l'écran à terre). */
    public static String clock(int seconds) {
        int s = Math.max(0, seconds);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    /** « Vitesse 2 (1:30) » : le niveau n'est dit qu'à partir du deuxième, la durée seulement si l'effet a une fin. */
    public static String effect(String name, EffectLine line) {
        StringBuilder out = new StringBuilder(name);
        if (line.amplifier() > 0) {
            out.append(' ').append(line.amplifier() + 1);
        }
        if (line.seconds() >= 0) {
            out.append(" (").append(clock(line.seconds())).append(')');
        }
        return out.toString();
    }

    /**
     * Les effets rangés en {@code maxLines} lignes de {@code width} pixels au plus ; la première commence par
     * {@code prefix}. Ce qui ne tient pas est remplacé par « +N » en fin de dernière ligne (jamais coupé en deux).
     */
    public static List<String> effectLines(String prefix, List<String> entries, int width, int maxLines,
            ToIntFunction<String> font) {
        List<String> lines = new ArrayList<>();
        List<String> current = new ArrayList<>();
        int used = 0;
        for (String entry : entries) {
            String candidate = join(prefix, lines.isEmpty(), current, entry);
            if (font.applyAsInt(candidate) <= width || current.isEmpty() && lines.size() == maxLines - 1) {
                current.add(entry);
                used++;
                continue;
            }
            if (lines.size() == maxLines - 1) {
                break;
            }
            if (current.isEmpty()) {
                // Un seul effet plus large que la ligne : coupé par « … » au lieu de rester illisible.
                current.add(CareScreenLayout.cut(entry, width - prefixWidth(prefix, lines.isEmpty(), font), font));
                used++;
                lines.add(join(prefix, lines.isEmpty(), current, null));
                current = new ArrayList<>();
                continue;
            }
            lines.add(join(prefix, lines.isEmpty(), current, null));
            current = new ArrayList<>();
            current.add(entry);
            used++;
        }
        int rest = entries.size() - used;
        if (rest > 0) {
            String more = " +" + rest;
            while (current.size() > 1 && font.applyAsInt(join(prefix, lines.isEmpty(), current, null) + more) > width) {
                current.remove(current.size() - 1);
                rest++;
                more = " +" + rest;
            }
            lines.add(join(prefix, lines.isEmpty(), current, null) + more);
        } else if (!current.isEmpty() || lines.isEmpty()) {
            lines.add(join(prefix, lines.isEmpty(), current, null));
        }
        return lines;
    }

    private static int prefixWidth(String prefix, boolean first, ToIntFunction<String> font) {
        return first ? font.applyAsInt(prefix) : 0;
    }

    private static String join(String prefix, boolean first, List<String> current, String extra) {
        StringBuilder out = new StringBuilder(first ? prefix : "");
        boolean any = false;
        for (String e : current) {
            out.append(any ? SEPARATOR : "").append(e);
            any = true;
        }
        if (extra != null) {
            out.append(any ? SEPARATOR : "").append(extra);
        }
        return out.toString();
    }
}
