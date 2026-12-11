package dev.oneforallsurvival.police;

import java.util.Optional;

/** Les règles pures d'une contravention (lot P2) : le motif libre, ses bornes, et le motif enregistré à la facture. */
public final class FineRules {

    /** Longueur maximale d'un libellé, celle des motifs du barème. */
    public static final int LABEL_MAX = 48;

    private static final String PREFIX = "Contravention : ";

    private FineRules() {}

    /** Le libellé libre sans « § » ni caractère de contrôle ; vide s'il ne reste rien ou s'il est trop long. */
    public static Optional<String> cleanLabel(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        StringBuilder out = new StringBuilder();
        raw.codePoints()
                .filter(c -> !Character.isISOControl(c) && c != '§' && Character.getType(c) != Character.FORMAT)
                .forEach(out::appendCodePoint);
        String label = out.toString().strip();
        return label.isEmpty() || label.length() > LABEL_MAX ? Optional.empty() : Optional.of(label);
    }

    /** Un montant libre va de 1 cuivre au plafond. */
    public static boolean freeAmountOk(long amount, long max) {
        return amount >= 1L && amount <= max;
    }

    /** Le motif gardé au registre des factures. */
    public static String reason(String label) {
        return PREFIX + label;
    }

    /** Le libellé d'un motif enregistré ; le motif entier s'il n'a pas cette forme. */
    public static String label(String reason) {
        return reason.startsWith(PREFIX) ? reason.substring(PREFIX.length()) : reason;
    }
}
