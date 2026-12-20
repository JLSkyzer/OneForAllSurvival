package dev.oneforallsurvival.mine;

/**
 * La zone jouable de la mine : un carré de côté {@code 2 * half} centré sur ({@code centerX}, {@code centerZ}).
 * Règle pure : le mur invisible et la génération hors zone s'y réfèrent.
 */
public record MineZone(int centerX, int centerZ, int half) {

    /** La marge laissée entre le joueur repoussé et le mur, en blocs. */
    private static final double MARGIN = 0.5;

    public static MineZone ofSize(int size) {
        return new MineZone(0, 0, Math.max(8, size / 2));
    }

    public static MineZone fromConfig() {
        return ofSize(MineConfig.size());
    }

    public boolean contains(double x, double z) {
        return Math.abs(x - centerX) <= half && Math.abs(z - centerZ) <= half;
    }

    /** La coordonnée ramenée dans la zone (à {@link #MARGIN} du mur). */
    public double clampX(double x) {
        return Math.max(centerX - half + MARGIN, Math.min(centerX + half - MARGIN, x));
    }

    public double clampZ(double z) {
        return Math.max(centerZ - half + MARGIN, Math.min(centerZ + half - MARGIN, z));
    }

    /** Le chunk touche la zone (un chunk qui la déborde en partie est généré en entier). */
    public boolean intersectsChunk(int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        return minX + 15 >= centerX - half && minX <= centerX + half
                && minZ + 15 >= centerZ - half && minZ <= centerZ + half;
    }
}
