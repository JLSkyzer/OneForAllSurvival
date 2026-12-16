package dev.oneforallsurvival.casino.roulette;

import java.util.Arrays;
import java.util.Optional;

/**
 * Une mise de la roulette européenne (cahier du casino, feature 114) : un genre et les numéros qu'elle couvre. Pur, sans
 * Minecraft (JUnit). Le serveur ne croit jamais le client : {@link #fromWire} reconstruit la mise à partir de son genre et de
 * deux paramètres, et refuse toute combinaison qui n'existe pas sur le tapis (un « cheval » de deux numéros éloignés, par
 * exemple, paierait 17 contre 1 sans y avoir droit).
 *
 * <p>Disposition du tapis : le numéro {@code n} (1 à 36) est dans la transversale {@code (n-1)/3} (0 à 11) et sur la ligne
 * {@code (n-1)%3} (0 = 1, 4, 7… en bas ; 2 = 3, 6, 9… en haut). Le 0 est à gauche, contre les trois lignes.
 */
public final class RouletteBet {

    /** Les genres de mise, avec ce qu'ils paient (« N contre 1 », la mise rendue en plus). */
    public enum Kind {
        STRAIGHT(35), SPLIT(17), STREET(11), CORNER(8), DOZEN(2), COLUMN(2),
        RED(1), BLACK(1), EVEN(1), ODD(1), LOW(1), HIGH(1);

        private final int multiplier;

        Kind(int multiplier) {
            this.multiplier = multiplier;
        }

        /** Le gain pour une mise de 1 : « contre 1 ». */
        public int multiplier() {
            return multiplier;
        }

        /** Une mise simple (rouge, noir, pair, impair, manque, passe) : perdue sur le 0 comme toute autre, pour 1 contre 1. */
        public boolean even() {
            return multiplier == 1;
        }

        public static Optional<Kind> of(int ordinal) {
            Kind[] all = values();
            return ordinal >= 0 && ordinal < all.length ? Optional.of(all[ordinal]) : Optional.empty();
        }
    }

