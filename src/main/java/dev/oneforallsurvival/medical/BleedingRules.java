package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;

/**
 * Les règles pures du saignement (lot M4, tâche 2) : quel coup fait saigner quelle partie, à quel rythme, et combien de
 * vie part sans jamais descendre sous le plancher des blessés. Aucune lecture d'un joueur ici.
 *
 * <p>Pour un saignement, {@link Wound#a()} compte les tics connectés depuis son début et {@link Wound#b()} porte les
 * drapeaux {@link #SLOWED} et {@link #TOURNIQUET}.
 */
public final class BleedingRules {

    /** Hémorragie interne ralentie par un premier secours. */
    public static final int SLOWED = 1;
    /** Garrot posé : plus de perte de sang, mais le membre reste gêné. */
    public static final int TOURNIQUET = 2;

    private static final int HEAD = FirstAidBody.index(EnumPlayerPart.HEAD);
    private static final int BODY = FirstAidBody.index(EnumPlayerPart.BODY);

    /** Points retirés à une partie par un seul coup : saignement léger, grave (membre), interne (torse). */
    public record Thresholds(float light, float severe, float internal) {
    }

    /** Secondes entre deux pertes, par genre, et allongement d'une hémorragie interne ralentie. */
    public record Intervals(int lightSeconds, int severeSeconds, int internalSeconds, int slowFactor) {
    }

    /** Ce qu'un soin fait au saignement d'une partie. */
    public enum TreatResult { NOTHING, STOPPED, SLOWED, TOURNIQUET, REFUSED }

    private BleedingRules() {}

    /**
     * Ce que ferait ce soin. Un saignement léger s'arrête avec tout objet qui arrête un saignement ; un grave ne
     * s'arrête que par un soin de médecin, ou se garrotte sur un membre ; une hémorragie interne est seulement ralentie
     * (elle ne se guérit que par l'opération). Un garrot ne se pose ni sur la tête ni sur le torse.
     *
     * @param kind        le saignement de la partie, ou nul
     * @param doctorCare  le soin vaut celui d'un médecin (objet médical, ou soignant médecin)
     */
    public static TreatResult treat(@Nullable WoundKind kind, boolean tourniquet, boolean slowed, boolean limb,
            Set<CareTreat> treats, boolean doctorCare) {
        boolean ties = treats.contains(CareTreat.TOURNIQUET);
        if (ties && !limb) {
            return TreatResult.REFUSED;
        }
        if (kind == null) {
            return TreatResult.NOTHING;
        }
        boolean light = treats.contains(CareTreat.BLEED_LIGHT);
        boolean severe = treats.contains(CareTreat.BLEED_SEVERE);
        return switch (kind) {
            case BLEED_LIGHT -> light || severe ? TreatResult.STOPPED : TreatResult.NOTHING;
            case BLEED_SEVERE -> severe && doctorCare ? TreatResult.STOPPED
                    : ties && !tourniquet ? TreatResult.TOURNIQUET : TreatResult.NOTHING;
            case BLEED_INTERNAL -> (light || severe) && !slowed ? TreatResult.SLOWED : TreatResult.NOTHING;
            default -> TreatResult.NOTHING;
        };
    }

    /**
     * Ce que l'objet traite, entre les mains d'un médecin : un objet qui arrête un saignement léger arrête aussi un
     * saignement grave (le médecin sait faire le point de compression qu'un citoyen ne sait pas faire). Pour un
     * citoyen, la liste de l'objet, telle quelle.
     */
    public static Set<CareTreat> treatsFor(Set<CareTreat> treats, boolean doctorHands) {
        if (!doctorHands || !treats.contains(CareTreat.BLEED_LIGHT) || treats.contains(CareTreat.BLEED_SEVERE)) {
            return treats;
        }
        Set<CareTreat> more = java.util.EnumSet.copyOf(treats);
        more.add(CareTreat.BLEED_SEVERE);
        return Set.copyOf(more);
    }

