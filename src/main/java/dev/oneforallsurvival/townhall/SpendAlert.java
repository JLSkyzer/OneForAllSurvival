package dev.oneforallsurvival.townhall;

/** La règle de l'alerte de dépense du trésor, pure (JUnit). */
public final class SpendAlert {

    private SpendAlert() {}

    /**
     * Cette dépense prévient-elle l'équipe ? Jamais si {@code threshold} est nul ou négatif (alerte coupée) ; oui si la
     * dépense seule atteint le seuil ; oui aussi, une seule fois, quand elle fait franchir le seuil au total du jour du
     * même auteur ({@code spentBefore} : ce qu'il avait dépensé avant elle) : contre la dépense découpée.
     */
    public static boolean alert(long amount, long spentBefore, long threshold) {
        if (threshold <= 0L || amount <= 0L) {
            return false;
        }
        if (amount >= threshold) {
            return true;
        }
        long total = Long.MAX_VALUE - spentBefore < amount ? Long.MAX_VALUE : spentBefore + amount;
        return spentBefore < threshold && threshold <= total;
    }
}
