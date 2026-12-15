package dev.oneforallsurvival.farm.care;

/**
 * Les règles pures du bien-être des animaux d'élevage (feature 28), sans aucun accès au jeu pour les essayer seules.
 *
 * <p>La faim est un compteur de <b>ticks vécus depuis le dernier repas</b> : il n'avance que quand l'animal est
 * chargé, donc il se fige tout seul en zone déchargée. L'eau et l'espace plafonnent l'état à « normal », ils ne le font
 * jamais descendre ; rien ici ne tue ni ne fait disparaître un animal.
 */
public final class AnimalCareRules {

    /** Rassasié, normal (comportement vanilla) ou affamé (il cesse seulement de produire). */
    public enum Hunger { SATED, NORMAL, HUNGRY }

    /** Les seuils réglables : rassasié avant {@code satedTicks}, normal avant {@code hungryTicks}, affamé ensuite. */
    public record Settings(int satedTicks, int hungryTicks, int crowdLimit) {
        public Settings {
            if (satedTicks < 1 || hungryTicks <= satedTicks || crowdLimit < 1) {
                throw new IllegalArgumentException("seuils incohérents : " + satedTicks + ", " + hungryTicks + ", " + crowdLimit);
            }
        }
    }

    /** Valeurs de départ : 1 h vécue rassasié, 3 h avant la faim, 12 animaux au plus dans le rayon. */
    public static final Settings DEFAULTS = new Settings(72_000, 216_000, 12);
    /** Chance, pour un animal rassasié, d'une part de viande en plus à l'abattage. */
    public static final double EXTRA_MEAT_CHANCE = 0.25D;
    /** Une poule rassasiée pond une fois et demie plus vite : l'attente perd cette fraction en plus. */
    public static final double LAYING_SPEEDUP = 0.5D;
    /** Chance par seconde qu'une brebis rassasiée tondue retrouve sa laine. */
    public static final double WOOL_REGROW_PER_SECOND = 1.0D / 40.0D;

    private AnimalCareRules() {}

    /** Ticks depuis le dernier repas d'un animal jamais vu : normal, rien n'est puni le premier jour. */
    public static long initial(Settings settings) {
        return settings.satedTicks();
    }

    /** Le compteur avancé de {@code ticks} vécus, plafonné pour ne jamais déborder. */
    public static long advance(long sinceMeal, int ticks) {
        long next = sinceMeal + Math.max(0, ticks);
        return next < 0 ? Long.MAX_VALUE / 2 : Math.min(next, Long.MAX_VALUE / 2);
    }

    /** L'état dû à la faim seule. */
    public static Hunger raw(long sinceMeal, Settings settings) {
        if (sinceMeal < settings.satedTicks()) {
            return Hunger.SATED;
        }
        return sinceMeal < settings.hungryTicks() ? Hunger.NORMAL : Hunger.HUNGRY;
    }

    /** L'état réel : sans eau à portée ou à l'étroit, jamais au-dessus de normal ; jamais en dessous de ce que dit la faim. */
    public static Hunger effective(long sinceMeal, boolean watered, boolean spaced, Settings settings) {
        Hunger raw = raw(sinceMeal, settings);
        if (raw == Hunger.SATED && !(watered && spaced)) {
            return Hunger.NORMAL;
        }
        return raw;
    }

    /** Trop d'animaux dans le rayon : plus de {@code crowdLimit}, l'animal compris. */
    public static boolean crowded(int animalsInRadius, Settings settings) {
        return animalsInRadius > settings.crowdLimit();
    }

    /** La mangeoire sert un animal qui n'est plus rassasié (faim seule : l'eau et l'espace n'y changent rien). */
    public static boolean wantsToEat(long sinceMeal, Settings settings) {
        return raw(sinceMeal, settings) != Hunger.SATED;
    }

    public static boolean canBreed(Hunger hunger) {
        return hunger != Hunger.HUNGRY;
    }

    public static boolean canProduce(Hunger hunger) {
        return hunger != Hunger.HUNGRY;
    }

    /**
     * Repas par animal et par heure vécue pour rester rassasié : l'attente entre deux repas est {@code satedTicks}.
     * Sert à vérifier que l'élevage n'est pas une corvée.
     */
    public static double mealsPerHour(Settings settings) {
        return 72_000.0D / settings.satedTicks();
    }

    /** Heures vécues qu'une réserve de {@code items} repas tient pour {@code animals} animaux qui mangent à chaque seuil. */
    public static double hoursPerStock(int items, int animals, Settings settings) {
        return animals <= 0 ? Double.POSITIVE_INFINITY : items / (animals * mealsPerHour(settings));
    }
}
