package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import java.util.Locale;

/**
 * La surcouche d'appel (le téléphone fermé pendant un appel), règle pure sans Minecraft : quand elle se montre, où sont
 * son panneau et ses deux boutons (raccrocher, ouvrir le téléphone), lequel un clic touche, et comment s'écrit la
 * durée. Les coordonnées sont celles de l'interface du jeu (pixels d'interface, origine en haut à gauche). Aucun bouton
 * « micro » : la voix d'un appel est celle de Simple Voice Chat, avec sa propre touche (parler, couper).
 */
public final class CallOverlayModel {

    public static final int PANEL_WIDTH = 150;
    public static final int PANEL_HEIGHT = 30;
    public static final int MARGIN = 4;
    public static final int BUTTON = 22;
    private static final int GAP = 3;
    /** Le code de « aucune touche » (GLFW_KEY_UNKNOWN) : les touches de la surcouche ne sont assignées à rien par défaut. */
    public static final int DEFAULT_KEY = -1;

    private CallOverlayModel() {}

    /** Ce qu'un clic touche. */
    public enum Hit { NONE, HANGUP, OPEN }

    public record Rect(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /** Le panneau et ses deux boutons. */
    public record Layout(Rect panel, Rect hangup, Rect open) {}

    /**
     * La surcouche se montre pendant un appel qui sonne côté appelant ou qui est décroché, quand aucun écran du téléphone
     * n'est ouvert (il montre déjà l'appel) et que le viseur de l'appareil photo n'est pas ouvert.
     */
    public static boolean visible(Phase phase, boolean phoneScreenOpen, boolean cameraActive) {
        return (phase == Phase.ACTIVE || phase == Phase.OUTGOING) && !phoneScreenOpen && !cameraActive;
    }

    /** En bas à droite de l'interface ; les deux boutons côte à côte, à droite du panneau. */
    public static Layout layout(int guiWidth, int guiHeight) {
        int w = Math.min(PANEL_WIDTH, Math.max(0, guiWidth - 2 * MARGIN));
        Rect panel = new Rect(Math.max(0, guiWidth - w - MARGIN), Math.max(0, guiHeight - PANEL_HEIGHT - MARGIN), w,
                PANEL_HEIGHT);
        int top = panel.y() + (PANEL_HEIGHT - BUTTON) / 2;
        int openX = panel.x() + panel.width() - BUTTON - GAP;
        int hangupX = openX - BUTTON - GAP;
        return new Layout(panel, new Rect(hangupX, top, BUTTON, BUTTON), new Rect(openX, top, BUTTON, BUTTON));
    }

    /** La largeur qui reste au texte (nom et durée), à gauche des boutons. */
    public static int textWidth(Layout layout) {
        return Math.max(0, layout.hangup().x() - layout.panel().x() - 2 * GAP);
    }

    public static Hit hit(Layout layout, double x, double y) {
        if (layout.hangup().contains(x, y)) {
            return Hit.HANGUP;
        }
        return layout.open().contains(x, y) ? Hit.OPEN : Hit.NONE;
    }

    /** Le panneau entier : un clic dedans, hors d'un bouton, ne touche rien mais ne doit pas traverser vers le jeu. */
    public static boolean inPanel(Layout layout, double x, double y) {
        return layout.panel().contains(x, y);
    }

    /** {@code m:ss}, ou {@code h:mm:ss} au-delà d'une heure ; une durée négative vaut zéro. */
    public static String duration(long seconds) {
        long s = Math.max(0L, seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long r = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, r) : String.format(Locale.ROOT, "%d:%02d", m, r);
    }
}
