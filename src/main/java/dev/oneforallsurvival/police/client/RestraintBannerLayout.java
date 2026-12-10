package dev.oneforallsurvival.police.client;

import java.util.function.ToIntFunction;

/**
 * La mise en page du bandeau du menotté (lot P1, tâche 5), pure : en haut, centré, entre la silhouette de First Aid (coin
 * haut gauche) et les icônes d'effets (coin haut droit). Une ligne quand la phrase entière tient, sinon « Menotté » puis
 * « maintenez [X] pour vous débattre » ; une ligne trop longue rétrécit jusqu'à {@link #MIN_SCALE}, puis se coupe. Testée
 * sans le jeu ({@code RestraintBannerLayoutTest}).
 */
public final class RestraintBannerLayout {

    public static final String KEY_FULL = "overlay.oneforallsurvival.police.cuffed";
    public static final String KEY_TITLE = "overlay.oneforallsurvival.police.cuffed.title";
    public static final String KEY_HINT = "overlay.oneforallsurvival.police.cuffed.hint";

    /** Plancher de lisibilité d'un texte rétréci (leçon du 2026-11-24). */
    public static final float MIN_SCALE = 0.75f;
    /** Jour laissé de chaque côté : silhouette de First Aid à gauche, une icône d'effet à droite. */
    public static final int SIDE = 48;
    static final int TOP = 4;
    static final int PAD_X = 6;
    static final int PAD_Y = 4;
    static final int LINE_GAP = 2;
    static final int FONT_H = 9;

    private RestraintBannerLayout() {}

    /** Une ligne de texte : coin haut gauche, largeur occupée (à l'échelle), échelle, texte à dessiner. */
    public record Line(String text, int x, int y, int w, float scale) {}

    /** {@code second} est nul quand la phrase tient sur une ligne. */
    public record Layout(int bandX, int bandY, int bandW, int bandH, Line first, Line second) {}

    /** La mise en page pour une interface de {@code width} pixels de large (à l'échelle). */
    public static Layout compute(int width, String full, String title, String hint, ToIntFunction<String> font) {
        int room = Math.max(1, width - 2 * SIDE - 2 * PAD_X);
        int fullW = font.applyAsInt(full);
        if (fullW <= room) {
            int bandW = fullW + 2 * PAD_X;
            int bandX = (width - bandW) / 2;
            return new Layout(bandX, TOP, bandW, FONT_H + 2 * PAD_Y,
                    new Line(full, bandX + PAD_X, TOP + PAD_Y, fullW, 1f), null);
        }
        Line a = fit(title, room, font);
        Line b = fit(hint, room, font);
        int bandW = Math.max(a.w(), b.w()) + 2 * PAD_X;
        int bandX = (width - bandW) / 2;
        int firstY = TOP + PAD_Y;
        int secondY = firstY + FONT_H + LINE_GAP;
        return new Layout(bandX, TOP, bandW, 2 * FONT_H + LINE_GAP + 2 * PAD_Y,
                new Line(a.text(), bandX + (bandW - a.w()) / 2, firstY, a.w(), a.scale()),
                new Line(b.text(), bandX + (bandW - b.w()) / 2, secondY, b.w(), b.scale()));
    }

    private static Line fit(String text, int room, ToIntFunction<String> font) {
        int raw = font.applyAsInt(text);
        float scale = raw <= room ? 1f : Math.max(MIN_SCALE, (float) room / raw);
        String shown = text;
        if (raw * scale > room + 0.5f) {
            int max = (int) (room / scale);
            while (!shown.isEmpty() && font.applyAsInt(shown + "…") > max) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        return new Line(shown, 0, 0, Math.min(room, Math.round(font.applyAsInt(shown) * scale)), scale);
    }
}
