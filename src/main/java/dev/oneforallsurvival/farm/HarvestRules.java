package dev.oneforallsurvival.farm;

import java.util.ArrayList;
import java.util.List;

/** Les règles de la récolte à la faucille et à la faux, sans le monde. */
public final class HarvestRules {

    private HarvestRules() {}

    /**
     * Les décalages (x, z) d'un carré de côté {@code 2 × radius + 1} autour de la case visée, la case visée en
     * premier puis des plus proches aux plus lointaines.
     */
    public static List<int[]> square(int radius) {
        List<int[]> cases = new ArrayList<>();
        for (int anneau = 0; anneau <= radius; anneau++) {
            for (int x = -anneau; x <= anneau; x++) {
                for (int z = -anneau; z <= anneau; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == anneau) {
                        cases.add(new int[] {x, z});
                    }
                }
            }
        }
        return cases;
    }

    /**
     * L'âge auquel une vivace revient après la récolte : celui du jeu pour le buisson à baies (1 sur 3, déjà en
     * feuilles), le premier sinon.
     */
    public static int perennialAge(boolean bush, int min) {
        return bush ? min + 1 : min;
    }
}
