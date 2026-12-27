package dev.oneforallsurvival.phone.net;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.util.RandomSource;

/**
 * Les numéros de téléphone. Deux plans, tous deux lus par {@link #parse} :
 * <ul>
 *   <li>la ligne d'office de chaque téléphone : « 555-xxxx » (« 555 » et quatre chiffres, sept chiffres sans
 *       séparateur) ;</li>
 *   <li>les anciennes cartes SIM : « 06 » suivi de huit chiffres, comme un mobile français (cartes déjà émises, ou
 *       réseau d'opérateurs quand {@code freeLine} est faux).</li>
 * </ul>
 * Règle pure.
 */
public final class SimNumbers {

    /** Nombre maximal de tirages avant d'abandonner (le plan de numérotation compte 100 millions de numéros). */
    private static final int MAX_DRAWS = 1000;

    private static final String PREFIX = "06";
    private static final int DIGITS = 10;

    private static final String FREE_PREFIX = "555";
    private static final int FREE_DIGITS = 7;

    private SimNumbers() {}

    /**
     * Tire un numéro de carte SIM (« 06 » et huit chiffres) que {@code taken} ne retient pas. Au plus
     * {@value #MAX_DRAWS} tirages ; si tous sont pris, le plan de numérotation est saturé (ou {@code taken} est faux) :
     * {@link IllegalStateException}. Les chiffres sont toujours ASCII, quelle que soit la langue par défaut de la JVM
     * ({@link Locale#ROOT}) : {@link #parse} ne lit que de l'ASCII.
     */
    public static String draw(RandomSource random, Predicate<String> taken) {
        for (int i = 0; i < MAX_DRAWS; i++) {
            String number = PREFIX + String.format(Locale.ROOT, "%08d", random.nextInt(100_000_000));
            if (!taken.test(number)) {
                return number;
            }
        }
        throw new IllegalStateException("aucun numéro libre après " + MAX_DRAWS + " tirages");
    }

    /**
     * Tire un numéro de ligne d'office, « 555 » et quatre chiffres (sept chiffres sans séparateur), que {@code taken} ne
     * retient pas. Le plan compte 10 000 numéros : au plus {@value #MAX_DRAWS} tirages au hasard, puis un balayage
     * complet, de sorte que seul un plan réellement plein lève {@link IllegalStateException}.
     */
    public static String drawFree(RandomSource random, Predicate<String> taken) {
        for (int i = 0; i < MAX_DRAWS; i++) {
            String number = FREE_PREFIX + String.format(Locale.ROOT, "%04d", random.nextInt(10_000));
            if (!taken.test(number)) {
                return number;
            }
        }
        for (int n = 0; n < 10_000; n++) {
            String number = FREE_PREFIX + String.format(Locale.ROOT, "%04d", n);
            if (!taken.test(number)) {
                return number;
            }
        }
        throw new IllegalStateException("plan de numérotation 555 plein");
    }

    /** Ce numéro (propre, sans séparateur) est-il une ligne d'office « 555-xxxx » ? */
    public static boolean isFree(String number) {
        return number != null && number.length() == FREE_DIGITS && number.startsWith(FREE_PREFIX);
    }

    /**
     * « 5551234 » devient « 555-1234 » ; « 0612345678 » devient « 06 12 34 56 78 ». Un texte qui n'est pas un numéro est
     * rendu tel quel : c'est un affichage, il ne doit jamais lever ({@code format(null)} rend donc {@code null}).
     */
    public static String format(String number) {
        Optional<String> clean = parse(number);
        if (clean.isEmpty()) {
            return number;
        }
        String n = clean.get();
        if (isFree(n)) {
            return FREE_PREFIX + "-" + n.substring(3);
        }
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < DIGITS; i += 2) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(n, i, i + 2);
        }
        return sb.toString();
    }

    /**
     * Lit un numéro saisi, avec ou sans espaces ni tiret : « 555 » et quatre chiffres, ou dix chiffres dont le premier
     * couple vaut « 06 ». Rend les chiffres seuls, ou rien. Tout autre caractère (lettre, tabulation, chiffre d'une autre
     * écriture, pleine chasse comprise) refuse le texte.
     */
    public static Optional<String> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        StringBuilder digits = new StringBuilder(DIGITS);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ' || c == '-') {
                continue;
            }
            if (c < '0' || c > '9' || digits.length() >= DIGITS) {
                return Optional.empty();
            }
            digits.append(c);
        }
        if (digits.length() == FREE_DIGITS && digits.substring(0, 3).equals(FREE_PREFIX)) {
            return Optional.of(digits.toString());
        }
        if (digits.length() != DIGITS || !digits.substring(0, 2).equals(PREFIX)) {
            return Optional.empty();
        }
        return Optional.of(digits.toString());
    }
}
