package dev.oneforallsurvival.medical;

import java.util.Optional;

/**
 * Les règles pures de l'infection d'une plaie (lot M4, tâche 6) : chance d'infection, stades, doses d'antibiotique.
 * Aucune lecture d'un joueur ici. Le temps est compté en tics <b>connectés</b> : une infection n'avance que quand le
 * blessé est en jeu.
 *
 * <p>Pour une infection, {@link Wound#a()} compte les tics connectés passés dans le stade courant et {@link Wound#b()}
 * range le stade, les doses prises et les tics à attendre avant qu'une nouvelle dose compte ({@link State}).
 */
public final class InfectionRules {

    /** Le stade d'une infection. Les noms servent aux messages et au dossier. */
    public enum Stage { LOCAL, FEVER, SEVERE }

    /** Ce que fait une dose d'antibiotique à une infection. */
    public enum Dose { COUNTED, CURED, TOO_SOON, SURGERY }

    private static final int STAGE_BITS = 2;
    private static final int DOSE_BITS = 5;
    static final int MAX_DOSES = (1 << DOSE_BITS) - 1;
    static final int MAX_GAP = (1 << (31 - STAGE_BITS - DOSE_BITS)) - 1;

    /**
     * @param baseChance            chance à un contrôle ou à un soin, mains et instruments propres
     * @param dirtyHandsFactor      multiplicateur des mains sales
     * @param dirtyInstrumentFactor multiplicateur d'un instrument sale
     * @param localTicks            tics connectés avant la fièvre
     * @param feverTicks            tics connectés avant le stade grave
     * @param doses                 doses d'antibiotique qui guérissent
     * @param gapTicks              tics connectés entre deux doses comptées
     */
    public record Config(double baseChance, double dirtyHandsFactor, double dirtyInstrumentFactor, int localTicks,
            int feverTicks, int doses, int gapTicks) {

        public Config {
            if (!(baseChance >= 0 && baseChance <= 1)) {
                throw new IllegalArgumentException("chance invalide : " + baseChance);
            }
            if (!(dirtyHandsFactor >= 1 && Double.isFinite(dirtyHandsFactor))
                    || !(dirtyInstrumentFactor >= 1 && Double.isFinite(dirtyInstrumentFactor))) {
                throw new IllegalArgumentException("multiplicateur invalide : " + dirtyHandsFactor + ", "
                        + dirtyInstrumentFactor);
            }
            if (localTicks < 1 || feverTicks < 1 || doses < 1 || gapTicks < 0) {
                throw new IllegalArgumentException("durée ou doses invalides");
            }
        }
    }

    /** L'état d'une infection, tel qu'il se range dans les deux champs d'une blessure. */
    public record State(Stage stage, int ticks, int doses, int gap) {

        public State {
            ticks = Math.max(0, ticks);
            doses = Math.max(0, Math.min(MAX_DOSES, doses));
            gap = Math.max(0, Math.min(MAX_GAP, gap));
        }

        public static State fresh() {
            return new State(Stage.LOCAL, 0, 0, 0);
        }

        public static State decode(int a, int b) {
            int stage = Math.min(b & ((1 << STAGE_BITS) - 1), Stage.values().length - 1);
            return new State(Stage.values()[stage], a, (b >> STAGE_BITS) & MAX_DOSES, b >> (STAGE_BITS + DOSE_BITS));
        }

        public int a() {
            return ticks;
        }

        public int b() {
            return stage.ordinal() | doses << STAGE_BITS | gap << (STAGE_BITS + DOSE_BITS);
        }
    }

    /** Le résultat d'une dose : ce qu'elle a fait, et l'état d'après (inchangé si elle ne compte pas). */
    public record Taken(Dose dose, State state) {
    }

    private InfectionRules() {}

    /**
     * La chance qu'une plaie ouverte s'infecte à un contrôle ou à un soin. {@code dirtyInstrument} sera câblé par M5.
     */
    public static double chance(boolean dirtyHands, boolean dirtyInstrument, Config config) {
        double chance = config.baseChance() * (dirtyHands ? config.dirtyHandsFactor() : 1)
                * (dirtyInstrument ? config.dirtyInstrumentFactor() : 1);
        return Math.min(1, chance);
    }

    /** Le stade après {@code ticks} tics connectés dans {@code stage}. Le stade grave ne change plus. */
    public static Stage next(Stage stage, long ticks, Config config) {
        return switch (stage) {
            case LOCAL -> ticks >= config.localTicks() ? Stage.FEVER : Stage.LOCAL;
            case FEVER -> ticks >= config.feverTicks() ? Stage.SEVERE : Stage.FEVER;
            case SEVERE -> Stage.SEVERE;
        };
    }

    /** Un tic connecté. Au changement de stade le compte repart de zéro, les doses prises restent. */
    public static State tick(State state, Config config) {
        int ticks = state.ticks() == Integer.MAX_VALUE ? 0 : state.ticks() + 1;
        Stage stage = next(state.stage(), ticks, config);
        return new State(stage, stage == state.stage() ? ticks : 0, state.doses(), state.gap() - 1);
    }

    /** Une dose d'antibiotique. Le stade grave ne se soigne que par l'opération ; une dose trop proche ne compte pas. */
    public static Taken dose(State state, Config config) {
        if (state.stage() == Stage.SEVERE) {
            return new Taken(Dose.SURGERY, state);
        }
        if (state.gap() > 0) {
            return new Taken(Dose.TOO_SOON, state);
        }
        int doses = state.doses() + 1;
        State after = new State(state.stage(), state.ticks(), doses, config.gapTicks());
        return new Taken(doses >= Math.min(config.doses(), MAX_DOSES) ? Dose.CURED : Dose.COUNTED, after);
    }

    /** Les secondes entières à attendre avant que la prochaine dose compte (arrondi au supérieur ; 0 si elle compte). */
    public static int secondsLeft(State state) {
        return state.gap() <= 0 ? 0 : (state.gap() + 19) / 20;
    }

    /**
     * Faut-il dire « tu peux reprendre une dose » ? Vrai une seule fois par dose : au tic où l'écart finit de s'écouler
     * ({@code gap} passe de plus de 0 à 0) pour une infection qui a reçu au moins une dose, qui n'est pas grave et qui
     * attend encore des doses.
     */
    public static boolean reminderDue(State before, State after, Config config) {
        return before.gap() > 0 && after.gap() == 0 && after.doses() > 0 && after.doses() < config.doses()
                && after.stage() != Stage.SEVERE;
    }

    /** Le stade d'une blessure d'infection ; vide pour une autre blessure. */
    public static Optional<Stage> stage(Wound wound) {
        return wound.kind() == WoundKind.INFECTION ? Optional.of(State.decode(wound.a(), wound.b()).stage())
                : Optional.empty();
    }
}
