package dev.oneforallsurvival.medical;

/**
 * Le plancher des blessés (cahier, 38 A ; Q2 : sur la barre de vie). Règle pure, sur les huit parties de First Aid en
 * points de partie : un dégât du monde ne fait jamais descendre la somme des parties sous le plancher, et la tête et le
 * torse (les parties qui tuent sous First Aid) gardent toujours un minimum. L'adaptateur {@link FirstAidBody} lit et
 * écrit le modèle ; ici, rien que des nombres.
 */
public final class WoundFloor {

    /** Tolérance des comparaisons de sommes de flottants (un dixième de point se distingue sans peine). */
    static final float EPS = 1e-3f;

    private WoundFloor() {}

    /**
     * Le plancher en points de partie : {@code hearts} cœurs de la barre de vie vanilla, sachant que la vie vanilla vaut
     * la somme des parties × {@code vanillaMax} / {@code sumMax} (fait F2 du lot M1 : × 20 / 34 par défaut).
     */
    public static float heartsToPoints(float hearts, int sumMax, float vanillaMax) {
        if (!Float.isFinite(hearts) || hearts < 0f || sumMax <= 0 || !Float.isFinite(vanillaMax) || vanillaMax <= 0f) {
            throw new IllegalArgumentException("plancher invalide : " + hearts + " cœur(s), " + sumMax + " / " + vanillaMax);
        }
        return hearts * 2f * sumMax / vanillaMax;
    }

    /**
     * Les parties après un dégât du monde, plancher appliqué. Si la somme d'après tombe sous {@code totalFloorPoints},
     * chaque baisse de partie est réduite dans la même proportion pour que la somme vaille le plancher ; un joueur déjà
     * au plancher ou dessous ne perd plus rien. Puis tête et torse sont relevés à {@code limbFloor} au moins (jamais
     * au-dessus de leur valeur d'avant, ni de leur maximum) ; sous le plancher, ce relevage est repris sur les autres
     * parties touchées, pour que la somme reste au plancher quand c'est possible. Aucune partie ne finit au-dessus de
     * son avant, sauf une partie que le dégât lui-même a fait monter.
     *
     * @return un tableau neuf, dans le même ordre
     */
    public static float[] clamp(float[] before, float[] after, int[] max, int head, int body, float totalFloorPoints,
            float limbFloor) {
        check(before, head, body, totalFloorPoints, limbFloor);
        check(after, head, body, totalFloorPoints, limbFloor);
        if (after.length != before.length || max.length != before.length) {
            throw new IllegalArgumentException("tailles différentes : " + before.length + ", " + after.length + ", "
                    + max.length);
        }
        float sumBefore = sum(before);
        float sumAfter = sum(after);
        float[] out;
        if (sumAfter >= totalFloorPoints) {
            out = after.clone();
        } else if (sumBefore <= totalFloorPoints + EPS) {
            out = before.clone();
        } else {
            float loss = 0f;
            float gain = 0f;
            for (int i = 0; i < before.length; i++) {
                loss += Math.max(0f, before[i] - after[i]);
                gain += Math.max(0f, after[i] - before[i]);
            }
            // Somme voulue : sumBefore + gain - k * loss = plancher.
            float k = Math.max(0f, Math.min(1f, (sumBefore + gain - totalFloorPoints) / loss));
            out = new float[before.length];
            for (int i = 0; i < before.length; i++) {
                float drop = before[i] - after[i];
                out[i] = drop > 0f ? before[i] - drop * k : after[i];
            }
        }
        float raised = 0f;
        for (int critical : new int[] {head, body}) {
            float keep = Math.min(Math.min(limbFloor, max[critical]), before[critical]);
            if (out[critical] < keep) {
                raised += keep - out[critical];
                out[critical] = keep;
            }
        }
        // Sous le plancher, ce que tête et torse ont repris se reprend sur les autres parties qui ont baissé, en
        // proportion de ce qui leur reste au-dessus du dégât entier : la somme reste au plancher, et le coup suivant
        // ne trouve plus rien à prendre.
        if (raised > 0f && sumAfter < totalFloorPoints) {
            float room = 0f;
            for (int i = 0; i < out.length; i++) {
                if (i != head && i != body && out[i] > after[i]) {
                    room += out[i] - after[i];
                }
            }
            if (room > 0f) {
                float take = Math.min(1f, raised / room);
                for (int i = 0; i < out.length; i++) {
                    if (i != head && i != body && out[i] > after[i]) {
                        out[i] -= (out[i] - after[i]) * take;
                    }
                }
            }
        }
        return out;
    }

    /**
     * Blessé : la somme des parties est au plancher ou dessous, ou la tête ou le torse est à son minimum ou dessous (un
     * dégât les y a ramenés au lieu de tuer).
     */
    public static boolean isWounded(float[] current, int head, int body, float totalFloorPoints, float limbFloor) {
        check(current, head, body, totalFloorPoints, limbFloor);
        return sum(current) <= totalFloorPoints + EPS || current[head] <= limbFloor + EPS
                || current[body] <= limbFloor + EPS;
    }

    private static void check(float[] parts, int head, int body, float floor, float limbFloor) {
        if (parts == null || head < 0 || body < 0 || head >= parts.length || body >= parts.length) {
            throw new IllegalArgumentException("parties ou indices invalides");
        }
        if (!Float.isFinite(floor) || floor < 0f || !Float.isFinite(limbFloor) || limbFloor < 0f) {
            throw new IllegalArgumentException("plancher invalide : " + floor + ", " + limbFloor);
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
