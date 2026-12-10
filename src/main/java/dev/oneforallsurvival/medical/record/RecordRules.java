package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.role.Role;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** Les règles pures du dossier médical. */
public final class RecordRules {

    private RecordRules() {}

    /**
     * Les lignes gardées sous le plafond : les plus anciennes partent, les notes en dernier ; la ligne la plus récente
     * (celle qui vient d'arriver) ne part jamais, même dans un dossier plein de notes.
     */
    public static List<RecordLine> trim(List<RecordLine> lines, int max) {
        List<RecordLine> kept = new ArrayList<>(lines);
        while (kept.size() > Math.max(1, max)) {
            int drop = 0;
            for (int i = 0; i < kept.size() - 1; i++) {
                if (kept.get(i).kind() != RecordKind.NOTE) {
                    drop = i;
                    break;
                }
            }
            kept.remove(drop);
        }
        return kept;
    }

    /** Seul le médecin lit un dossier ; l'équipe (niveau 2) est laissée passer par l'appelant. */
    public static boolean mayRead(@Nullable Role role) {
        return role != null && RoleBook.DOCTOR_ROLE_ID.equals(role.id());
    }

    /**
     * Une note telle qu'elle s'écrit : sans codes de format ni caractères de contrôle, sur une ligne, bornée à
     * {@code max} caractères sans en couper un en deux.
     */
    public static String clean(@Nullable String note, int max) {
        if (note == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < note.length(); i++) {
            char c = note.charAt(i);
            if (c == '§') {
                i++; // le code et la lettre qui le suit
            } else if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                if (!out.isEmpty() && out.charAt(out.length() - 1) != ' ') {
                    out.append(' ');
                }
            } else {
                out.append(c);
            }
        }
        if (out.length() > max) {
            int end = Math.max(0, max);
            if (end > 0 && Character.isHighSurrogate(out.charAt(end - 1))) {
                end--;
            }
            out.setLength(end);
        }
        return out.toString().strip();
    }

    /** Vrai si le geste de {@code last} est trop récent à {@code now} ; une horloge qui recule ne bloque pas. */
    public static boolean tooSoon(@Nullable Long last, long now, long delay) {
        return last != null && now - last >= 0 && now - last < delay;
    }

    /** Le genre de la ligne d'un soin, d'après son niveau (question M3-Q1 : les premiers secours entrent au dossier). */
    public static RecordKind kindOf(CareLevel level) {
        return level == CareLevel.FIRST_AID ? RecordKind.FIRST_AID : RecordKind.CARE;
    }
}
