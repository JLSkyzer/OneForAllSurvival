package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Optional;

/**
 * Les règles pures de la fracture (lot M4, tâches 4 et 5) : quel coup casse quel membre, ce que l'attelle ôte à la gêne,
 * et le plancher qui garde un blessé jouable. Aucune lecture d'un joueur ici.
 *
 * <p>Pour une fracture, {@link Wound#a()} porte les drapeaux {@link #OPEN}, {@link #HIDDEN}, {@link #SPLINTED} et
 * {@link #CAST} ; {@link Wound#b()} compte les doses de corticoïde ; {@link Wound#sinceGameTime()} est l'instant de la
 * fracture, puis celui du plâtre.
 */
public final class FractureRules {

    /** Fracture ouverte : elle se voit toujours, et le plâtre ne la guérit pas (opération, lot M5). */
    public static final int OPEN = 1;
    /** Fracture cachée : le membre est gêné mais rien ne la montre au blessé (radiographie, lot M5). */
    public static final int HIDDEN = 2;
    /** Membre immobilisé (attelle, ou plâtre) : la gêne est atténuée. */
    public static final int SPLINTED = 4;
    /** Plâtré : la consolidation court. */
    public static final int CAST = 8;

    /** Une chute ne casse que les jambes et les pieds ; un coup violent, n'importe quel membre. */
    public enum DamageKind { FALL, HIT }

    /** Seuils en points retirés à une partie par un seul coup, et chances. */
    public record Thresholds(float fallPoints, float hitPoints, float openPoints, double openChance,
            double hiddenChance) {
    }

    public record Fracture(boolean open, boolean hidden) {
    }

    private FractureRules() {}

    /**
     * Le plâtre retire-t-il la fracture aussitôt ? Oui quand le réglage le veut ({@code doctorCastAtOnce}) et que le
     * geste vient d'un médecin ; sinon il lance la consolidation de {@code consolidationMinutes}.
     */
    public static boolean castHealsAtOnce(boolean configured, boolean byDoctor) {
        return configured && byDoctor;
    }

    public static boolean isLimb(EnumPlayerPart part) {
        return part != EnumPlayerPart.HEAD && part != EnumPlayerPart.BODY;
    }

    private static boolean isLeg(EnumPlayerPart part) {
        return part == EnumPlayerPart.LEFT_LEG || part == EnumPlayerPart.RIGHT_LEG
                || part == EnumPlayerPart.LEFT_FOOT || part == EnumPlayerPart.RIGHT_FOOT;
    }

    /**
     * La fracture que laisse un coup qui retire {@code removed} points à cette partie.
     *
     * @param roll       jet de la fracture ouverte, dans [0, 1[
     * @param rollHidden jet de la fracture cachée, dans [0, 1[ ; une fracture ouverte n'est jamais cachée
     */
    public static Optional<Fracture> classify(EnumPlayerPart part, float removed, DamageKind kind, double roll,
            double rollHidden, Thresholds t) {
        if (!Float.isFinite(removed)) {
            throw new IllegalArgumentException("points retirés invalides : " + removed);
        }
        if (kind == DamageKind.FALL ? !isLeg(part) : !isLimb(part)) {
            return Optional.empty();
        }
        if (removed < (kind == DamageKind.FALL ? t.fallPoints() : t.hitPoints())) {
            return Optional.empty();
        }
        boolean open = removed >= t.openPoints() && roll < t.openChance();
        return Optional.of(new Fracture(open, !open && rollHidden < t.hiddenChance()));
    }

    /** La part de la gêne qui reste : tout sans attelle, {@code 1 - reduction} avec. */
    public static double malus(boolean splinted, double reduction) {
        if (!(reduction >= 0 && reduction <= 1)) {
            throw new IllegalArgumentException("réduction invalide : " + reduction);
        }
        return splinted ? 1.0 - reduction : 1.0;
    }

    /**
     * Les gênes de chaque partie (fractions ajoutées, négatives ou nulles), rognées pour que leur produit ne passe jamais
     * sous {@code 1 + floor} : un blessé aux quatre membres inférieurs cassés marche encore.
     */
    public static float[] capped(float[] amounts, float floor) {
        if (!(floor >= -1f && floor <= 0f)) {
            throw new IllegalArgumentException("plancher de gêne invalide : " + floor);
        }
        float[] out = new float[amounts.length];
        float product = 1f;
        for (int i = 0; i < amounts.length; i++) {
            float factor = Math.max(1f + amounts[i], Math.min(1f, (1f + floor) / product));
            out[i] = factor - 1f;
            product *= factor;
        }
        return out;
    }
}
