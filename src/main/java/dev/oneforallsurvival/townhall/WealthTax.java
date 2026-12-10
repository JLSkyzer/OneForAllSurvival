package dev.oneforallsurvival.townhall;

/**
 * Les règles de l'impôt sur les coffres-forts et les pièces portées (lot M2, tâche 1), sans Minecraft : un taux par jour
 * sur ce qui dépasse le seuil exempté, arrondi au cuivre inférieur.
 */
public final class WealthTax {

    private WealthTax() {}

    /** L'impôt d'un jour sur {@code total} cuivres : rien jusqu'à {@code exemption}, puis {@code percent} % du reste. */
    public static long due(long total, long exemption, int percent) {
        if (percent <= 0 || total <= exemption) {
            return 0L;
        }
        long over = total - exemption;
        // En deux parts : « over * percent » déborderait pour les très grandes sommes.
        return over / 100L * percent + (over % 100L * percent + 99L) / 100L; // MUTATION
    }

    /**
     * Ce que les pièces portées paient pour un jour dont {@code base} (coffre et attente) a déjà été imposé de
     * {@code taken} : l'impôt sur le tout moins ce qui est déjà pris, jamais plus que {@code carried}. Le seuil n'est
     * ainsi compté qu'une fois.
     */
    public static long carriedDue(long base, long taken, long carried, long exemption, int percent) {
        long all = base + carried;
        if (all < 0L) {
            all = Long.MAX_VALUE;
        }
        return Math.max(0L, Math.min(carried, due(all, exemption, percent) - taken));
    }
}
