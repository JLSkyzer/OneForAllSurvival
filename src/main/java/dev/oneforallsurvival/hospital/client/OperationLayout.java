package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.hospital.surgery.OperationRules;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;

/**
 * La mise en page des écrans de l'opération (lot M5, tâche 10), pure : la fiche du médecin, la proposition faite au
 * patient et l'écran noir. Aucun texte n'est coupé : il passe à la ligne. Testée sans le jeu
 * ({@code OperationLayoutTest}).
 */
public final class OperationLayout {

    public static final int FONT_H = 9;
    /** Hauteur prise par le chat plein depuis le bas (dix lignes à partir de 40 px), comme pour l'écran « à terre ». */
    public static final int CHAT_CLEAR = 134;

    /** Un texte traduit. */
    public interface Tr {
        String get(String key, Object... args);
    }

    public enum Role { TITLE, TEXT, DIM, GOOD, BAD, WARN, NEXT }

    public enum Mark { DONE, CURRENT, TODO }

    public record Line(String text, int x, int y, int w, Role role, float scale) {}

    public record Note(String text, Role role) {}

    /** Ce que la fiche dit, déjà traduit. */
    public record Texts(String title, String patient, List<String> steps, int done, String doneWord, String nowWord,
            String todoWord, String before, String after, List<Note> footer) {}

    public record Row(Box zone, Box check, Box icon, List<Line> name, Line status, int index, Mark mark) {}

    public record Sheet(Box panel, List<Line> header, int ruleTop, List<Row> rows, List<Line> notes, int ruleBottom,
            List<Line> footer) {}

    public record Consent(Box panel, List<Line> lines, Box accept, Box refuse) {}

    private OperationLayout() {}

    static final String KEY = "screen.oneforallsurvival.operation.";

    static final int MARGIN = 4;
    static final int PAD = 7;
    static final int LINE = 10;
    private static final int SHEET_WIDTH = 300;
    private static final int CONSENT_WIDTH = 260;
    private static final int CHECK = 10;
    private static final int ICON = 16;
    private static final int ROW = 18;
    private static final int RULE = 7;
    private static final int BUTTON_W = 90;
    private static final int BUTTON_H = 20;

    /** Ce que la fiche dit : le mal traité, le patient, les étapes, et en bas ce qui s'est passé et ce qu'on attend. */
    public static Texts texts(Tr tr, String typeKey, String patient, List<String> steps, int done, boolean suspended,
            int mistakes, @Nullable OperationRules.StepResult last, String lastInstrument) {
        List<Note> footer = new ArrayList<>();
        if (suspended) {
            footer.add(new Note(tr.get(KEY + "suspended"), Role.BAD));
        }
        if (last == OperationRules.StepResult.WRONG) {
            footer.add(new Note(tr.get(KEY + "last_wrong", lastInstrument), Role.BAD));
        } else if (last == OperationRules.StepResult.RIGHT) {
            footer.add(new Note(tr.get(KEY + "last_right", lastInstrument), Role.GOOD));
        }
        if (mistakes > 0) {
            footer.add(new Note(tr.get(KEY + "mistakes", mistakes), Role.WARN));
        }
        if (done < steps.size()) {
            footer.add(new Note(tr.get(KEY + "next", steps.get(done)), Role.NEXT));
        }
        footer.add(new Note(tr.get(KEY + "hint"), Role.DIM));
        return new Texts(tr.get(KEY + "title", tr.get(typeKey)), tr.get(KEY + "patient", patient), steps, done,
                tr.get(KEY + "done"), tr.get(KEY + "now"), tr.get(KEY + "todo"), KEY + "before", KEY + "after", footer);
    }

