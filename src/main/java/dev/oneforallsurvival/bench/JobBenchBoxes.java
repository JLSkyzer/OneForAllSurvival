package dev.oneforallsurvival.bench;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * La forme des établis, boîte par boîte, en seizièmes de bloc (x0, y0, z0, x1, y1, z1). Les boîtes sont écrites
 * pour le devant tourné vers le nord, la pose des modèles ; les autres orientations s'en déduisent.
 */
public final class JobBenchBoxes {

    /**
     * Les boîtes du modèle de l'établi tourné vers le nord, en seizièmes de bloc : pieds et jambes des tréteaux,
     * plateau, étagère, panneau, étau et lampe. Elles collent aux éléments de {@code engineer_bench_*.json}.
     */
    private static final double[][] ENGINEER_BOXES = {
        {0, 0, 0, 3, 2, 16}, {13, 0, 0, 16, 2, 16}, {0, 2, 4, 3, 9, 12}, {13, 2, 4, 16, 9, 12},
        {0, 9, 1, 16, 12, 15}, {3, 3, 3, 13, 4, 13}, {4, 4, 6, 12, 8, 10}, {6, 4, 4, 10, 8, 6}, {6, 4, 10, 10, 8, 12},
        {1, 12, 2, 10, 13, 9}, {11, 12, 2, 15, 15, 10}, {1, 12, 10, 6, 16, 15}, {3, 8, 15, 4, 13, 16},
    };
    /**
     * Celles de la paillasse : pieds d'inox, étagère, placard, trousse et flacon rangés dessous, plan de travail,
     * dosseret et sa croix, balance, flacons, plateau et lampe. Elles collent à {@code doctor_bench_*.json}.
     */
    private static final double[][] DOCTOR_BOXES = {
        {1, 0, 1, 3, 10, 3}, {13, 0, 1, 15, 10, 3}, {1, 0, 13, 3, 10, 15}, {13, 0, 13, 15, 10, 15},
        {1, 3, 1, 15, 4, 15}, {8, 4, 2, 15, 10, 14}, {2, 4, 4, 7, 8, 11}, {3, 4, 12, 5, 8, 14},
        {0, 10, 0, 16, 12, 16}, {0, 12, 15, 16, 16, 16}, {6, 12, 14.5, 10, 16, 15},
        {1, 12, 5, 6, 15.5, 10}, {2, 12, 11, 4, 15.5, 13}, {4.5, 12, 11.5, 6.5, 14.5, 13.5}, {8, 12, 2, 14, 14, 7},
        {14, 12, 12.5, 15, 16, 13.5}, {10.5, 13.5, 12, 14, 16, 14},
    };
    /**
     * Celles du bureau de police : caisson à tiroirs, deux pieds et voile de fond, plateau, panneau de liège contre le
     * mur, classeurs, encreur et tampon, lampe. Elles collent à {@code police_bench_*.json}
     * ({@code tools/gen_textures_p2.py}).
     */
    private static final double[][] POLICE_BOXES = {
        {0, 0, 2, 5, 10, 15}, {13, 0, 2, 15, 10, 4}, {13, 0, 13, 15, 10, 15}, {5, 3, 14, 13, 10, 15},
        {0, 10, 0, 16, 12, 16}, {0, 12, 15, 11, 16, 16}, {1, 12, 9, 6.5, 15.5, 14}, {9, 12, 3, 13, 12.75, 6.5},
        {10, 12.75, 3.75, 12, 16, 5.75}, {12, 12, 10, 15, 12.75, 13}, {13, 12.75, 11.5, 14, 15, 12.5},
        {11.5, 14, 8.5, 14.5, 16, 12.5},
    };

    /**
     * Celles du plan de grange de l'agriculteur : pieds, étagère et sacs de graines dessous, plateau, dosseret aux
     * outils, bocaux, sachets, serpette, pelote et lampe. Elles collent à {@code farmer_bench_*.json}
     * ({@code tools/gen_textures_a1.py}).
     */
    private static final double[][] FARMER_BOXES = {
        {1, 0, 1, 3, 10, 3}, {13, 0, 1, 15, 10, 3}, {1, 0, 13, 3, 10, 15}, {13, 0, 13, 15, 10, 15},
        {1, 3, 1, 15, 4, 15}, {2, 4, 3, 7.5, 10, 9}, {8.5, 4, 7, 13.5, 9, 13}, {0, 10, 0, 16, 12, 16},
        {0, 12, 15, 16, 16, 16}, {1.5, 12, 9, 4.5, 15.75, 12}, {5.5, 12, 10.5, 8.5, 15.25, 13.5},
        {9.5, 12, 9, 12.5, 16, 12}, {2, 12, 2, 8, 12.5, 7}, {8.5, 12, 2, 13, 12.75, 7},
        {13.5, 12, 7.5, 15.5, 14, 9.5}, {11.5, 12, 10, 14.5, 16, 13},
    };

    private JobBenchBoxes() {}

    private static double[][] north(BenchKind kind) {
        return switch (kind) {
            case ENGINEER -> ENGINEER_BOXES;
            case DOCTOR -> DOCTOR_BOXES;
            case POLICE -> POLICE_BOXES;
            case FARMER -> FARMER_BOXES;
        };
    }

    /** Les boîtes de l'établi de ce métier dont le devant regarde {@code facing} (une direction horizontale). */
    public static List<double[]> of(BenchKind kind, Direction facing) {
        // Une rotation de 90 degrés dans le sens horaire (vu d'en haut) envoie (x, z) vers (16 - z, x), comme "y": 90.
        int quarts = (facing.get2DDataValue() + 2) % 4; // le nord (2DDataValue 2) est la pose du modèle
        List<double[]> boxes = new ArrayList<>();
        for (double[] b : north(kind)) {
            double x1 = b[0];
            double z1 = b[2];
            double x2 = b[3];
            double z2 = b[5];
            for (int i = 0; i < quarts; i++) {
                double nx1 = 16 - z2;
                double nx2 = 16 - z1;
                z1 = x1;
                z2 = x2;
                x1 = nx1;
                x2 = nx2;
            }
            boxes.add(new double[] {x1, b[1], z1, x2, b[4], z2});
        }
        return boxes;
    }
}
