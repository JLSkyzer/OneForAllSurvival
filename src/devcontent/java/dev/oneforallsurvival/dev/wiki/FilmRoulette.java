package dev.oneforallsurvival.dev.wiki;

import dev.oneforallsurvival.dev.FilmPrise;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;

/**
 * La prise de vues continue de la vidéo de la roulette (scène {@code casino:film-roulette}, développement seulement) : une
 * image par rendu à 30 par seconde dans {@code run-wiki/film-roulette}, avec un curseur dessiné qui glisse d'une case à
 * l'autre. {@code termine.json} note les images recopiées (retards du client) et {@code ages.csv} l'âge du lancer dessiné
 * à chaque image : la mesure de la fluidité.
 */
final class FilmRoulette {

    private FilmPrise prise;
    private boolean enCours;
    private String titre = "";
    private String legende = "";
    private boolean enBas;
    private double[] de;
    private double[] vers;
    private long depart;
    private long duree;
    private final List<String> ages = new ArrayList<>();
    private DoubleSupplier age = () -> -1D;
    private Path dossier;

    void ouvrir(Minecraft mc) {
        try {
            dossier = mc.gameDirectory.toPath().resolve("film-roulette");
            prise = new FilmPrise(dossier, true);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, TickEvent.RenderTickEvent.class, this::image);
    }

    void suivre(DoubleSupplier ageDuLancer) {
        age = ageDuLancer;
    }

    /** Le tapis agrandi, un peu descendu pour laisser la légende au-dessus. */
    void grosPlanEcran(boolean oui) {
        if (oui) {
            prise.grosPlanAvecCurseur(640, 330, 1.3);
        } else {
            prise.pleinCadre();
        }
    }

    void plan(String nouveauTitre, String nouvelleLegende, boolean bas) {
        titre = nouveauTitre;
        legende = nouvelleLegende;
        enBas = bas;
        enCours = true;
        prise.plan(nouveauTitre, nouveauTitre);
    }

    void couper() {
        enCours = false;
        prise.couper();
    }

    void curseurVers(double[] cible, long ms) {
        de = position();
        vers = cible;
        if (de == null) {
            de = cible;
        }
        depart = System.nanoTime();
        duree = ms * 1_000_000L;
    }

    void curseurAbsent() {
        de = null;
        vers = null;
    }

    void fermer() {
        enCours = false;
        prise.terminer(null);
        try {
            Files.write(dossier.resolve("ages.csv"), ages);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        WikiStudio.LOG.info("[wiki] film roulette : {} images, {} recopiées", prise.images(), prise.copies());
        prise = null;
    }

    private double[] position() {
        if (vers == null) {
            return null;
        }
        double t = duree <= 0 ? 1.0 : Math.min(1.0, (System.nanoTime() - depart) / (double) duree);
        double e = t * t * (3 - 2 * t);
        return new double[] {de[0] + (vers[0] - de[0]) * e, de[1] + (vers[1] - de[1]) * e};
    }

    private void image(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && enCours && prise != null) {
            Minecraft mc = Minecraft.getInstance();
            int avant = prise.images();
            prise.capturer(mc, titre, legende, mc.screen == null ? null : position(), enBas);
            double a = age.getAsDouble();
            if (prise.images() > avant && a >= 0) {
                ages.add(String.format(Locale.ROOT, "%d;%.3f", avant + 1, a));
            }
        }
    }
}