    /**
     * La fiche. Si toutes les étapes ne tiennent pas (suite de données très longue), une fenêtre autour de l'étape
     * attendue, et des lignes qui comptent ce qui est au-dessus et au-dessous.
     */
    public static Sheet sheet(int width, int height, Texts texts, Tr tr, ToIntFunction<String> font) {
        int pw = Math.min(width - 2 * MARGIN, SHEET_WIDTH);
        int px = (width - pw) / 2;
        int left = px + PAD;
        int inner = pw - 2 * PAD;

        List<Note> head = new ArrayList<>();
        head.add(new Note(texts.title(), Role.TITLE));
        head.add(new Note(texts.patient(), Role.TEXT));
        // La croix à gauche du titre : tout l'en-tête est en retrait.
        int headX = left + 13;
        List<Line> header = block(head, headX, 0, inner - 13, font);
        int headerH = header.size() * LINE;
        List<Line> footer = block(texts.footer(), left, 0, inner, font);
        int footerH = footer.size() * LINE;

        int statusW = Math.max(font.applyAsInt(texts.doneWord()),
                Math.max(font.applyAsInt(texts.nowWord()), font.applyAsInt(texts.todoWord())));
        int nameX = left + CHECK + 3 + ICON + 4;
        int nameW = left + inner - statusW - 6 - nameX;
        int total = texts.steps().size();
        List<List<String>> names = new ArrayList<>(total);
        int[] heights = new int[total];
        int all = 0;
        for (int i = 0; i < total; i++) {
            names.add(wrap((i + 1) + ". " + texts.steps().get(i), nameW, font));
            heights[i] = Math.max(ROW, names.get(i).size() * LINE + 4);
            all += heights[i];
        }

        int fixed = PAD + headerH + 2 * RULE + footerH + PAD;
        int room = height - 2 * MARGIN - fixed;
        int first = 0;
        int last = total;
        if (all > room && total > 0) {
            int current = Math.min(texts.done(), total - 1);
            int free = room - 2 * LINE - heights[current];
            first = current;
            last = current + 1;
            // Une étape déjà faite pour situer, puis la suite, puis le reste d'avant.
            if (first > 0 && heights[first - 1] <= free) {
                free -= heights[--first];
            }
            while (last < total && heights[last] <= free) {
                free -= heights[last++];
            }
            while (first > 0 && heights[first - 1] <= free) {
                free -= heights[--first];
            }
        }
        int body = 0;
        for (int i = first; i < last; i++) {
            body += heights[i];
        }
        int noteCount = (first > 0 ? 1 : 0) + (last < total ? 1 : 0);
        int ph = fixed + body + noteCount * LINE;
        int py = Math.max(MARGIN, (height - ph) / 2);

        header = moved(header, py + PAD);
        int y = py + PAD + headerH;
        int ruleTop = y + 3;
        y += RULE;
        List<Line> notes = new ArrayList<>();
        if (first > 0) {
            notes.add(line(tr.get(texts.before(), first), left, y, inner, Role.DIM, font));
            y += LINE;
        }
        List<Row> rows = new ArrayList<>();
        for (int i = first; i < last; i++) {
            int h = heights[i];
            Mark mark = i < texts.done() ? Mark.DONE : i == texts.done() ? Mark.CURRENT : Mark.TODO;
            Box zone = new Box(left - 2, y, inner + 4, h);
            Box check = new Box(left, y + (h - CHECK) / 2, CHECK, CHECK);
            Box icon = new Box(left + CHECK + 3, y + (h - ICON) / 2, ICON, ICON);
            List<String> name = names.get(i);
            int ty = y + (h - (name.size() * LINE - 1)) / 2;
            List<Line> lines = new ArrayList<>();
            for (int k = 0; k < name.size(); k++) {
                lines.add(line(name.get(k), nameX, ty + k * LINE, nameW, mark == Mark.TODO ? Role.DIM : Role.TEXT, font));
            }
            String word = mark == Mark.DONE ? texts.doneWord()
                    : mark == Mark.CURRENT ? texts.nowWord() : texts.todoWord();
            int sw = font.applyAsInt(word);
            Line status = new Line(word, left + inner - sw, y + (h - FONT_H) / 2, sw,
                    mark == Mark.DONE ? Role.GOOD : mark == Mark.CURRENT ? Role.NEXT : Role.DIM, 1f);
            rows.add(new Row(zone, check, icon, lines, status, i, mark));
            y += h;
        }
        if (last < total) {
            notes.add(line(tr.get(texts.after(), total - last), left, y, inner, Role.DIM, font));
            y += LINE;
        }
        int ruleBottom = y + 3;
        y += RULE;
        return new Sheet(new Box(px, py, pw, ph), header, ruleTop, rows, notes, ruleBottom, moved(footer, y));
    }

