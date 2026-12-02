package dev.oneforallsurvival.phone.client.facetime;

import dev.oneforallsurvival.client.web.WebScreen.Rect;

/** Où va la vignette de soi dans le cadre de FaceTime (lot T4, tâche 9), sans Minecraft (testable). */
public final class FaceTimeLayout {

    /** Marge entre la vignette et le bord du cadre, en pixels d'interface au moins. */
    private static final int MARGIN = 4;

    private FaceTimeLayout() {}

    /** Le tiers du cadre, dans son coin bas droit ; toujours entièrement dans le cadre. */
    public static Rect selfRect(Rect view) {
        int w = Math.max(1, view.width() / 3);
        int h = Math.max(1, view.height() / 3);
        int m = Math.min(MARGIN, Math.max(0, Math.min(view.width() - w, view.height() - h)));
        return new Rect(view.x() + view.width() - w - m, view.y() + view.height() - h - m, w, h);
    }
}
