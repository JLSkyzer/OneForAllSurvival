package dev.oneforallsurvival.bench.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchKind;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * L'habillage de l'écran d'un établi : ses sept textures de {@code textures/gui} et ses couleurs. L'ingénieur
 * reprend à l'identique le décor de {@link BenchTheme} (tôle d'avion et laiton) ; le médecin a le sien (carrelage
 * blanc, inox, papier d'ordonnance, vert d'eau, croix rouge), le policier le sien (tôle bleu nuit rivetée, papier
 * kraft, liège, bande jaune), l'agriculteur le sien (bois raboté, toile de jute, ficelle, étiquettes de sacs de
 * graines, planchettes et épis). La disposition des panneaux ne change pas d'un métier à l'autre.
 */
public final class BenchStyle {

    /** Toutes les couleurs d'un habillage, nommées par leur rôle à l'écran. */
    public record Colors(
            int title, // nom de l'établi, ligne choisie, nom de la fabrication en cours
            int heading, // « Ingrédients », « File d'attente »
            int text,
            int textDim,
            int textOk,
            int textBad,
            int textOnAccent, // sur le bouton principal
            int textDisabled,
            int buttonHoverText,
            int barText, // pourcentage sur la barre de progression
            boolean barTextShadow,
            int marker, // le liseré de la ligne choisie
            int shine, // reflet des barres
            int shade, // ombre des barres et filet
            int ruleShade,
            int outline, // contour des voyants
            int separator,
            int rowHover,
            int rowSelected,
            int wellFill, // fond uni d'une piste
            int wellEdge,
            int wellLip,
            int scrollHover,
            int searchFill, // fond du champ de recherche posé sur la piste ; 0 : la piste suffit
            int searchText, // le champ dessine toujours une ombre : un texte foncé y bave
            int searchHint) {}

    /** Comment les lignes sont posées : simples bandes, fiches et tiroirs du médecin, papiers du policier. */
    private enum Decor {
        PLATE, CLINIC, BUREAU, BARN
    }

    private final Decor decor;
    private final Colors colors;
    private final ResourceLocation tilePlate;
    private final ResourceLocation tileWell;
    private final ResourceLocation tileBar;
    private final ResourceLocation frame;
    private final ResourceLocation rivetSprite;
    private final ResourceLocation slotSprite;
    private final ResourceLocation buttonSprite;
    private final ResourceLocation tileCork;

    /** Côté du cadre : coins de 5 pixels, arêtes de 6 répétées. */
    private static final int CORNER = 5;
    private static final int EDGE = 16 - 2 * CORNER;

    // --- Les fiches, tiroirs et étiquettes du médecin ---
    static final int CARD = 0xFFEFE6CF;
    static final int CARD_EDGE = 0xFFC9B68B;
    static final int CARD_HOVER = 0xFFF7F0DC;
    static final int DRAWER = 0xFFFDFDFA;
    static final int DRAWER_GAP = 0xFFBCCBC9;
    static final int LABEL = 0xFFFFFFFF;
    static final int LABEL_BAND = 0xFF5FBFAE;

    // --- Les chemises, feuilles, formulaire et fiches du policier ---
    static final int FOLDER = 0xFFE3C585;
    static final int FOLDER_HOVER = 0xFFEED49A;
    static final int FOLDER_EDGE = 0xFFA8864C;
    static final int SHEET = 0xFFFBF4DF;
    static final int SHEET_HOVER = 0xFFFFFBEF;
    static final int FORM = 0xFFFAF6EA;
    static final int FORM_LINE = 0xFFC7BFA8;
    static final int STAMP = 0xFFE6C6C0;
    static final int INDEX_CARD = 0xFFFFFDF5;
    static final int PIN = 0xFFC22A22;
    static final int TAPE = 0xFFF2C318;
    static final int TAPE_DARK = 0xFF17181C;