    /** La proposition faite au patient : qui, quoi, combien de temps pour répondre, et les deux boutons. */
    public static Consent consent(int width, int height, Tr tr, String doctor, String typeKey, int seconds,
            ToIntFunction<String> font) {
        int pw = Math.min(width - 2 * MARGIN, CONSENT_WIDTH);
        int px = (width - pw) / 2;
        int inner = pw - 2 * PAD;
        List<Note> paragraphs = List.of(
                new Note(tr.get(KEY + "consent.title"), Role.TITLE),
                new Note(tr.get(KEY + "consent.ask", doctor), Role.TEXT),
                new Note(tr.get(typeKey), Role.NEXT),
                new Note(tr.get(KEY + "consent.sleep"), Role.TEXT),
                new Note(tr.get(KEY + "consent.time", seconds), Role.DIM));
        List<Line> lines = new ArrayList<>();
        int y = 0;
        for (Note note : paragraphs) {
            for (String part : wrap(note.text(), inner, font)) {
                int w = font.applyAsInt(part);
                lines.add(new Line(part, px + (pw - w) / 2, y, w, note.role(), 1f));
                y += LINE;
            }
            y += 4;
        }
        int ph = PAD + y + 2 + BUTTON_H + PAD;
        int py = Math.max(MARGIN, (height - ph) / 2);
        int by = py + ph - PAD - BUTTON_H;
        Box accept = new Box(px + pw / 2 - 5 - BUTTON_W, by, BUTTON_W, BUTTON_H);
        Box refuse = new Box(px + pw / 2 + 5, by, BUTTON_W, BUTTON_H);
        return new Consent(new Box(px, py, pw, ph), moved(lines, py + PAD), accept, refuse);
    }

    /** L'écran noir : le titre et la consigne, au-dessus de la place que prend le chat plein (dessiné par-dessus). */
    public static List<Line> anesthesia(int width, int height, Tr tr, ToIntFunction<String> font) {
        int inner = Math.min(width - 20, 300);
        String title = tr.get(KEY + "anesthesia.title");
        float scale = font.applyAsInt(title) * 2 <= inner ? 2f : 1f;
        List<String> hint = wrap(tr.get(KEY + "anesthesia.hint"), inner, font);
        int titleH = Math.round(FONT_H * scale);
        int h = titleH + 8 + hint.size() * LINE;
        int y = Math.max(8, Math.min(height / 3 - h / 2, height - CHAT_CLEAR - h));
        List<Line> out = new ArrayList<>();
        int tw = Math.round(font.applyAsInt(title) * scale);
        out.add(new Line(title, (width - tw) / 2, y, tw, Role.TITLE, scale));
        int ty = y + titleH + 8;
        for (String part : hint) {
            int w = font.applyAsInt(part);
            out.add(new Line(part, (width - w) / 2, ty, w, Role.DIM, 1f));
            ty += LINE;
        }
        return out;
    }

    /** Le texte en lignes d'au plus {@code width} pixels, coupées aux espaces (un mot trop long est partagé). */
    static List<String> wrap(String text, int width, ToIntFunction<String> font) {
        List<String> out = new ArrayList<>();
        String current = "";
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.applyAsInt(candidate) <= width) {
                current = candidate;
                continue;
            }
            if (!current.isEmpty()) {
                out.add(current);
            }
            current = word;
            while (current.length() > 1 && font.applyAsInt(current) > width) {
                int n = current.length() - 1;
                while (n > 1 && font.applyAsInt(current.substring(0, n)) > width) {
                    n--;
                }
                out.add(current.substring(0, n));
                current = current.substring(n);
            }
        }
        if (!current.isEmpty() || out.isEmpty()) {
            out.add(current);
        }
        return out;
    }

    private static List<Line> block(List<Note> notes, int x, int y, int width, ToIntFunction<String> font) {
        List<Line> out = new ArrayList<>();
        for (Note note : notes) {
            for (String part : wrap(note.text(), width, font)) {
                out.add(line(part, x, y, width, note.role(), font));
                y += LINE;
            }
        }
        return out;
    }

    private static Line line(String text, int x, int y, int width, Role role, ToIntFunction<String> font) {
        return new Line(text, x, y, Math.min(width, font.applyAsInt(text)), role, 1f);
    }

    private static List<Line> moved(List<Line> lines, int dy) {
        return lines.stream().map(l -> new Line(l.text(), l.x(), l.y() + dy, l.w(), l.role(), l.scale())).toList();
    }
}
