package dev.oneforallsurvival.medical;

/**
 * Les règles chiffrées de l'état « à terre » (cahier, 38 B ; lot M2, tâche 1). Rien que des nombres, sur les huit
 * parties de First Aid en points de partie : {@link FirstAidBody} lit et écrit le modèle, {@link DownedService}
 * décide.
 */
public final class DownedRules {

    private DownedRules() {}

    /** Le dégât laisse-t-il la tête ou le torse à zéro ou dessous (le coup tuerait sous First Aid) ? */
    public static boolean wouldKill(float[] after, int head, int body) {
        check(after, head, body, 0f);
        return after[head] <= 0f || after[body] <= 0f;
    }

    /**
     * Les parties après un coup mortel d'un joueur : seule la partie critique (tête, torse) qui tomberait à zéro est
     * relevée, à {@code min(limbFloor, avant)} et au-dessus de zéro ; toutes les autres parties gardent le dégât.
     *
     * @return un tableau neuf, dans le même ordre
     */
    public static float[] keepAlive(float[] before, float[] after, int head, int body, float limbFloor) {
        check(before, head, body, limbFloor);
        check(after, head, body, limbFloor);
        if (after.length != before.length) {
            throw new IllegalArgumentException("tailles différentes : " + before.length + ", " + after.length);
        }
        float[] out = after.clone();
        for (int critical : new int[] {head, body}) {
            if (out[critical] <= 0f) {
                float keep = before[critical] > 0f ? Math.min(limbFloor, before[critical]) : limbFloor;
                out[critical] = keep;
            }
        }
        return out;
    }

    /**
     * Les parties relevées jusqu'à {@code targetPoints} au total (la somme du corps) : la tête et le torse d'abord,
     * jusqu'à {@code limbFloor}, puis le reste en proportion de ce qui manque à chaque partie. Jamais de baisse ; jamais
     * au-dessus du maximum ; un corps déjà au niveau voulu ne change pas. Une cible au-dessus de la somme des maximums
     * est ramenée à cette somme.
     *
     * @return un tableau neuf, dans le même ordre
     */
    public static float[] raiseTo(float[] current, int[] max, int head, int body, float targetPoints, float limbFloor) {
        check(current, head, body, limbFloor);
        if (max == null || max.length != current.length || !Float.isFinite(targetPoints) || targetPoints < 0f) {
            throw new IllegalArgumentException("maximums ou cible invalides : " + targetPoints);
        }
        float[] out = current.clone();
        float need = targetPoints - sum(out);
        if (need <= 0f) {
            return out;
        }
        for (int critical : new int[] {head, body}) {
            float room = Math.min(limbFloor, max[critical]) - out[critical];
            if (room > 0f && need > 0f) {
                float add = Math.min(room, need);
                out[critical] += add;
                need -= add;
            }
        }
        if (need > 0f) {
            float missing = 0f;
            for (int i = 0; i < out.length; i++) {
                missing += Math.max(0f, max[i] - out[i]);
            }
            if (missing > 0f) {
                float share = Math.min(1f, need / missing);
                for (int i = 0; i < out.length; i++) {
                    float gap = Math.max(0f, max[i] - out[i]);
                    out[i] = Math.min(max[i], out[i] + gap * share);
                }
            }
        }
        return out;
    }

    /** Ce qu'il reste à attendre après {@code elapsed} tics : jamais négatif. */
    public static int remainingAfter(int ticksLeft, int elapsed) {
        if (ticksLeft < 0 || elapsed < 0) {
            throw new IllegalArgumentException("durées négatives : " + ticksLeft + ", " + elapsed);
        }
        return Math.max(0, ticksLeft - elapsed);
    }

    private static void check(float[] parts, int head, int body, float limbFloor) {
        if (parts == null || head < 0 || body < 0 || head >= parts.length || body >= parts.length) {
            throw new IllegalArgumentException("parties ou indices invalides");
        }
        if (!Float.isFinite(limbFloor) || limbFloor < 0f) {
            throw new IllegalArgumentException("plancher invalide : " + limbFloor);
        }
        for (float f : parts) {
            if (!Float.isFinite(f)) {
                throw new IllegalArgumentException("partie invalide : " + f);
            }
        }
    }

    private static float sum(float[] parts) {
        float s = 0f;
        for (float f : parts) {
            s += f;
        }
        return s;
    }
}
