package dev.oneforallsurvival.phone.client.camera;

/**
 * Le zoom de la molette du viseur, règle pure : un facteur de 1 (aucun zoom) à un maximum réglable
 * ({@code zoomMaxPercent}), changé de {@value #STEP} par cran de molette (multiplicatif : chaque cran paraît pareil), remis à 1
 * en quittant le viseur. Le champ de vision montré est celui du jeu réduit par ce facteur ({@link #zoomedFov}) : la photo
 * et la vidéo prennent donc le zoom en compte, puisqu'elles lisent l'image rendue.
 */
public final class CameraZoom {

    /** Rapport d'un cran de molette. */
    public static final double STEP = 1.15;
    /** Un cran de molette plus petit que cela (défilement fin) est ignoré. */
    private static final double DEAD_ZONE = 1e-3;

    private double zoom = 1.0;

    public double zoom() {
        return zoom;
    }

    /** Le zoom en pour cent (100 = aucun zoom). */
    public int percent() {
        return (int) Math.round(zoom * 100.0);
    }

    public boolean zoomed() {
        return zoom > 1.0 + 1e-9;
    }

    /**
     * Un défilement de {@code notches} crans (positif : vers l'avant, on zoome), sans dépasser {@code maxPercent}/100.
     * Rend vrai si le zoom a changé.
     */
    public boolean scroll(double notches, int maxPercent) {
        if (Double.isNaN(notches) || Double.isInfinite(notches) || Math.abs(notches) < DEAD_ZONE) {
            return false;
        }
        double max = Math.max(1.0, maxPercent / 100.0);
        double next = Math.max(1.0, Math.min(max, zoom * Math.pow(STEP, notches)));
        boolean changed = Math.abs(next - zoom) > 1e-9;
        zoom = next;
        return changed;
    }

    /** Un réglage de maximum qui baisse : le zoom en cours le suit. */
    public void clamp(int maxPercent) {
        zoom = Math.max(1.0, Math.min(Math.max(1.0, maxPercent / 100.0), zoom));
    }

    public void reset() {
        zoom = 1.0;
    }

    /**
     * Le champ de vision (degrés) qui montre {@code zoom} fois plus gros : la tangente de la moitié du champ est divisée
     * par le facteur, comme le fait une vraie focale. Un facteur inférieur ou égal à 1 laisse le champ tel quel.
     */
    public static double zoomedFov(double fovDegrees, double zoom) {
        if (zoom <= 1.0 || Double.isNaN(zoom) || fovDegrees <= 0.0 || fovDegrees >= 179.0) {
            return fovDegrees;
        }
        double half = Math.toRadians(fovDegrees) / 2.0;
        return Math.toDegrees(2.0 * Math.atan(Math.tan(half) / zoom));
    }
}
