package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.townhall.desk.DeskTab;
import java.util.ArrayList;
import java.util.List;

/**
 * La mise en page du bureau du maire, sans rien du jeu (testée) : un cadre de {@value #W} x {@value #H}, qui tient dans
 * la plus petite interface (320 x 240), et pour chaque onglet les boîtes de ce qu'il montre, en coordonnées du cadre.
 * L'écran dessine et clique d'après ces mêmes boîtes.
 */
public final class DeskLayout {

    public static final int W = 312;
    public static final int H = 232;
    public static final int TAB_Y = 3;
    public static final int TAB_H = 13;
    private static final int TAB_GAP = 2;
    private static final int TAB_MARGIN = 4;
    /** Lignes visibles de l'onglet Taxes et leur hauteur. */
    public static final int ROWS = 10;
    public static final int ROW_H = 18;
    /** Lignes d'une page de l'onglet Réseaux ({@code TownDeskView.NETWORKS_PER_PAGE}) et leur hauteur. */
    public static final int NETWORK_ROWS = 4;
    public static final int NETWORK_H = 39;
    public static final int WARRANT_ROWS = 7;
    public static final int WARRANT_H = 24;

    public record Box(String id, int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }

        public boolean overlaps(Box o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }

        /** La même boîte, en coordonnées d'écran. */
        public Box at(int left, int top) {
            return new Box(id, left + x, top + y, w, h);
        }
    }

    private DeskLayout() {}

    /** L'onglet {@code index} d'une barre de {@code count}. */
    public static Box tab(int index, int count) {
        int width = (W - 2 * TAB_MARGIN - (count - 1) * TAB_GAP) / count;
        return new Box("tab." + index, TAB_MARGIN + index * (width + TAB_GAP), TAB_Y, width, TAB_H);
    }

    /** Les boîtes du contenu d'un onglet (sans la barre d'onglets). */
    public static List<Box> boxes(DeskTab tab) {
        List<Box> out = new ArrayList<>();
        switch (tab) {
            case TREASURY -> {
                out.add(new Box("total", 8, 18, 160, 9));
                out.add(new Box("rows", 8, 29, 160, 91));
                out.add(new Box("foot", 8, 123, 160, 14));
                out.add(new Box("inventory.label", 8, 141, 160, 9));
                out.add(new Box("inventory", 7, 150, 162, 77));
                out.add(new Box("change", 180, 20, 128, 90));
                out.add(new Box("status", 182, 113, 126, 9));
                out.add(new Box("owed", 182, 124, 126, 9));
                out.add(new Box("moves.title", 182, 136, 126, 9));
                out.add(new Box("moves", 182, 146, 126, 62));
                out.add(new Box("pay", 182, 211, 126, 16));
            }
            case ANNOUNCEMENTS -> {
                out.add(new Box("title.label", 8, 19, 296, 9));
                out.add(new Box("title.field", 8, 29, 296, 14));
                out.add(new Box("text.label", 8, 46, 296, 9));
                out.add(new Box("text.field", 8, 56, 288, 44));
                // Le compteur du champ de texte, que le jeu dessine sous lui.
                out.add(new Box("text.counter", 232, 102, 64, 11));
                out.add(new Box("left", 8, 118, 192, 9));
                out.add(new Box("publish", 208, 115, 96, 16));
                out.add(new Box("status", 8, 134, 296, 9));
                out.add(new Box("notes.title", 8, 145, 296, 9));
                out.add(new Box("notes", 8, 156, 296, 70));
            }
            case RECORD -> {
                out.add(new Box("lines", 8, 19, 296, 189));
                out.add(new Box("prev", 8, 211, 84, 16));
                out.add(new Box("page", 96, 215, 120, 9));
                out.add(new Box("next", 220, 211, 84, 16));
            }
            case WARRANTS -> {
                out.add(new Box("note", 8, 19, 296, 9));
                out.add(new Box("status", 8, 29, 296, 9));
                out.add(new Box("list", 8, 40, 296, WARRANT_ROWS * WARRANT_H + 2));
                out.add(new Box("issue.player", 8, 211, 146, 16));
                out.add(new Box("issue.zone", 158, 211, 146, 16));
            }
            case TAXES -> {
                out.add(new Box("note", 8, 19, 296, 9));
                out.add(new Box("status", 8, 29, 296, 9));
                out.add(new Box("list", 8, 40, 296, ROWS * ROW_H + 4));
            }
            case NETWORKS -> {
                out.add(new Box("note", 8, 19, 296, 9));
                out.add(new Box("cap.power", 8, 30, 146, 13));
                out.add(new Box("cap.phone", 158, 30, 146, 13));
                out.add(new Box("status", 8, 45, 296, 9));
                out.add(new Box("list", 8, 55, 296, NETWORK_ROWS * NETWORK_H));
                out.add(new Box("prev", 8, 211, 84, 16));
                out.add(new Box("page", 96, 215, 120, 9));
                out.add(new Box("next", 220, 211, 84, 16));
            }
        }
        return out;
    }

    /** Le bouton « Changer » de la ligne {@code row} (0 en haut) de l'onglet Taxes. */
    public static Box changeButton(int row) {
        Box list = box(DeskTab.TAXES, "list");
        return new Box("change." + row, list.x() + list.w() - 62, list.y() + 3 + row * ROW_H, 54, ROW_H - 3);
    }

    /** La ligne {@code row} de l'onglet Réseaux. */
    public static Box network(int row) {
        Box list = box(DeskTab.NETWORKS, "list");
        return new Box("network." + row, list.x(), list.y() + row * NETWORK_H, list.w(), NETWORK_H - 2);
    }

    /** Le bouton {@code index} (0 à 3, de gauche à droite) de la ligne {@code row} de l'onglet Réseaux. */
    public static Box networkButton(int row, int index) {
        Box line = network(row);
        int width = (line.w() - 8 - 3 * 3) / 4;
        return new Box("network." + row + "." + index, line.x() + 4 + index * (width + 3), line.y() + 23, width, 12);
    }

    /** Le bouton {@code index} (0 : exemplaire, 1 : annuler) de la ligne {@code row} de l'onglet Mandats. */
    public static Box warrantButton(int row, int index) {
        Box list = box(DeskTab.WARRANTS, "list");
        return new Box("warrant." + row + "." + index, list.x() + list.w() - 132 + index * 64,
                list.y() + 6 + row * WARRANT_H, 60, 13);
    }

    /** La boîte {@code id} d'un onglet. */
    public static Box box(DeskTab tab, String id) {
        return boxes(tab).stream().filter(b -> b.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(tab + " : pas de boîte " + id));
    }
}