    // --- Les étiquettes de graines, planches et toile de l'agriculteur ---
    static final int TAG_PAPER = 0xFFF3E7C3;
    static final int TAG_HOVER = 0xFFFAF2D9;
    static final int PLANK = 0xFFEBD4A6;
    static final int PLANK_EDGE = 0xFFB08A55;
    static final int LEAF = 0xFF4F7D2A;
    static final int TWINE = 0xFF8F7336;
    static final int EAR = 0xFFC89B2C;

    public static final BenchStyle ENGINEER = new BenchStyle("bench", Decor.PLATE, new Colors(
            BenchTheme.BRASS_LIGHT, BenchTheme.BRASS, BenchTheme.TEXT, BenchTheme.TEXT_DIM, BenchTheme.TEXT_OK,
            BenchTheme.TEXT_BAD, BenchTheme.TEXT_ON_BRASS, BenchTheme.TEXT_DISABLED, BenchTheme.BRASS_LIGHT,
            0xFFFFFFFF, true, BenchTheme.BRASS, BenchTheme.BRASS_LIGHT, BenchTheme.BRASS_DARK, BenchTheme.METAL_DARK,
            BenchTheme.METAL_DARK, BenchTheme.METAL_SHADOW, BenchTheme.ROW_HOVER, BenchTheme.ROW_SELECTED,
            BenchTheme.WELL, BenchTheme.WELL_EDGE, BenchTheme.WELL_LIP, 0x40FFE9B0,
            0, BenchTheme.TEXT, BenchTheme.TEXT_DIM));

    public static final BenchStyle DOCTOR = new BenchStyle("doctor_bench", Decor.CLINIC, new Colors(
            0xFF0B454E, 0xFF0F5F68, 0xFF1C2A2F, 0xFF42545A, 0xFF1A6332,
            0xFFA61F18, 0xFF06302F, 0xFF66777B, 0xFF0B454E,
            0xFF06242A, false, 0xFFC22A22, 0xFFD4F4EC, 0xFF2F8C80, 0xFFFFFFFF,
            0xFF2E3F44, 0xFFA9BAB8, 0xFFE0F2EE, 0xFFC4E8E0,
            0xFFF7F5EC, 0xFF7F9694, 0xFFFFFFFF, 0x40FFFFFF,
            0xFF0F5F68, 0xFFFFFFFF, 0xFFD0E8E4));

    public static final BenchStyle POLICE = new BenchStyle("police_bench", Decor.BUREAU, new Colors(
            0xFF12213D, 0xFF12213D, 0xFF1A1F2A, 0xFF3F3426, 0xFF17461C,
            0xFF7E100C, 0xFF101C36, 0xFF5E636C, 0xFF0E1A33,
            0xFF0E1A33, false, 0xFF1B3A6B, 0xFFFFF0A8, 0xFF8A6A1E, 0xFFF3E3C0,
            0xFF2A2F3A, 0xFFA88B5C, 0xFFF4E6C4, 0xFFF6D65C,
            0xFFCBAA77, 0xFF7A5C33, 0xFFF1E2C0, 0x40FFFFFF,
            0xFF1B2A44, 0xFFFFFFFF, 0xFFC8D4EC));

    public static final BenchStyle FARMER = new BenchStyle("farmer_bench", Decor.BARN, new Colors(
            0xFF2C4312, 0xFF3B4F14, 0xFF2E2010, 0xFF4E3B22, 0xFF25521A,
            0xFF8A160E, 0xFF14210A, 0xFF66604F, 0xFF2E2010,
            0xFF241606, false, 0xFF4F7D2A, 0xFFF6E3A0, 0xFF8F7336, 0xFFF7EBCB,
            0xFF3B2614, 0xFFB89964, 0xFFF3E6C4, 0xFFD6E8B0,
            0xFFE8D9B5, 0xFF7A5A30, 0xFFF7EBCB, 0x40FFFFFF,
            0xFF3B2614, 0xFFFFF6DC, 0xFFD8C79C));

