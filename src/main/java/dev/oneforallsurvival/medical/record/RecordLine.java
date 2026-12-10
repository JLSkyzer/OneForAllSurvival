package dev.oneforallsurvival.medical.record;

import java.util.List;
import java.util.UUID;

/**
 * Une ligne du dossier médical.
 *
 * @param gameTime    instant du monde
 * @param dayTime     heure du monde (d'où le jour affiché)
 * @param epochMillis date réelle
 * @param author      le soignant, ou {@link #NOBODY} (mise à terre, relevage sans médecin, soignant masqué)
 * @param authorName  son nom au moment du geste, vide s'il n'y en a pas à montrer
 * @param textKey     clé de traduction ({@link RecordText})
 * @param args        ses arguments : identifiants d'objet et de partie, ou le texte d'une note ; jamais un joueur
 */
public record RecordLine(long gameTime, long dayTime, long epochMillis, RecordKind kind, UUID author, String authorName,
        String textKey, List<String> args) {

    public static final UUID NOBODY = new UUID(0L, 0L);

    public RecordLine {
        args = List.copyOf(args);
    }

    /** Ni joueur ni texte de note : le dossier ne se retrouve pas au journal. */
    @Override
    public String toString() {
        return "RecordLine[" + kind + " " + textKey + "]";
    }
}
