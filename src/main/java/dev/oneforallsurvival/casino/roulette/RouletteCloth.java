package dev.oneforallsurvival.casino.roulette;

/**
 * Le tableau de mise tel qu'il est peint sur la table, en pixels de bloc (1/16) depuis le coin du bloc principal, pour une
 * table tournée vers le nord : {@code x} décroît vers la droite du joueur, {@code z} croît en s'éloignant de lui. Ces cotes
 * sont celles de {@code tools/casino/roulette_layout.py}, qui écrit la texture : les changer ensemble (un test les compare).
 *
 * <pre>
 *   loin     [ 0 ][ 3][ 6] … [36][2:1]
 *            [ 0 ][ 2][ 5] … [35][2:1]
 *            [ 0 ][ 1][ 4] … [34][2:1]
 *                 [ 1re 12 ][ 2e 12 ][ 3e 12 ]
 *   joueur        [1-18][pair][rouge][noir][impair][19-36]
 * </pre>
 */
public final class RouletteCloth {

    /** Bord gauche du 0, côté roue. */
    public static final double LAYOUT_X = 4.5D;
    public static final double ZERO_W = 2.0D;
    /** Largeur d'un numéro et de la colonne « 2:1 ». */
    public static final double CELL_W = 1.25D;
    /** Bord du fond du tableau. */
    public static final double FAR_Z = 27.0D;
    /** Profondeur d'un numéro, d'une douzaine et d'une mise simple. */
    public static final double CELL_D = 3.5D;
    public static final double DOZEN_D = 4.0D;
    public static final double SIMPLE_D = 5.0D;

    public static final double GRID_NEAR_Z = FAR_Z - 3 * CELL_D;
    public static final double DOZEN_NEAR_Z = GRID_NEAR_Z - DOZEN_D;
    public static final double SIMPLE_NEAR_Z = DOZEN_NEAR_Z - SIMPLE_D;
    /** Début de la grille des numéros, après le 0. */
    public static final double GRID_X = LAYOUT_X - ZERO_W;

    private RouletteCloth() {}

    /** Le x à {@code column} cases du début de la grille. */
    private static double columnAt(double column) {
        return GRID_X - column * CELL_W;
    }

    /** Le centre {x, z} de la case d'un numéro. */
    private static double[] cell(int number) {
        if (number == 0) {
            return new double[] {LAYOUT_X - ZERO_W / 2, FAR_Z - 1.5 * CELL_D};
        }
        int street = (number - 1) / 3;
        int row = (number - 1) % 3; // 0 : la rangée proche du joueur
        return new double[] {columnAt(street + 0.5), GRID_NEAR_Z + (row + 0.5) * CELL_D};
    }

    /** Où poser les jetons de cette mise : sur la case, à cheval sur son bord ou à son coin. */
    public static double[] center(RouletteBet bet) {
        int[] numbers = bet.numbers();
        switch (bet.kind()) {
            case STRAIGHT:
                return cell(numbers[0]);
            case SPLIT:
                if (numbers[0] == 0) {
                    return new double[] {GRID_X, cell(numbers[1])[1]};
                }
                return average(numbers);
            case CORNER:
                return numbers[0] == 0 ? new double[] {GRID_X, GRID_NEAR_Z} : average(numbers);
            case STREET:
                return new double[] {cell(numbers[0])[0], GRID_NEAR_Z};
            case COLUMN:
                return new double[] {columnAt(12.5), GRID_NEAR_Z + (bet.wireP0() - 0.5) * CELL_D};
            case DOZEN:
                return new double[] {columnAt((bet.wireP0() - 1) * 4 + 2), DOZEN_NEAR_Z + DOZEN_D / 2};
            default:
                for (int i = 0; i < RouletteLayout.SIMPLE.length; i++) {
                    if (RouletteLayout.SIMPLE[i] == bet.kind()) {
                        return new double[] {columnAt(i * 2 + 1), SIMPLE_NEAR_Z + SIMPLE_D / 2};
                    }
                }
                return new double[] {GRID_X, SIMPLE_NEAR_Z};
        }
    }

    private static double[] average(int[] numbers) {
        double x = 0;
        double z = 0;
        for (int n : numbers) {
            double[] c = cell(n);
            x += c[0];
            z += c[1];
        }
        return new double[] {x / numbers.length, z / numbers.length};
    }

    /**
     * La place du jeton d'un joueur autour du point de sa mise, {dx, dz} : des joueurs différents ne se couvrent pas. Sur un
     * numéro plein et sur les cases à nom (douzaines, mises simples), les jetons s'écartent du centre et laissent le texte
     * lisible ; les mises à cheval, carrés, transversales et colonnes restent sur leur ligne.
     */
    public static double[] offset(RouletteBet bet, int color) {
        int slot = Math.floorMod(color, 4);
        double[][] around;
        if (bet.kind() == RouletteBet.Kind.STRAIGHT) {
            around = new double[][] {{0, -1.15}, {0, 1.15}, {-0.2, -0.55}, {0.2, 0.6}};
        } else if (bet.kind() == RouletteBet.Kind.DOZEN || java.util.Arrays.asList(RouletteLayout.SIMPLE).contains(bet.kind())) {
            double z = bet.kind() == RouletteBet.Kind.DOZEN ? 1.2 : 1.55;
            around = new double[][] {{-0.55, z}, {0.55, z}, {-0.55, -z}, {0.55, -z}};
        } else {
            around = new double[][] {{0, 0}, {0, 0.7}, {0, -0.7}, {0.55, 0.35}};
        }
        return around[slot];
    }
}