    private BenchStyle(String prefix, Decor decor, Colors colors) {
        this.decor = decor;
        this.colors = colors;
        this.tilePlate = gui(prefix + "_metal");
        this.tileWell = gui(prefix + "_well");
        this.tileBar = gui(prefix + "_brass");
        this.frame = gui(prefix + "_frame");
        this.rivetSprite = gui(prefix + "_rivet");
        this.slotSprite = gui(prefix + "_slot");
        this.buttonSprite = gui(prefix + "_button");
        this.tileCork = decor == Decor.BUREAU ? gui(prefix + "_cork")
                : decor == Decor.BARN ? gui(prefix + "_sack") : null;
    }

    private static ResourceLocation gui(String name) {
        return new ResourceLocation(OneForAllSurvival.MODID, "textures/gui/" + name + ".png");
    }

    /** L'habillage de l'établi de ce métier. */
    public static BenchStyle of(BenchKind kind) {
        return switch (kind) {
            case ENGINEER -> ENGINEER;
            case DOCTOR -> DOCTOR;
            case POLICE -> POLICE;
            case FARMER -> FARMER;
        };
    }

    /** Les fonds de papier du policier posés par-dessus la piste (feuilles, chemises, formulaire, fiches). */
    static java.util.List<Integer> policePapers() {
        return java.util.List.of(FOLDER, FOLDER_HOVER, SHEET, SHEET_HOVER, FORM, STAMP, INDEX_CARD);
    }

    /** Les fonds de papier et de bois de l'agriculteur posés par-dessus la piste. */
    static java.util.List<Integer> farmerPapers() {
        return java.util.List.of(TAG_PAPER, TAG_HOVER, PLANK);
    }

    public Colors colors() {
        return colors;
    }

    /** Pave le rectangle d'une tuile de 16 x 16 : la texture est lue au-delà de son bord et se répète. */
    private static void tile(GuiGraphics g, ResourceLocation tile, int x, int y, int w, int h) {
        if (w > 0 && h > 0) {
            g.blit(tile, x, y, 0, 0F, 0F, w, h, 16, 16);
        }
    }

    /** Un morceau {@code w} x {@code h} du cadre, pris à ({@code u}, {@code v}). */
    private void frameBit(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        g.blit(frame, x, y, 0, u, v, w, h, 16, 16);
    }

    /** Le cadre biseauté d'un grand panneau. */
    public void plate(GuiGraphics g, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        tile(g, tilePlate, x, y, w, h);
        int right = x + w - CORNER;
        int bottom = y + h - CORNER;
        for (int px = x + CORNER; px < right; px += EDGE) {
            int len = Math.min(EDGE, right - px);
            frameBit(g, px, y, CORNER, 0, len, CORNER);
            frameBit(g, px, bottom, CORNER, 16 - CORNER, len, CORNER);
        }
        for (int py = y + CORNER; py < bottom; py += EDGE) {
            int len = Math.min(EDGE, bottom - py);
            frameBit(g, x, py, 0, CORNER, CORNER, len);
            frameBit(g, right, py, 16 - CORNER, CORNER, CORNER, len);
        }
        frameBit(g, x, y, 0, 0, CORNER, CORNER);
        frameBit(g, right, y, 16 - CORNER, 0, CORNER, CORNER);
        frameBit(g, x, bottom, 0, 16 - CORNER, CORNER, CORNER);
        frameBit(g, right, bottom, 16 - CORNER, 16 - CORNER, CORNER, CORNER);
    }

