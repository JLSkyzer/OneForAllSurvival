package dev.oneforallsurvival.medical.client;

import java.util.function.ToIntFunction;

/**
 * La mise en page de l'écran « à terre » (lot M2, tâche 3), pure : un bandeau sombre au-dessus du chat (le joueur à
 * terre peut parler, et le bandeau est dessiné par-dessus le chat : plus bas, il en cachait les lignes ; revue du
 * 2026-12-09) et des barres de vie et de faim (le joueur à terre garde sa barre d'objets : le téléphone s'y choisit,
 * Q4), une croix et « À terre » sur la
 * première ligne, « Relevé seul dans 4:32 » sur la deuxième, « Un médecin peut vous relever plus tôt. » sur la
 * troisième. Un texte trop large rétrécit jusqu'à {@link #MIN_SCALE}, puis se coupe. Testée sans le jeu
 * ({@code DownedOverlayLayoutTest}).
 */
public final class DownedOverlayLayout {

    public static final String KEY_TITLE = "overlay.oneforallsurvival.downed.title";
    public static final String KEY_TIME = "overlay.oneforallsurvival.downed.time";
    public static final String KEY_HINT = "overlay.oneforallsurvival.downed.hint";

    /** Plancher de lisibilité d'un texte rétréci (leçon du 2026-11-24). */
    public static final float MIN_SCALE = 0.75f;
    public static final float TITLE_SCALE = 1.5f;
    /** Côté de la croix, à gauche du titre. */
    public static final int ICON = 11;

    static final int MARGIN = 6;
    static final int PAD = 5;
    static final int ICON_GAP = 4;
    static final int LINE_GAP = 3;
    static final int FONT_H = 9;
    /** Jour laissé sous le bandeau, au plus juste : barre d'objets (22), expérience, cœurs et faim (jusqu'à 62 px du bas). */
    static final int BOTTOM_CLEAR = 64;
    /**
     * Jour laissé sous le bandeau pour le chat : il part à 40 px du bas et monte de dix lignes (90 px) quand il est plein.
     * Sur une interface trop basse pour tout loger, le bandeau se pose au plus haut sous la silhouette de First Aid.
     */
    static final int CHAT_CLEAR = 134;
    /** Sous la silhouette de First Aid (65 px) et les icônes d'effets, dans les coins du haut. */
    static final int TOP_CLEAR = 68;

    private DownedOverlayLayout() {}

    /** Une ligne de texte : coin haut gauche, largeur occupée (à l'échelle), échelle, texte à dessiner. */
    public record Line(String text, int x, int y, int w, float scale) {}

    public record Layout(int bandX, int bandY, int bandW, int bandH, int iconX, int iconY, Line title, Line time,
            Line hint) {}

    /** Le temps restant à l'écran : « m:ss », arrondi vers le haut (0:00 seulement à zéro tic). */
    public static String formatTime(int ticksLeft) {
        int seconds = (Math.max(0, ticksLeft) + 19) / 20;
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /** La mise en page pour une interface de {@code width} x {@code height} pixels (à l'échelle). */
    public static Layout compute(int width, int height, String title, String time, String hint,
            ToIntFunction<String> font) {
        int bandW = Math.min(width - 2 * MARGIN, 320);
        int bandX = (width - bandW) / 2;
        int inner = bandW - 2 * PAD;
        int titleH = Math.round(FONT_H * TITLE_SCALE);
        int bandH = PAD + titleH + LINE_GAP + FONT_H + LINE_GAP + FONT_H + PAD;
        int bandY = Math.max(MARGIN, Math.min(height - BOTTOM_CLEAR - bandH,
                Math.max(TOP_CLEAR, height - CHAT_CLEAR - bandH)));

        Line t = fit(title, TITLE_SCALE, inner - ICON - ICON_GAP, font);
        int group = ICON + ICON_GAP + t.w();
        int groupX = bandX + (bandW - group) / 2;
        int iconY = bandY + PAD + (titleH - ICON) / 2;
        Line titleLine = new Line(t.text(), groupX + ICON + ICON_GAP, bandY + PAD + (titleH - Math.round(FONT_H * t.scale())) / 2,
                t.w(), t.scale());
        Line timeLine = centered(fit(time, 1f, inner, font), bandX, bandW, bandY + PAD + titleH + LINE_GAP);
        Line hintLine = centered(fit(hint, 1f, inner, font), bandX, bandW, timeLine.y() + FONT_H + LINE_GAP);
        return new Layout(bandX, bandY, bandW, bandH, groupX, iconY, titleLine, timeLine, hintLine);
    }

    private static Line centered(Line l, int bandX, int bandW, int y) {
        return new Line(l.text(), bandX + (bandW - l.w()) / 2, y, l.w(), l.scale());
    }

    /** Le texte à son échelle de départ, rétréci jusqu'à {@link #MIN_SCALE} pour tenir en {@code width}, puis coupé. */
    static Line fit(String text, float base, int width, ToIntFunction<String> font) {
        float scale = base;
        int w = Math.round(font.applyAsInt(text) * scale);
        if (w > width && font.applyAsInt(text) > 0) {
            scale = Math.max(Math.min(base, MIN_SCALE), (float) width / font.applyAsInt(text));
            w = Math.round(font.applyAsInt(text) * scale);
        }
        String shown = text;
        if (w > width) {
            int room = (int) Math.floor(width / scale);
            shown = CareScreenLayout.cut(text, room, font);
            w = Math.round(font.applyAsInt(shown) * scale);
        }
        return new Line(shown, 0, 0, w, scale);
    }
}
