package dev.oneforallsurvival.hospital.station;

import dev.oneforallsurvival.hospital.HospitalConfig;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Le déroulé d'un traitement de la centrifugeuse ou du purificateur : il prend du temps, il n'avance que sous courant,
 * et rend son résultat dans les cases à la fin. Une coupure suspend sans rien perdre (la progression, le contenu et
 * l'état de marche restent), le courant revenu le traitement reprend où il s'était arrêté. La réfrigérée va plus vite
 * (une part de la durée, réglage).
 *
 * <p>Le cœur chiffré ({@link #step}, {@link #duration}) ne touche à aucun objet du jeu ; {@link #next} y ajoute la
 * fin du traitement (la table de {@link CentrifugeRecipes}).
 */
public final class CentrifugeProcess {

    /** Un pas du traitement : la progression, la durée, s'il marche encore, et s'il vient de finir. */
    public record Step(int progress, int total, boolean running, boolean finished) {}

    private CentrifugeProcess() {}

    /**
     * La durée d'un traitement, en ticks (au moins 1) : {@code seconds} secondes, multipliées par {@code factor} pour la
     * centrifugeuse réfrigérée seulement.
     */
    public static int duration(int seconds, double factor, boolean refrigerated) {
        double ticks = Math.max(1, seconds) * 20.0 * (refrigerated ? factor : 1.0);
        return Math.max(1, (int) Math.round(ticks));
    }

    /** La durée réglée de ce genre de station (réglages de {@link HospitalConfig}). */
    public static int duration(StationKind kind, boolean refrigerated) {
        return kind == StationKind.PURIFIER
                ? duration(HospitalConfig.purifierSeconds(), 1.0, false)
                : duration(HospitalConfig.centrifugeSeconds(), HospitalConfig.refrigeratedFactor(), refrigerated);
    }

    /** La charge, en FE par tick, que ce genre de station déclare au coffret pendant un traitement. */
    public static int load(StationKind kind) {
        return kind == StationKind.PURIFIER ? HospitalConfig.purifierLoad() : HospitalConfig.centrifugeLoad();
    }

    /**
     * Un pas de {@code ticks} ticks. Sans traitement en cours, ou sans courant, rien n'avance. Le traitement finit quand
     * la progression atteint la durée ; elle ne la dépasse jamais.
     */
    public static Step step(int progress, int total, boolean running, boolean powered, int ticks) {
        if (!running) {
            return new Step(progress, total, false, false);
        }
        int safeTotal = Math.max(0, total);
        int moved = powered ? Math.min(safeTotal, Math.max(0, progress) + Math.max(0, ticks)) : Math.max(0, progress);
        boolean finished = moved >= safeTotal;
        return new Step(Math.min(moved, safeTotal), safeTotal, !finished, finished);
    }

    /**
     * Fait avancer le traitement de cet état de {@code ticks} ticks, sous courant ou non, et le rend (le même objet,
     * modifié : les menus ouverts le lisent). À la fin, la recette de la machine est appliquée aux cases ; si les cases
     * ne vont plus à aucune recette, rien n'est consommé et le traitement s'arrête.
     */
    public static StationData next(StationKind kind, StationData data, boolean powered, int ticks) {
        return next(kind, data, powered, ticks, bound -> ThreadLocalRandom.current().nextInt(bound));
    }

    /** Comme {@link #next(StationKind, StationData, boolean, int)}, avec le hasard du purificateur fourni. */
    public static StationData next(StationKind kind, StationData data, boolean powered, int ticks,
            IntUnaryOperator pick) {
        Step step = step(data.progress(), data.total(), data.running(), powered, ticks);
        if (!data.running()) {
            return data;
        }
        if (!step.finished()) {
            data.setProgress(step.progress(), step.total());
            return data;
        }
        Optional<CentrifugeRecipes.Recipe> recipe = CentrifugeRecipes.find(kind, data);
        if (recipe.isPresent()) {
            CentrifugeRecipes.apply(recipe.get(), data, pick);
        }
        data.setProgress(0, 0);
        data.setRunning(false);
        return data;
    }

    /** Une recette ira-t-elle à son terme avec ce contenu ? (le bouton « Lancer » n'est offert que pour un oui) */
    public static boolean canStart(StationKind kind, StationData data) {
        return !data.running() && CentrifugeRecipes.find(kind, data).isPresent();
    }
}