    public static final int NUMBERS = 37;
    private static final int[] RED_NUMBERS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36};

    private final Kind kind;
    private final int[] numbers;
    private final long mask;

    private RouletteBet(Kind kind, int... numbers) {
        this.kind = kind;
        this.numbers = numbers.clone();
        Arrays.sort(this.numbers);
        long bits = 0L;
        for (int n : this.numbers) {
            bits |= 1L << n;
        }
        this.mask = bits;
    }

    public Kind kind() {
        return kind;
    }

    public int[] numbers() {
        return numbers.clone();
    }

    /** Vrai si cette mise gagne quand la bille tombe sur {@code number}. */
    public boolean covers(int number) {
        return number >= 0 && number < NUMBERS && (mask & (1L << number)) != 0L;
    }

    public int multiplier() {
        return kind.multiplier();
    }

    public static boolean isRed(int number) {
        return Arrays.binarySearch(RED_NUMBERS, number) >= 0;
    }

    public static boolean isBlack(int number) {
        return number >= 1 && number <= 36 && !isRed(number);
    }

    // ---------------------------------------------------------------------------------------------
    // Fabriques : elles refusent ce qui n'existe pas sur le tapis (vide)
    // ---------------------------------------------------------------------------------------------

    public static Optional<RouletteBet> straight(int n) {
        return n >= 0 && n <= 36 ? Optional.of(new RouletteBet(Kind.STRAIGHT, n)) : Optional.empty();
    }

    /** Deux numéros voisins : 0 avec 1, 2 ou 3 ; sinon deux numéros d'une même transversale (écart 1) ou de transversales voisines (écart 3). */
    public static Optional<RouletteBet> split(int a, int b) {
        if (a > b) {
            return split(b, a);
        }
        if (a < 0 || b > 36 || a == b) {
            return Optional.empty();
        }
        boolean zero = a == 0 && b <= 3;
        boolean vertical = a >= 1 && b - a == 1 && (a - 1) / 3 == (b - 1) / 3;
        boolean horizontal = a >= 1 && b - a == 3;
        return zero || vertical || horizontal ? Optional.of(new RouletteBet(Kind.SPLIT, a, b)) : Optional.empty();
    }

    /** La transversale d'indice 0 à 11 : trois numéros d'une même colonne du tapis. */
    public static Optional<RouletteBet> street(int index) {
        return index >= 0 && index <= 11
                ? Optional.of(new RouletteBet(Kind.STREET, index * 3 + 1, index * 3 + 2, index * 3 + 3)) : Optional.empty();
    }

    /** Le carré dont {@code lowest} est le plus petit numéro (ni en haut du tapis ni à son bord droit), ou 0 pour 0-1-2-3. */
    public static Optional<RouletteBet> corner(int lowest) {
        if (lowest == 0) {
            return Optional.of(new RouletteBet(Kind.CORNER, 0, 1, 2, 3));
        }
        if (lowest < 1 || lowest > 32 || (lowest - 1) % 3 == 2) {
            return Optional.empty();
        }
        return Optional.of(new RouletteBet(Kind.CORNER, lowest, lowest + 1, lowest + 3, lowest + 4));
    }

    /** La douzaine 1 (1 à 12), 2 (13 à 24) ou 3 (25 à 36). */
    public static Optional<RouletteBet> dozen(int index) {
        if (index < 1 || index > 3) {
            return Optional.empty();
        }
        int[] list = new int[12];
        for (int i = 0; i < 12; i++) {
            list[i] = (index - 1) * 12 + 1 + i;
        }
        return Optional.of(new RouletteBet(Kind.DOZEN, list));
    }

    /** La colonne 1 (1, 4, 7…), 2 (2, 5, 8…) ou 3 (3, 6, 9…). */
    public static Optional<RouletteBet> column(int index) {
        if (index < 1 || index > 3) {
            return Optional.empty();
        }
        int[] list = new int[12];
        for (int i = 0; i < 12; i++) {
            list[i] = index + 3 * i;
        }
        return Optional.of(new RouletteBet(Kind.COLUMN, list));
    }

    /** Une mise simple : rouge, noir, pair, impair, 1 à 18 ou 19 à 36. */
    public static Optional<RouletteBet> simple(Kind kind) {
        if (!kind.even()) {
            return Optional.empty();
        }
        int[] list = new int[18];
        int count = 0;
        for (int n = 1; n <= 36; n++) {
            boolean in = switch (kind) {
                case RED -> isRed(n);
                case BLACK -> isBlack(n);
                case EVEN -> n % 2 == 0;
                case ODD -> n % 2 == 1;
                case LOW -> n <= 18;
                case HIGH -> n >= 19;
                default -> false;
            };
            if (in) {
                list[count++] = n;
            }
        }
        return Optional.of(new RouletteBet(kind, list));
    }

    /**
     * La mise décrite par un paquet du client : le genre et deux paramètres (le numéro, les deux numéros, l'indice de la
     * transversale, du carré, de la douzaine ou de la colonne). Vide si elle n'existe pas sur le tapis.
     */
    public static Optional<RouletteBet> fromWire(int kindOrdinal, int p0, int p1) {
        Optional<Kind> kind = Kind.of(kindOrdinal);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        return switch (kind.get()) {
            case STRAIGHT -> straight(p0);
            case SPLIT -> split(p0, p1);
            case STREET -> street(p0);
            case CORNER -> corner(p0);
            case DOZEN -> dozen(p0);
            case COLUMN -> column(p0);
            default -> simple(kind.get());
        };
    }

    /** Les deux paramètres du fil : {@code fromWire(kind().ordinal(), p0, p1)} redonne cette mise. */
    public int wireP0() {
        return switch (kind) {
            case STRAIGHT -> numbers[0];
            case SPLIT -> numbers[0];
            case STREET -> (numbers[0] - 1) / 3;
            case CORNER -> numbers[0];
            case DOZEN -> (numbers[0] - 1) / 12 + 1;
            case COLUMN -> numbers[0];
            default -> 0;
        };
    }

    public int wireP1() {
        return kind == Kind.SPLIT ? numbers[1] : 0;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RouletteBet bet && bet.kind == kind && bet.mask == mask;
    }

    @Override
    public int hashCode() {
        return kind.hashCode() * 31 + Long.hashCode(mask);
    }

    @Override
    public String toString() {
        return kind + Arrays.toString(numbers);
    }
}
