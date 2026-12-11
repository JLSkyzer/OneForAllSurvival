package dev.oneforallsurvival.police.client;

import java.util.ArrayList;
import java.util.List;

/**
 * La mise en page des écrans du carnet et de la cellule (lot P2, tâche 7), pure : testée sans le jeu
 * ({@code PoliceLayoutTest}) à 320 x 240, boîtes disjointes et libellés tenus.
 */
public final class PoliceLayout {

    public static final String FINE = "screen.oneforallsurvival.fine.";
    public static final String CELL = "screen.oneforallsurvival.cell.";

    static final int MARGIN = 4;
    static final int WIDTH = 300;
    static final int PAD = 8;
    /** Haut de la zone du corps sous le bord du panneau : titre, sous-titre, filet. */
    static final int HEADER = 32;
    /** Une ligne de motif : deux lignes de texte au besoin. */
    static final int MOTIF_ROW = 22;
    static final int BUTTON = 20;
    static final int GAP = 4;
    /** Largeur gardée au montant, à droite d'une ligne de motif. */
    static final int AMOUNT_WIDTH = 96;
    static final int RELEASE_WIDTH = 70;
    static final int PERSON_ROW = 18;
    static final int SECTION = 12;
    /** Les durées proposées, en minutes. */
    static final int[] DURATIONS = {5, 10, 15, 20, 30};

    private PoliceLayout() {}

    /** Un rectangle demi-ouvert. */
    public record Box(int x, int y, int w, int h) {

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }

        public boolean intersects(Box o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }

        public boolean inside(Box o) {
            return x >= o.x && y >= o.y && x + w <= o.x + o.w && y + h <= o.y + o.h;
        }
    }

    /**
     * Le carnet.
     *
     * @param rows les lignes de motif d'une page
     * @param previous la page d'avant
     * @param other « Autre motif »
     * @param next la page d'après
     * @param close « Fermer »
     */
    public record Fine(Box panel, Box title, Box target, List<Box> rows, Box previous, Box other, Box next,
            Box close) {

        public Box rowLabel(Box row) {
            return new Box(row.x() + 3, row.y(), row.w() - AMOUNT_WIDTH - 8, row.h());
        }

        public Box rowAmount(Box row) {
            return new Box(row.x() + row.w() - AMOUNT_WIDTH - 3, row.y(), AMOUNT_WIDTH, row.h());
        }
    }

    public static Fine fine(int screenWidth, int screenHeight) {
        int w = Math.min(WIDTH, screenWidth - 2 * MARGIN);
        int h = Math.min(HEADER + 7 * MOTIF_ROW + BUTTON + 2 * GAP + PAD, screenHeight - 2 * MARGIN);
        Box panel = new Box((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
        int x = panel.x() + PAD;
        int inner = w - 2 * PAD;
        Box title = new Box(x, panel.y() + 6, inner, 9);
        Box target = new Box(x, panel.y() + 18, inner, 9);
        int footer = panel.y() + h - PAD - BUTTON;
        List<Box> rows = new ArrayList<>();
        for (int y = panel.y() + HEADER; y + MOTIF_ROW <= footer - GAP; y += MOTIF_ROW) {
            rows.add(new Box(x, y, inner, MOTIF_ROW - 2));
        }
        Box previous = new Box(x, footer, BUTTON, BUTTON);
        Box next = new Box(x + BUTTON + GAP, footer, BUTTON, BUTTON);
        int rest = inner - 2 * (BUTTON + GAP);
        int other = (rest - GAP) * 3 / 5;
        int from = x + 2 * (BUTTON + GAP);
        return new Fine(panel, title, target, rows, previous, new Box(from, footer, other, BUTTON), next,
                new Box(from + other + GAP, footer, rest - other - GAP, BUTTON));
    }

    /**
     * La porte de cellule.
     *
     * @param cuffedTitle « À incarcérer » (absent sans menotté : {@code null})
     * @param cuffed une ligne par menotté
     * @param durations les boutons de durée
     * @param heldTitle « Détenus »
     * @param held une ligne par détenu
     * @param release le bouton « Libérer » de chaque ligne de détenu
     */
    public record Cell(Box panel, Box title, Box cuffedTitle, List<Box> cuffed, List<Box> durations, Box heldTitle,
            List<Box> held, List<Box> release, Box open, Box close) {
    }

    /** Les durées au plus égales à {@code maxMinutes} ; le maximum seul s'il est sous la plus courte. */
    public static int[] durations(int maxMinutes) {
        int[] kept = java.util.Arrays.stream(DURATIONS).filter(m -> m <= maxMinutes).toArray();
        return kept.length > 0 ? kept : new int[] {Math.max(1, maxMinutes)};
    }

    public static Cell cell(int screenWidth, int screenHeight, int cuffedCount, int heldCount, int durationCount) {
        int w = Math.min(WIDTH, screenWidth - 2 * MARGIN);
        int body = cuffedCount > 0 ? SECTION + cuffedCount * PERSON_ROW + BUTTON + GAP : 0;
        body += SECTION + Math.max(1, heldCount) * PERSON_ROW;
        int h = Math.min(20 + body + GAP + BUTTON + PAD, screenHeight - 2 * MARGIN);
        Box panel = new Box((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
        int x = panel.x() + PAD;
        int inner = w - 2 * PAD;
        Box title = new Box(x, panel.y() + 6, inner, 9);
        int y = panel.y() + 20;
        Box cuffedTitle = null;
        List<Box> cuffed = new ArrayList<>();
        List<Box> durations = new ArrayList<>();
        if (cuffedCount > 0) {
            cuffedTitle = new Box(x, y, inner, 9);
            y += SECTION;
            for (int i = 0; i < cuffedCount; i++) {
                cuffed.add(new Box(x, y, inner, PERSON_ROW - 2));
                y += PERSON_ROW;
            }
            int each = (inner - (durationCount - 1) * GAP) / durationCount;
            for (int i = 0; i < durationCount; i++) {
                durations.add(new Box(x + i * (each + GAP), y, each, BUTTON));
            }
            y += BUTTON + GAP;
        }
        Box heldTitle = new Box(x, y, inner, 9);
        y += SECTION;
        List<Box> held = new ArrayList<>();
        List<Box> release = new ArrayList<>();
        for (int i = 0; i < heldCount; i++) {
            held.add(new Box(x, y, inner - RELEASE_WIDTH - GAP, PERSON_ROW - 2));
            release.add(new Box(x + inner - RELEASE_WIDTH, y, RELEASE_WIDTH, PERSON_ROW - 2));
            y += PERSON_ROW;
        }
        int footer = panel.y() + h - PAD - BUTTON;
        int open = (inner - GAP) * 3 / 5;
        return new Cell(panel, title, cuffedTitle, cuffed, durations, heldTitle, held, release,
                new Box(x, footer, open, BUTTON), new Box(x + open + GAP, footer, inner - open - GAP, BUTTON));
    }
}
