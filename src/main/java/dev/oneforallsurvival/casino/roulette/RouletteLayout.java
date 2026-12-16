package dev.oneforallsurvival.casino.roulette;

import java.util.Optional;

/**
 * La géométrie du tapis de mise (cahier du casino, feature 114), en points d'écran relatifs à son coin haut gauche, sans
 * Minecraft (JUnit) : quelle mise désigne un clic, et où dessiner les jetons d'une mise.
 *
 * <pre>
 *   [ 0 ][ 3][ 6]...[36][2:1]     rangées du haut (lignes 3, 6, 9…), du milieu, du bas
 *   [   ][ 2][ 5]...[35][2:1]
 *   [   ][ 1][ 4]...[34][2:1]
 *   [0-3][ T][ T]...[ T]          transversales (trois numéros) ; 0-1-2-3 sous le 0
 *        [ 1re  ][ 2e   ][ 3e  ]  douzaines
 *        [1-18][pair][rouge][noir][impair][19-36]
 * </pre>
 *
 * Près du bord d'une case, le clic désigne le cheval (deux numéros) ; près d'un coin, le carré (quatre numéros).
 */
public final class RouletteLayout {

    public static final int ZERO_W = 22;
    public static final int CELL_W = 20;
    public static final int CELL_H = 18;
    public static final int COLUMN_W = 24;
    public static final int STREET_H = 10;
    public static final int ROW_H = 18;
    public static final int EDGE = 3;
    public static final int STREETS = 12;

    public static final int GRID_W = STREETS * CELL_W;
    public static final int WIDTH = ZERO_W + GRID_W + COLUMN_W;
    public static final int STREET_Y = 3 * CELL_H;
    public static final int DOZEN_Y = STREET_Y + STREET_H;
    public static final int SIMPLE_Y = DOZEN_Y + ROW_H;
    public static final int HEIGHT = SIMPLE_Y + ROW_H;

    /** Les six mises simples, de gauche à droite sous les douzaines. */
    public static final RouletteBet.Kind[] SIMPLE = {RouletteBet.Kind.LOW, RouletteBet.Kind.EVEN, RouletteBet.Kind.RED,
            RouletteBet.Kind.BLACK, RouletteBet.Kind.ODD, RouletteBet.Kind.HIGH};

    private RouletteLayout() {}

    /** Le numéro d'une case de la grille : colonne du tapis 0 à 11, rangée depuis le haut 0 à 2. */
    public static int numberAt(int street, int rowFromTop) {
        return street * 3 + (2 - rowFromTop) + 1;
    }

    /** La mise désignée par un clic en ({@code x}, {@code y}), ou vide si le point n'est sur aucune case. */
    public static Optional<RouletteBet> hit(int x, int y) {
        if (x < 0 || y < 0 || x >= WIDTH || y >= HEIGHT) {
            return Optional.empty();
        }
        if (y < STREET_Y) {
            return hitUpper(x, y);
        }
        if (y < DOZEN_Y) {
            if (x < ZERO_W) {
                return RouletteBet.corner(0);
            }
            int street = (x - ZERO_W) / CELL_W;
            return street < STREETS ? RouletteBet.street(street) : Optional.empty();
        }
        if (x < ZERO_W || x >= ZERO_W + GRID_W) {
            return Optional.empty();
        }
        int local = x - ZERO_W;
        if (y < SIMPLE_Y) {
            return RouletteBet.dozen(local / (4 * CELL_W) + 1);
        }
        return RouletteBet.simple(SIMPLE[local / (2 * CELL_W)]);
    }

    private static Optional<RouletteBet> hitUpper(int x, int y) {
        if (x < ZERO_W) {
            return RouletteBet.straight(0);
        }
        if (x >= ZERO_W + GRID_W) {
            return RouletteBet.column(3 - y / CELL_H);
        }
        int street = (x - ZERO_W) / CELL_W;
        int row = y / CELL_H;
        int lx = (x - ZERO_W) % CELL_W;
        int ly = y % CELL_H;
        int number = numberAt(street, row);
        boolean left = lx < EDGE;
        boolean right = lx >= CELL_W - EDGE;
        boolean top = ly < EDGE;
        boolean bottom = ly >= CELL_H - EDGE;
        int otherStreet = left ? street - 1 : right ? street + 1 : street;
        int otherRow = top ? row - 1 : bottom ? row + 1 : row;
        boolean sideways = otherStreet != street;
        boolean vertical = otherRow != row;
        if (sideways && otherStreet < 0) {
            return RouletteBet.split(0, number);
        }
        if (sideways && otherStreet >= STREETS) {
            sideways = false;
            otherStreet = street;
        }
        if (vertical && (otherRow < 0 || otherRow > 2)) {
            vertical = false;
            otherRow = row;
        }
        if (sideways && vertical) {
            int lowest = Math.min(Math.min(number, numberAt(otherStreet, row)),
                    Math.min(numberAt(street, otherRow), numberAt(otherStreet, otherRow)));
            return RouletteBet.corner(lowest);
        }
        if (sideways) {
            return RouletteBet.split(number, numberAt(otherStreet, row));
        }
        if (vertical) {
            return RouletteBet.split(number, numberAt(street, otherRow));
        }
        return RouletteBet.straight(number);
    }

    // ---------------------------------------------------------------------------------------------
    // Où dessiner les jetons d'une mise
    // ---------------------------------------------------------------------------------------------

    private static int[] cellCenter(int number) {
        if (number == 0) {
            return new int[] {ZERO_W / 2, 3 * CELL_H / 2};
        }
        int street = (number - 1) / 3;
        int row = 2 - (number - 1) % 3;
        return new int[] {ZERO_W + street * CELL_W + CELL_W / 2, row * CELL_H + CELL_H / 2};
    }

    /** Le point (x, y) où poser les jetons de cette mise sur le tapis. */
    public static int[] center(RouletteBet bet) {
        int[] numbers = bet.numbers();
        switch (bet.kind()) {
            case STRAIGHT:
                return cellCenter(numbers[0]);
            case SPLIT:
                if (numbers[0] == 0) {
                    return new int[] {ZERO_W, cellCenter(numbers[1])[1]};
                }
                return average(numbers);
            case CORNER:
                return numbers[0] == 0 ? new int[] {ZERO_W / 2, STREET_Y + STREET_H / 2} : average(numbers);
            case STREET:
                return new int[] {ZERO_W + (numbers[0] - 1) / 3 * CELL_W + CELL_W / 2, STREET_Y + STREET_H / 2};
            case COLUMN:
                return new int[] {ZERO_W + GRID_W + COLUMN_W / 2, (3 - bet.wireP0()) * CELL_H + CELL_H / 2};
            case DOZEN:
                return new int[] {ZERO_W + (bet.wireP0() - 1) * 4 * CELL_W + 2 * CELL_W, DOZEN_Y + ROW_H / 2};
            default:
                for (int i = 0; i < SIMPLE.length; i++) {
                    if (SIMPLE[i] == bet.kind()) {
                        return new int[] {ZERO_W + i * 2 * CELL_W + CELL_W, SIMPLE_Y + ROW_H / 2};
                    }
                }
                return new int[] {0, 0};
        }
    }

    private static int[] average(int[] numbers) {
        int sx = 0;
        int sy = 0;
        for (int n : numbers) {
            int[] c = cellCenter(n);
            sx += c[0];
            sy += c[1];
        }
        return new int[] {sx / numbers.length, sy / numbers.length};
    }
}
