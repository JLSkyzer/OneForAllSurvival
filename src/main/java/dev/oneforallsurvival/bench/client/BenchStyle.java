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
 * blanc, inox, papier d'ordonnance, vert d'eau, croix rouge). La disposition des panneaux ne change pas d'un métier
 * à l'autre.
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

    /** Comment les lignes sont posées : de simples bandes, ou les fiches, tiroirs et étiquettes du médecin. */
    private final boolean furnished;
    private final Colors colors;
    private final ResourceLocation tilePlate;
    private final ResourceLocation tileWell;
    private final ResourceLocation tileBar;
    private final ResourceLocation frame;
    private final ResourceLocation rivetSprite;
    private final ResourceLocation slotSprite;
    private final ResourceLocation buttonSprite;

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

    public static final BenchStyle ENGINEER = new BenchStyle("bench", false, new Colors(
            BenchTheme.BRASS_LIGHT, BenchTheme.BRASS, BenchTheme.TEXT, BenchTheme.TEXT_DIM, BenchTheme.TEXT_OK,
            BenchTheme.TEXT_BAD, BenchTheme.TEXT_ON_BRASS, BenchTheme.TEXT_DISABLED, BenchTheme.BRASS_LIGHT,
            0xFFFFFFFF, true, BenchTheme.BRASS, BenchTheme.BRASS_LIGHT, BenchTheme.BRASS_DARK, BenchTheme.METAL_DARK,
            BenchTheme.METAL_DARK, BenchTheme.METAL_SHADOW, BenchTheme.ROW_HOVER, BenchTheme.ROW_SELECTED,
            BenchTheme.WELL, BenchTheme.WELL_EDGE, BenchTheme.WELL_LIP, 0x40FFE9B0,
            0, BenchTheme.TEXT, BenchTheme.TEXT_DIM));

    public static final BenchStyle DOCTOR = new BenchStyle("doctor_bench", true, new Colors(
            0xFF0B454E, 0xFF0F5F68, 0xFF1C2A2F, 0xFF42545A, 0xFF1A6332,
            0xFFA61F18, 0xFF06302F, 0xFF66777B, 0xFF0B454E,
            0xFF06242A, false, 0xFFC22A22, 0xFFD4F4EC, 0xFF2F8C80, 0xFFFFFFFF,
            0xFF2E3F44, 0xFFA9BAB8, 0xFFE0F2EE, 0xFFC4E8E0,
            0xFFF7F5EC, 0xFF7F9694, 0xFFFFFFFF, 0x40FFFFFF,
            0xFF0F5F68, 0xFFFFFFFF, 0xFFD0E8E4));

    private BenchStyle(String prefix, boolean furnished, Colors colors) {
        this.furnished = furnished;
        this.colors = colors;
        this.tilePlate = gui(prefix + "_metal");
        this.tileWell = gui(prefix + "_well");
        this.tileBar = gui(prefix + "_brass");
        this.frame = gui(prefix + "_frame");
        this.rivetSprite = gui(prefix + "_rivet");
        this.slotSprite = gui(prefix + "_slot");
        this.buttonSprite = gui(prefix + "_button");
    }

    private static ResourceLocation gui(String name) {
        return new ResourceLocation(OneForAllSurvival.MODID, "textures/gui/" + name + ".png");
    }

    /** L'habillage de l'établi de ce métier. */
    public static BenchStyle of(BenchKind kind) {
        return switch (kind) {
            // Le policier porte l'habillage de l'ingénieur en attendant le sien (lot P2, tâche 2).
            case ENGINEER, POLICE -> ENGINEER;
            case DOCTOR -> DOCTOR;
        };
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

    /** Un rivet (ingénieur) ou une petite croix rouge (médecin) de 4 pixels. */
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

    /** Un onglet de la colonne de gauche : chez le médecin, une fiche cartonnée. */
    public void tabRow(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        if (!furnished) {
            band(g, x, y, w, h, selected, hovered);
            return;
        }
        g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? CARD_HOVER : CARD);
        g.fill(x, y + h - 2, x + w, y + h - 1, CARD_EDGE);
        if (selected) {
            g.fill(x, y, x + 2, y + h - 1, colors.marker());
        }
    }

    /** Une ligne de la liste des recettes : chez le médecin, la façade d'un tiroir à médicaments. */
    public void listRow(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        if (!furnished) {
            band(g, x, y, w, h, selected, hovered);
            return;
        }
        g.fill(x, y, x + w, y + h - 1, selected ? colors.rowSelected() : hovered ? colors.rowHover() : DRAWER);
        g.fill(x, y + h - 1, x + w, y + h, DRAWER_GAP);
        if (selected) {
            g.fill(x, y, x + 2, y + h - 1, colors.marker());
        }
    }

    /** Une fabrication en attente : chez le médecin, l'étiquette d'un flacon. */
    public void queueRow(GuiGraphics g, int x, int y, int w, int h, boolean hovered) {
        if (!furnished) {
            if (hovered) {
                g.fill(x, y, x + w, y + h, colors.rowHover());
            }
            return;
        }
        g.fill(x, y, x + w, y + h - 1, hovered ? colors.rowHover() : LABEL);
        g.fill(x - 2, y, x, y + h - 1, LABEL_BAND);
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