    /** Cuvette enfoncée : le fond des listes et des champs. */
    public void well(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, colors.wellEdge());
        tile(g, tileWell, x + 1, y + 1, w - 2, h - 2);
        g.fill(x, y + h, x + w, y + h + 1, colors.wellLip());
        g.fill(x + w, y, x + w + 1, y + h + 1, colors.wellLip());
    }

    /** Une case d'objet de 18 x 18 pixels dont {@code x}, {@code y} est le coin. */
    public void slot(GuiGraphics g, int x, int y) {
        g.blit(slotSprite, x, y, 0, 0F, 0F, 18, 18, 18, 18);
    }

    /** Un rivet (ingénieur, policier) ou une petite croix rouge (médecin) de 4 pixels. */
    public void rivet(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        g.blit(rivetSprite, x - 1, y - 1, 0, 0F, 0F, 4, 4, 4, 4);
    }

    /** Les quatre rivets d'angle d'un panneau. */
    public void rivets(GuiGraphics g, int x, int y, int w, int h) {
        rivet(g, x + 3, y + 3);
        rivet(g, x + w - 5, y + 3);
        rivet(g, x + 3, y + h - 5);
        rivet(g, x + w - 5, y + h - 5);
    }

    /** Filet de séparation. */
    public void rule(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, colors.shade());
        g.fill(x, y + 1, x + w, y + 2, colors.ruleShade());
    }

    /** Un bouton biseauté. {@code primary} : couleur pleine, pour l'action principale. */
    public void button(GuiGraphics g, Font font, int x, int y, int w, int h, String label, boolean hover,
            boolean enabled, boolean primary) {
        int kind;
        int text;
        if (!enabled) {
            kind = 0;
            text = colors.textDisabled();
        } else if (primary) {
            kind = hover ? 4 : 3;
            text = colors.textOnAccent();
        } else {
            kind = hover ? 2 : 1;
            text = hover ? colors.buttonHoverText() : colors.text();
        }
        nineButton(g, x, y, w, h, kind * 12);
        String shown = BenchTheme.ellipsize(font, label, w - 4);
        int tx = x + (w - font.width(shown)) / 2;
        int ty = y + (h - 8) / 2 + 1;
        g.drawString(font, shown, tx, ty, text, false);
    }

    /** Le bouton de la feuille à la hauteur {@code v} : coins de 3 pixels intacts, arêtes et centre étirés. */
    private void nineButton(GuiGraphics g, int x, int y, int w, int h, int v) {
        final int c = 3;
        int mw = w - 2 * c;
        int mh = h - 2 * c;
        g.blit(buttonSprite, x + c, y + c, mw, mh, c, v + c, 6, 6, 12, 60);
        g.blit(buttonSprite, x + c, y, mw, c, c, v, 6, c, 12, 60);
        g.blit(buttonSprite, x + c, y + h - c, mw, c, c, v + 9, 6, c, 12, 60);
        g.blit(buttonSprite, x, y + c, c, mh, 0, v + c, c, 6, 12, 60);
        g.blit(buttonSprite, x + w - c, y + c, c, mh, 9, v + c, c, 6, 12, 60);
        g.blit(buttonSprite, x, y, 0, 0F, v, c, c, 12, 60);
        g.blit(buttonSprite, x + w - c, y, 0, 9F, v, c, c, 12, 60);
        g.blit(buttonSprite, x, y + h - c, 0, 0F, v + 9, c, c, 12, 60);
        g.blit(buttonSprite, x + w - c, y + h - c, 0, 9F, v + 9, c, c, 12, 60);
    }

    /** Barre de progression creuse. {@code fraction} entre 0 et 1. */
    public void progress(GuiGraphics g, int x, int y, int w, int h, double fraction) {
        well(g, x, y, w, h);
        int inner = w - 4;
        int filled = (int) Math.round(inner * Math.max(0, Math.min(1, fraction)));
        if (filled > 0) {
            tile(g, tileBar, x + 2, y + 2, filled, h - 4);
            g.fill(x + 2, y + 2, x + 2 + filled, y + 3, colors.shine());
            g.fill(x + 2, y + h - 3, x + 2 + filled, y + h - 2, colors.shade());
        }
    }

    /** Barre de défilement : piste creuse et poignée. */
    public void scrollBar(GuiGraphics g, int x, int y, int w, int h, ScrollModel model, boolean hover) {
        g.fill(x, y, x + w, y + h, colors.wellEdge());
        g.fill(x + 1, y, x + w - 1, y + h, colors.wellFill());
        if (!model.scrollable()) {
            return;
        }
        int top = y + model.thumbTop(h);
        int height = model.thumbHeight(h);
        tile(g, tileBar, x, top, w, height);
        if (hover) {
            g.fill(x, top, x + w, top + height, colors.scrollHover());
        }
        g.fill(x, top, x + w, top + 1, colors.shine());
        g.fill(x, top + height - 1, x + w, top + height, colors.shade());
    }

    /** Un onglet de la colonne de gauche : fiche cartonnée du médecin, chemise de dossier du policier. */
    public void tabRow(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        switch (decor) {
            case PLATE -> band(g, x, y, w, h, selected, hovered);
            case CLINIC -> {
                g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? CARD_HOVER : CARD);
                g.fill(x, y + h - 2, x + w, y + h - 1, CARD_EDGE);
                marker(g, x, y, h, selected);
            }
            case BUREAU -> {
                int fill = selected ? colors.rowSelected() : hovered ? FOLDER_HOVER : FOLDER;
                // La languette de la chemise, puis la chemise.
                g.fill(x + w - 20, y, x + w - 5, y + 1, fill);
                g.fill(x, y + 1, x + w, y + h - 1, fill);
                g.fill(x, y + h - 2, x + w, y + h - 1, FOLDER_EDGE);
                marker(g, x, y + 1, h - 1, selected);
            }
            case BARN -> {
                // L'étiquette d'un sac de graines : papier, bandeau de feuille, œillet et sa ficelle.
                g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? TAG_HOVER : TAG_PAPER);
                g.fill(x, y + h - 2, x + w, y + h - 1, PLANK_EDGE);
                g.fill(x + w - 5, y + 2, x + w - 3, y + 4, TWINE);
                g.fill(x + w - 3, y, x + w - 2, y + 2, TWINE);
                marker(g, x, y, h, selected);
            }
        }
    }

    /** Une ligne de la liste des recettes : tiroir à médicaments du médecin, feuille du dossier du policier. */
    public void listRow(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        switch (decor) {
            case PLATE -> band(g, x, y, w, h, selected, hovered);
            case CLINIC -> {
                g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? colors.rowHover() : DRAWER);
                g.fill(x, y + h - 1, x + w, y + h, DRAWER_GAP);
                marker(g, x, y, h, selected);
            }
            case BUREAU -> {
                g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? SHEET_HOVER : SHEET);
                g.fill(x, y + h - 2, x + w, y + h - 1, FORM_LINE);
                marker(g, x, y, h, selected);
            }
            case BARN -> {
                g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? TAG_HOVER : PLANK);
                g.fill(x, y + h - 1, x + w, y + h, PLANK_EDGE);
                marker(g, x, y, h, selected);
            }
        }
    }

    private void marker(GuiGraphics g, int x, int y, int h, boolean selected) {
        if (selected) {
            g.fill(x, y, x + 2, y + h - 1, colors.marker());
        }
    }

    /** Une fabrication en attente : étiquette de flacon du médecin, fiche punaisée du policier. */
    public void queueRow(GuiGraphics g, int x, int y, int w, int h, boolean hovered) {
        switch (decor) {
            case PLATE -> {
                if (hovered) {
                    g.fill(x, y, x + w, y + h, colors.rowHover());
                }
            }
            case CLINIC -> {
                g.fill(x, y, x + w, y + h - 1, hovered ? colors.rowHover() : LABEL);
                g.fill(x - 2, y, x, y + h - 1, LABEL_BAND);
            }
            case BUREAU -> {
                g.fill(x - 2, y, x + w, y + h - 1, hovered ? colors.rowHover() : INDEX_CARD);
                // La punaise.
                g.fill(x - 3, y + 1, x - 1, y + 3, PIN);
            }
            case BARN -> {
                g.fill(x - 2, y, x + w, y + h - 1, hovered ? colors.rowHover() : TAG_PAPER);
                g.fill(x - 3, y, x - 2, y + h - 1, TWINE);
            }
        }
    }

    /** Sur la piste du détail : le formulaire tamponné du policier. Rien pour les autres métiers. */
    public void sheet(GuiGraphics g, int x, int y, int w, int h) {
        if (decor != Decor.BUREAU) {
            return;
        }
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, FORM);
        // La marge rouge pâle et le trou du classeur.
        g.fill(x + 4, y + 2, x + 5, y + h - 2, STAMP);
    }

    /** Le cachet du formulaire, dans la place que le texte laisse libre entre {@code top} et {@code bottom} : sinon rien. */
    public void seal(GuiGraphics g, int x, int w, int top, int bottom) {
        int radius = Math.min(10, (bottom - top - 3) / 2);
        if (decor == Decor.BARN && radius >= 7) {
            ear(g, x + w - 14 - radius, (top + bottom) / 2, radius);
        }
        if (decor != Decor.BUREAU || radius < 7) {
            return;
        }
        stamp(g, x + w - 14 - radius, (top + bottom) / 2, radius);
    }

    /** Un épi de blé marqué au fer, pâle pour ne pas gêner la lecture. */
    private static void ear(GuiGraphics g, int cx, int cy, int radius) {
        g.fill(cx, cy - radius + 2, cx + 1, cy + radius, PLANK_EDGE);
        for (int dy = -radius + 3; dy < radius - 4; dy += 3) {
            for (int i = 0; i < 3; i++) {
                g.fill(cx - 1 - i, cy + dy + 2 - i, cx - i, cy + dy + 4 - i, PLANK_EDGE);
                g.fill(cx + 1 + i, cy + dy + 2 - i, cx + 2 + i, cy + dy + 4 - i, PLANK_EDGE);
            }
        }
    }

    /** Le cachet rond : un anneau et ses deux barres, d'une encre pâle pour ne pas gêner la lecture. */
    private static void stamp(GuiGraphics g, int cx, int cy, int radius) {
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance <= radius && distance > radius - 1.6) {
                    g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, STAMP);
                }
            }
        }
        g.fill(cx - radius + 3, cy - 3, cx + radius - 2, cy - 2, STAMP);
        g.fill(cx - radius + 3, cy + 3, cx + radius - 2, cy + 4, STAMP);
    }

    /** La bande de scène de crime sous le titre du policier, la guirlande d'épis de l'agriculteur. */
    public void tape(GuiGraphics g, int x, int y, int w) {
        if (decor == Decor.BARN) {
            g.fill(x, y, x + w, y + 1, TWINE);
            for (int px = 3; px + 3 <= w; px += 9) {
                g.fill(x + px + 1, y, x + px + 2, y + 2, EAR);
                g.fill(x + px, y + 1, x + px + 1, y + 2, EAR);
                g.fill(x + px + 2, y + 1, x + px + 3, y + 2, EAR);
            }
            return;
        }
        if (decor != Decor.BUREAU) {
            return;
        }
        g.fill(x, y, x + w, y + 2, TAPE);
        for (int px = 0; px < w; px += 6) {
            g.fill(x + px, y, x + Math.min(w, px + 3), y + 1, TAPE_DARK);
            g.fill(x + Math.min(w, px + 1), y + 1, x + Math.min(w, px + 4), y + 2, TAPE_DARK);
        }
    }

    /** Le fond de la file : le liège du policier, la toile de jute de l'agriculteur. Rien pour les autres. */
    public void queueBoard(GuiGraphics g, int x, int y, int w, int h) {
        if (tileCork != null) {
            tile(g, tileCork, x + 1, y + 1, w - 2, h - 2);
        }
    }

    /** Un papier posé sur le liège ou la toile, sous un texte de la file. Rien pour les autres métiers. */
    public void note(GuiGraphics g, int x, int y, int w, int h) {
        if (tileCork != null) {
            g.fill(x, y, x + w, y + h, decor == Decor.BARN ? TAG_PAPER : FORM);
            g.fill(x, y + h, x + w, y + h + 1, 0x60000000);
        }
    }

    /** La bande sobre d'une ligne choisie ou survolée. */
    private void band(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        if (selected) {
            g.fill(x, y, x + w, y + h, colors.rowSelected());
            g.fill(x, y, x + 2, y + h, colors.marker());
        } else if (hovered) {
            g.fill(x, y, x + w, y + h, colors.rowHover());
        }
    }
}
