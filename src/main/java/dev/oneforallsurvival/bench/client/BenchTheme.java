package dev.oneforallsurvival.bench.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Le décor de l'établi d'ingénieur, repris par les autres écrans du mod : tôle sombre récupérée d'un avion,
 * laiton chaud. Le dessin vit dans {@link BenchStyle} (un habillage par métier) ; cette façade statique rend celui
 * de l'ingénieur. Les couleurs restent celles de l'ancien décor pour garder le contraste du texte.
 */
public final class BenchTheme {

    // --- Tôle ---
    public static final int METAL_DARK = 0xFF14110E;
    public static final int METAL_SHADOW = 0xFF2A2622;
    public static final int METAL = 0xFF3A362F;
    public static final int METAL_LIGHT = 0xFF58524A;
    public static final int WELL = 0xFF1B1916;
    public static final int WELL_EDGE = 0xFF0C0B09;
    public static final int WELL_LIP = 0xFF4A453D;
    public static final int RIVET = 0xFF7A7367;
    public static final int RIVET_SHADE = 0xFF1E1B17;

    // --- Laiton ---
    public static final int BRASS = 0xFFC8963C;
    public static final int BRASS_LIGHT = 0xFFE9C06E;
    public static final int BRASS_DARK = 0xFF7A5519;
    public static final int BRASS_DEEP = 0xFF3F2E12;

    // --- Textes ---
    public static final int TEXT = 0xFFEAE3D6;
    public static final int TEXT_DIM = 0xFF9C9588;
    public static final int TEXT_OK = 0xFF8AD070;
    public static final int TEXT_BAD = 0xFFF0614F;
    public static final int TEXT_ON_BRASS = 0xFF1C140A;
    public static final int TEXT_DISABLED = 0xFF7C766C;

    // --- Lignes de liste ---
    public static final int ROW_HOVER = 0xFF2E2A25;
    public static final int ROW_SELECTED = 0xFF4A3716;

    private BenchTheme() {}

    /** Tôle biseautée avec filet sombre : le cadre d'un grand panneau. */
    public static void plate(GuiGraphics g, int x, int y, int w, int h) {
        BenchStyle.ENGINEER.plate(g, x, y, w, h);
    }

    /** Cuvette enfoncée : le fond des listes et des champs. */
    public static void well(GuiGraphics g, int x, int y, int w, int h) {
        BenchStyle.ENGINEER.well(g, x, y, w, h);
    }

    /**
     * Une case d'objet : cuvette de 18 x 18 pixels dont {@code x}, {@code y} est le coin. L'objet, de 16 x 16,
     * occupe le centre ; le haut et la gauche sont dans l'ombre, le bas et la droite accrochent la lumière.
     */
    public static void slot(GuiGraphics g, int x, int y) {
        BenchStyle.ENGINEER.slot(g, x, y);
    }

    /** Un rivet : une tête ronde de 4 pixels, posée sur le point ({@code x}, {@code y}). */
    public static void rivet(GuiGraphics g, int x, int y) {
        BenchStyle.ENGINEER.rivet(g, x, y);
    }

    /** Les quatre rivets d'angle d'un panneau. */
    public static void rivets(GuiGraphics g, int x, int y, int w, int h) {
        BenchStyle.ENGINEER.rivets(g, x, y, w, h);
    }

    /** Filet de séparation en laiton sombre. */
    public static void rule(GuiGraphics g, int x, int y, int w) {
        BenchStyle.ENGINEER.rule(g, x, y, w);
    }

    /** Un bouton biseauté. {@code primary} : laiton plein, pour l'action principale. */
    public static void button(GuiGraphics g, Font font, int x, int y, int w, int h, String label, boolean hover,
            boolean enabled, boolean primary) {
        BenchStyle.ENGINEER.button(g, font, x, y, w, h, label, hover, enabled, primary);
    }

    /** Barre de progression en laiton, creuse. {@code fraction} entre 0 et 1. */
    public static void progress(GuiGraphics g, int x, int y, int w, int h, double fraction) {
        BenchStyle.ENGINEER.progress(g, x, y, w, h, fraction);
    }

    /** Barre de défilement : piste creuse et poignée de laiton. */
    public static void scrollBar(GuiGraphics g, int x, int y, int w, int h, ScrollModel model, boolean hover) {
        BenchStyle.ENGINEER.scrollBar(g, x, y, w, h, model, hover);
    }

    /** Le texte coupé par « ... » s'il dépasse {@code width} pixels. */
    public static String ellipsize(Font font, String text, int width) {
        if (width <= 0) {
            return "";
        }
        if (font.width(text) <= width) {
            return text;
        }
        int dots = font.width("...");
        if (width <= dots) {
            return font.plainSubstrByWidth(text, width);
        }
        return font.plainSubstrByWidth(text, width - dots) + "...";
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Dessine un objet réduit au {@code scale} donné (0,75 : 12 pixels), pour les lignes serrées. */
    public static void item(GuiGraphics g, Font font, net.minecraft.world.item.ItemStack stack, int x, int y, float scale,
            boolean decorations) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1F);
        g.renderItem(stack, 0, 0);
        if (decorations) {
            g.renderItemDecorations(font, stack, 0, 0);
        }
        g.pose().popPose();
    }
}