    /**
     * Le saignement que laisse un coup qui retire {@code removed} points à cette partie. Rien si la cause n'est pas
     * dans la liste (arme, projectile, mob, explosion) ou si le coup est trop faible. La tête ne saigne que légèrement,
     * le torse peut saigner à l'intérieur, un membre peut saigner gravement.
     */
    public static Optional<WoundKind> classify(EnumPlayerPart part, float removed, boolean listedCause, Thresholds t) {
        if (!Float.isFinite(removed)) {
            throw new IllegalArgumentException("points retirés invalides : " + removed);
        }
        if (!listedCause) {
            return Optional.empty();
        }
        if (part == EnumPlayerPart.BODY && removed >= t.internal()) {
            return Optional.of(WoundKind.BLEED_INTERNAL);
        }
        if (part != EnumPlayerPart.BODY && part != EnumPlayerPart.HEAD && removed >= t.severe()) {
            return Optional.of(WoundKind.BLEED_SEVERE);
        }
        return removed >= t.light() ? Optional.of(WoundKind.BLEED_LIGHT) : Optional.empty();
    }

    /**
     * Le nouveau saignement prend-il la place de l'ancien ? Un coup plus fort remplace un saignement plus faible,
     * jamais l'inverse, et jamais un membre sous garrot : le sang n'y passe plus. À force égale rien ne change, ce qui
     * rend un dégât rejoué sans effet.
     */
    public static boolean replaces(WoundKind candidate, WoundKind current, boolean tourniquet) {
        return !tourniquet && current == WoundKind.BLEED_LIGHT && candidate != WoundKind.BLEED_LIGHT;
    }

    /**
     * La partie la plus touchée d'un coup (une explosion ne fait saigner qu'elle), à égalité tirée par {@code roll} dans
     * [0, 1[ ; -1 si rien n'a été retiré.
     */
    public static int mostHit(float[] removed, double roll) {
        float max = 0f;
        int count = 0;
        for (float r : removed) {
            if (r > max) {
                max = r;
                count = 1;
            } else if (r == max && max > 0f) {
                count++;
            }
        }
        if (count == 0) {
            return -1;
        }
        int pick = Math.max(0, Math.min(count - 1, (int) (roll * count)));
        for (int i = 0; i < removed.length; i++) {
            if (removed[i] == max && pick-- == 0) {
                return i;
            }
        }
        return -1;
    }

    /** Tics entre deux pertes de ce saignement ({@code slowed} ne compte que pour l'hémorragie interne). */
    public static int intervalTicks(WoundKind kind, boolean slowed, Intervals i) {
        int seconds = switch (kind) {
            case BLEED_LIGHT -> i.lightSeconds();
            case BLEED_SEVERE -> i.severeSeconds();
            case BLEED_INTERNAL -> i.internalSeconds() * (slowed ? i.slowFactor() : 1);
            default -> throw new IllegalArgumentException("pas un saignement : " + kind);
        };
        return Math.max(1, seconds) * 20;
    }

    /**
     * Les points qu'une perte retire à la partie {@code part} : {@code points} au plus, jamais plus que ce qui reste à la
     * partie (rien ne déborde sur les autres), jamais la tête ni le torse sous {@code limbFloor}, jamais la somme des
     * parties sous {@code floorPoints}. Zéro : aucun dégât, aucun son de coup.
     */
    public static float loss(float[] current, int[] max, int part, float floorPoints, float limbFloor, float points) {
        float sum = 0f;
        for (float c : current) {
            sum += c;
        }
        float keep = part == HEAD || part == BODY ? Math.min(limbFloor, max[part]) : 0f;
        float room = Math.min(Math.min(current[part] - keep, sum - floorPoints), points);
        return room > WoundFloor.EPS ? room : 0f;
    }

    /** Vrai tant que cette partie a encore du sang à perdre au-dessus du plancher. */
    public static boolean shouldHurt(float[] current, int[] max, int part, float floorPoints, float limbFloor) {
        return loss(current, max, part, floorPoints, limbFloor, 1f) > 0f;
    }
}
