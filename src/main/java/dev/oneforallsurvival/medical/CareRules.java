package dev.oneforallsurvival.medical;

import java.util.Objects;
import net.minecraft.world.phys.Vec3;

/**
 * Les règles chiffrées du soin ciblé, pures : ce que devient une partie du corps après un soin, quand un mouvement
 * interrompt le geste, et la conversion des valeurs de Medical Remedies en points de partie.
 */
public final class CareRules {

    /** Vie maximale d'une partie ordinaire de First Aid (tête, bras, jambes, pieds : 4 points, défauts relus E5). */
    static final float LIMB_POINTS = 4f;
    /** Vie vanilla pleine d'un joueur. */
    static final float VANILLA_MAX = 20f;

    private CareRules() {}

    /**
     * La vie d'une partie après un soin.
     *
     * <p>Premiers secours (plafond par défaut 50 % depuis le 19/12/2026, réglage {@code firstAidCeiling}) : jamais au-delà de {@code max × capFraction}, et jamais de baisse si la partie est déjà
     * au-dessus de ce plafond. Soin médical : jusqu'au maximum de la partie, le plafond ne compte pas.
     *
     * @param current     vie actuelle de la partie (points de partie)
     * @param max         vie maximale de la partie
     * @param heal        points rendus par l'objet
     * @param capFraction plafond des premiers secours, fraction du maximum, dans ]0, 1]
     * @throws IllegalArgumentException valeur négative, infinie ou {@code NaN}, maximum nul, plafond hors de ]0, 1]
     */
    public static float healed(float current, int max, float heal, float capFraction, CareLevel level) {
        Objects.requireNonNull(level, "level");
        if (!(current >= 0f) || !Float.isFinite(current)) {
            throw new IllegalArgumentException("vie de la partie invalide : " + current);
        }
        if (max <= 0) {
            throw new IllegalArgumentException("maximum de la partie invalide : " + max);
        }
        if (!(heal >= 0f) || !Float.isFinite(heal)) {
            throw new IllegalArgumentException("soin invalide : " + heal);
        }
        if (!(capFraction > 0f && capFraction <= 1f)) {
            throw new IllegalArgumentException("plafond invalide : " + capFraction);
        }
        float ceiling = level == CareLevel.MEDICAL ? max : max * capFraction;
        if (current >= ceiling) {
            return current;
        }
        return Math.min(ceiling, current + heal);
    }

    /**
     * Le plafond qui vaut pour ce geste : celui de l'objet pour un citoyen, aucun (1) pour un médecin (rôle médecin ou
     * équipe), dont les gestes soignent jusqu'au maximum de la partie, avec n'importe quel objet de soin. Seuls les
     * premiers secours de tout le monde, et la régénération lente, restent plafonnés.
     *
     * @param itemCap     plafond de l'objet, fraction du maximum dans ]0, 1]
     * @param doctorHands le soignant fait le geste en médecin
     */
    public static float capFor(float itemCap, boolean doctorHands) {
        if (!(itemCap > 0f && itemCap <= 1f)) {
            throw new IllegalArgumentException("plafond invalide : " + itemCap);
        }
        return doctorHands ? 1f : itemCap;
    }

    /**
     * Le soin apporte-t-il quelque chose à cette partie ? Vrai si elle monte ({@link #healed}) ou si l'objet donne ou
     * retire un effet. Même règle pour le refus du serveur et pour la partie grisée de l'écran de soin.
     *
     * @param hasEffects vrai si l'objet donne ou retire au moins un effet
     */
    public static boolean brings(float current, int max, float heal, float capFraction, CareLevel level,
            boolean hasEffects) {
        return hasEffects || healed(current, max, heal, capFraction, level) > current;
    }

    /**
     * Le geste est-il interrompu ? Vrai si {@code now} s'est éloigné de {@code start} de plus de {@code tolerance}
     * blocs (en trois dimensions), ou si une position est invalide.
     */
    public static boolean interrupted(Vec3 start, Vec3 now, double tolerance) {
        if (!(tolerance >= 0) || Double.isInfinite(tolerance)) {
            throw new IllegalArgumentException("tolérance invalide : " + tolerance);
        }
        double d2 = start.distanceToSqr(now);
        return !(d2 <= tolerance * tolerance);
    }

    /**
     * Un soin de Medical Remedies, donné en points de vie vanilla (relevé F7), converti en points d'une partie : la même
     * part d'une partie ordinaire de 4 points que de la vie vanilla de 20 ({@code vanilla × 4 / 20}). Le lien du corps
     * entier (vie = somme des parties × 20 / 34, F2) ferait remplir une partie par n'importe quel pansement (12 points
     * de vie = 20,4 points de parties) : ce soin vise une seule partie, il en garde la proportion.
     */
    public static float fromVanilla(float vanillaPoints) {
        if (!(vanillaPoints >= 0f) || !Float.isFinite(vanillaPoints)) {
            throw new IllegalArgumentException("soin vanilla invalide : " + vanillaPoints);
        }
        return vanillaPoints * LIMB_POINTS / VANILLA_MAX;
    }
}
