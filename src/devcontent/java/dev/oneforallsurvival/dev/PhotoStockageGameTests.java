package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoLog;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.PhotoStore.Stored;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Le stockage des photos côté serveur (lot T4, tâche 1) : une photo se range hors du fil du serveur et se relit
 * identique, y compris après une écriture et une lecture de l'index sur fichier ; le frein et les quotas refusent
 * avant tout travail ; le balayage garde ce qui est cité et supprime le reste. Aucun paquet : la tâche 3 branche le
 * réseau.
 *
 * <p>Trois lots : {@code telephone_photos_stock} (auteurs distincts, réglages du jeu), et un lot par total global
 * ({@code telephone_photos_quota} pour le plafond d'un joueur, {@code telephone_photos_quota_serveur} pour celui du
 * serveur). Les fichiers vont dans un dossier propre à l'essai, effacé au début et à la fin ; les plafonds des deux
 * derniers lots sont abaissés (le test du plafond réel de 60 photos par joueur et de 3 000 pour le serveur est en
 * JUnit). Dans les séquences, aucune exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PhotoStockageGameTests {

    static final String STOCK = "telephone_photos_stock";
    static final String QUOTA = "telephone_photos_quota";
    static final String QUOTA_SERVEUR = "telephone_photos_quota_serveur";
    /** Un lot à lui : une source de références inscrite par un voisin changerait le résultat. */
    static final String SANS_SOURCE = "telephone_photos_sans_source";

    private static final Vec3 ICI = new Vec3(1, 2, 1);

    private static Path dossier;

    private PhotoStockageGameTests() {}

    // ---------------------------------------------------------------------------------------------
    // Montage des lots
    // ---------------------------------------------------------------------------------------------

    /** Un dossier neuf pour ce lot, plafonds donnés (nul : ceux du jeu). */
    static void preparer(Limits limites) {
        ranger();
        try {
            dossier = Files.createTempDirectory("photos-essai-");
        } catch (IOException e) {
            throw new IllegalStateException("dossier d'essai des photos : " + e.getClass().getSimpleName());
        }
        PhotoStore.overrideForTests(dossier, limites);
    }

    /** Rend les réglages du jeu, vide l'index des photos d'essai et efface le dossier. */
    static void ranger() {
        PhotoStore.overrideForTests(null, null);
        if (dossier != null) {
            effacer(dossier);
            dossier = null;
        }
    }

    private static final List<JoueurDeTest> OUVERTS = new CopyOnWriteArrayList<>();

    /** Un joueur d'essai que l'{@code @AfterBatch} fera partir même si l'essai échoue (leçon du 2026-11-24). */
    static JoueurDeTest joueur(GameTestHelper helper, String nom) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(ICI));
        OUVERTS.add(j);
        return j;
    }

    static void apresJoueurs() {
        for (JoueurDeTest j : OUVERTS) {
            if (j.connecte()) {
                j.quitter();
            }
        }
        OUVERTS.clear();
    }

    static void effacer(Path racine) {
        if (!Files.exists(racine)) {
            return;
        }
        try (var flux = Files.walk(racine)) {
            flux.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            // Le dossier d'un essai oublié ne gêne personne : il est temporaire.
        }
    }

    /** Oublie toute photo de l'index et du journal du serveur (le monde d'essai est partagé par tous les lots). */
    static void viderRegistres(MinecraftServer serveur) {
        PhotoStore.Engine moteur = PhotoStore.engine(serveur);
        for (PhotoIndex.Entry e : moteur.index().all()) {
            moteur.index().remove(e.id());
        }
    }

    @BeforeBatch(batch = STOCK)
    public static void avantStock(ServerLevel level) {
        preparer(null);
        viderRegistres(level.getServer());
    }

    @AfterBatch(batch = STOCK)
    public static void apresStock(ServerLevel level) {
        viderRegistres(level.getServer());
        ranger();
        apresJoueurs();
    }

    @BeforeBatch(batch = SANS_SOURCE)
    public static void avantSansSource(ServerLevel level) {
        // Les galeries sont une source de références depuis la tâche 4 : ce lot ne les voit pas.
        PhotoStore.muteSourcesForTests(true);
        preparer(null);
        viderRegistres(level.getServer());
    }

    @AfterBatch(batch = SANS_SOURCE)
    public static void apresSansSource(ServerLevel level) {
        PhotoStore.muteSourcesForTests(false);
        viderRegistres(level.getServer());
        ranger();
        apresJoueurs();
    }

    @BeforeBatch(batch = QUOTA)
    public static void avantQuota(ServerLevel level) {
        preparer(new Limits(65_536, 640, 360, 3, 100, 100));
        viderRegistres(level.getServer());
    }

    @AfterBatch(batch = QUOTA)
    public static void apresQuota(ServerLevel level) {
        viderRegistres(level.getServer());
        ranger();
        apresJoueurs();
    }

    @BeforeBatch(batch = QUOTA_SERVEUR)
    public static void avantQuotaServeur(ServerLevel level) {
        preparer(new Limits(65_536, 640, 360, 100, 4, 100));
        viderRegistres(level.getServer());
    }

    @AfterBatch(batch = QUOTA_SERVEUR)
    public static void apresQuotaServeur(ServerLevel level) {
        viderRegistres(level.getServer());
        ranger();
        apresJoueurs();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Une vraie image 640 x 360 encodée en JPEG par le JDK. */
    static byte[] vraieImage(int graine) {
        BufferedImage image = new BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 360; y++) {
            for (int x = 0; x < 640; x++) {
                image.setRGB(x, y, ((x * 255 / 640) << 16) | ((y * 255 / 360) << 8) | ((x + y + graine) & 0xFF));
            }
        }
        ByteArrayOutputStream flux = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpg", flux);
        } catch (IOException e) {
            throw new IllegalStateException("encodage JPEG d'essai");
        }
        return flux.toByteArray();
    }

    /**
     * Une vraie image {@code l} x {@code h} encodée en JPEG : dégradé, cadre de 8 pixels, deux diagonales et un disque au
     * centre (on voit tout de suite si elle est recadrée ou déformée).
     */
    static byte[] imageDeTaille(int l, int h, int graine) {
        BufferedImage image = new BufferedImage(l, h, BufferedImage.TYPE_INT_RGB);
        int cx = l / 2;
        int cy = h / 2;
        int rayon = Math.min(l, h) / 4;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < l; x++) {
                int rgb = ((x * 255 / l) << 16) | ((y * 255 / h) << 8) | ((x + y + graine) & 0xFF);
                if (x < 8 || y < 8 || x >= l - 8 || y >= h - 8) {
                    rgb = 0xFFFFFF;
                } else if (Math.abs(x * h - y * l) < 3 * l || Math.abs((l - 1 - x) * h - y * l) < 3 * l) {
                    rgb = 0x000000;
                } else if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < rayon * rayon) {
                    rgb = 0xFFD000;
                }
                image.setRGB(x, y, rgb);
            }
        }
        ByteArrayOutputStream flux = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpg", flux);
        } catch (IOException e) {
            throw new IllegalStateException("encodage JPEG d'essai");
        }
        return flux.toByteArray();
    }

    private static PhotoStore.Engine moteur(GameTestHelper helper) {
        return PhotoStore.engine(helper.getLevel().getServer());
    }

    /** Le résultat final d'un envoi, publié au tic suivant. */
    private static final class Fin {
        final AtomicReference<Stored> resultat = new AtomicReference<>();
    }

    private static Stored deposer(JoueurDeTest auteur, UUID telephone, byte[] jpeg, boolean selfie, Fin fin) {
        return PhotoStore.store(auteur.joueur(), telephone, jpeg, selfie, fin == null ? null : fin.resultat::set);
    }

    // ---------------------------------------------------------------------------------------------
    // Lot stock
    // ---------------------------------------------------------------------------------------------

    /** Une ligne du journal du serveur vue par l'essai : message formaté, jamais l'image. */
    private static final class Capture extends AbstractAppender {
        final List<String> messages = new CopyOnWriteArrayList<>();

        Capture() {
            super("photos-essai", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    }

    @GameTest(template = "test/plancher", batch = STOCK, timeoutTicks = 200)
    public static void unePhotoSeRangeSeRelitIdentiqueEtLaisseUneLigneAuJournal(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = joueur(helper, "PhotoStock");
        byte[] jpeg = vraieImage(1);
        UUID telephone = UUID.randomUUID();
        Fin fin = new Fin();
        Capture capture = new Capture();
        capture.start();
        org.apache.logging.log4j.core.Logger journal = (org.apache.logging.log4j.core.Logger) LogManager.getLogger(
                "dev.oneforallsurvival.phone.photo.PhotoStore");
        journal.addAppender(capture);
        long[] bornes = new long[2];
        UUID[] id = new UUID[1];
        AtomicReference<Optional<byte[]>> lu = new AtomicReference<>();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(jpeg.length <= PhoneConfig.photoMaxBytes(), "la photo d'essai tient : "
                            + jpeg.length);
                    bornes[0] = EconomyClock.now();
                    Stored stocke = deposer(auteur, telephone, jpeg, true, fin);
                    bornes[1] = EconomyClock.now();
                    helper.assertTrue(stocke.outcome() == Outcome.STORED && stocke.id() != null,
                            "acceptée : " + stocke.outcome());
                    id[0] = stocke.id();
                    PhotoIndex.Entry entree = moteur(helper).index().get(id[0]).orElse(null);
                    helper.assertTrue(entree != null && entree.author().equals(auteur.uuid())
                            && entree.authorName().equals("PhotoStock") && entree.phoneId().equals(telephone)
                            && entree.bytes() == jpeg.length && entree.selfie() && entree.live(),
                            "entrée à l'index : " + entree);
                    helper.assertTrue(entree.atMillis() >= bornes[0] && entree.atMillis() <= bornes[1],
                            "date de l'horloge de l'économie : " + entree.atMillis() + " pas dans " + bornes[0] + ".."
                                    + bornes[1]);
                })
                .thenWaitUntil(() -> helper.assertTrue(fin.resultat.get() != null, "écriture pas encore publiée"))
                .thenExecute(() -> {
                    journal.removeAppender(capture);
                    capture.stop();
                    helper.assertTrue(fin.resultat.get().outcome() == Outcome.STORED
                            && id[0].equals(fin.resultat.get().id()), "résultat publié : " + fin.resultat.get());
                    // Fichier présent, nommé d'après l'identifiant seul.
                    helper.assertTrue(Files.exists(dossier.resolve(id[0] + ".jpg")), "fichier de la photo");
                    // L'index et le journal, écrits sur fichier puis relus (monde relancé).
                    PhotoStore.Engine moteur = moteur(helper);
                    File fichier = null;
                    PhotoIndex relu = null;
                    PhotoLog journalRelu = null;
                    try {
                        fichier = Files.createTempFile("photos-index-essai", ".dat").toFile();
                        NbtIo.writeCompressed(moteur.index().save(new CompoundTag()), fichier);
                        relu = PhotoIndex.load(NbtIo.readCompressed(fichier));
                        NbtIo.writeCompressed(moteur.log().save(new CompoundTag()), fichier);
                        journalRelu = PhotoLog.load(NbtIo.readCompressed(fichier));
                    } catch (IOException e) {
                        helper.fail("fichier de l'index : " + e.getClass().getSimpleName());
                    } finally {
                        if (fichier != null && !fichier.delete()) {
                            fichier.deleteOnExit();
                        }
                    }
                    helper.assertTrue(relu != null && relu.get(id[0]).equals(moteur.index().get(id[0])),
                            "l'index relu garde l'entrée");
                    helper.assertTrue(relu.countBy(auteur.uuid()) == 1, "quota relu : " + relu.countBy(auteur.uuid()));
                    PhotoLog.Line ligne = journalRelu.latest(100).stream().filter(l -> l.photo().equals(id[0]))
                            .findFirst().orElse(null);
                    helper.assertTrue(ligne != null && ligne.kind() == PhotoLog.Kind.UPLOAD
                            && ligne.author().equals(auteur.uuid()) && ligne.authorName().equals("PhotoStock")
                            && ligne.phoneId().equals(telephone) && ligne.bytes() == jpeg.length,
                            "ligne d'envoi au journal : " + ligne);
                    // La ligne du journal du serveur : identifiant, nom, taille ; ni UUID du titulaire ni octet.
                    String attendue = "Photo " + id[0] + " de PhotoStock : " + jpeg.length + " octets";
                    helper.assertTrue(capture.messages.contains(attendue), "journal du serveur : " + capture.messages);
                    helper.assertTrue(capture.messages.stream().noneMatch(m -> m.contains(auteur.uuid().toString())
                            || m.contains(telephone.toString())), "aucun UUID de titulaire dans le journal du serveur");
                })
                .thenExecute(() -> {
                    // Relue par le chemin de lecture : les mêmes octets, publiés au tic suivant.
                    PhotoStore.read(serveur, id[0], lu::set);
                    helper.assertTrue(lu.get() == null, "la lecture ne rend rien sur le fil du serveur");
                })
                .thenWaitUntil(() -> helper.assertTrue(lu.get() != null, "lecture pas encore publiée"))
                .thenExecute(() -> {
                    byte[] relue = lu.get().orElse(null);
                    helper.assertTrue(relue != null && java.util.Arrays.equals(relue, jpeg),
                            "les octets relus sont ceux envoyés");
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = STOCK, timeoutTicks = 100)
    public static void unRefusNEcritRienEtNeReservePas(GameTestHelper helper) {
        JoueurDeTest auteur = joueur(helper, "PhotoRefus");
        PhotoStore.Engine moteur = moteur(helper);
        helper.startSequence()
                // Les essais voisins du même lot écrivent sur le même moteur : on attend la fin de leurs écritures.
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "écritures en cours"))
                .thenExecute(() -> {
                    var fichiers = moteur.files().present();
                    int attente = moteur.pendingWrites();
                    byte[] fausse = "ceci n'est pas une image".getBytes();
                    byte[] trop = new byte[PhoneConfig.photoMaxBytes() + 1];
                    trop[0] = (byte) 0xFF;
                    trop[1] = (byte) 0xD8;
                    for (byte[] mauvais : List.of(fausse, trop, new byte[0])) {
                        Stored refus = deposer(auteur, UUID.randomUUID(), mauvais, false, null);
                        helper.assertTrue(refus.outcome() == Outcome.INVALID && refus.id() == null,
                                "refus : " + refus.outcome());
                    }
                    helper.assertTrue(moteur.index().countBy(auteur.uuid()) == 0, "rien inscrit");
                    helper.assertTrue(moteur.pendingWrites() == attente, "aucune écriture lancée");
                    helper.assertTrue(fichiers.containsAll(moteur.files().present()), "aucun fichier de plus");
                    auteur.quitter();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = STOCK, timeoutTicks = 200)
    public static void leFreinRefuseLaSeptiemePhotoDeLaMinuteEtLesPlafondsSontCeuxDuCahier(GameTestHelper helper) {
        helper.assertTrue(PhoneConfig.photosPerPlayer() == 60 && PhoneConfig.photosServerMax() == 3_000
                && PhoneConfig.photosPerMinute() == 6 && PhoneConfig.photoMaxBytes() == 1_048_576
                && PhoneConfig.photoMaxWidth() == 3_840 && PhoneConfig.photoMaxHeight() == 2_160
                && PhoneConfig.galleryMax() == 200, "réglages par défaut du cahier");
        JoueurDeTest vite = joueur(helper, "PhotoVite");
        JoueurDeTest autre = joueur(helper, "PhotoCalme");
        byte[] jpeg = vraieImage(2);
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 6; i++) {
                        helper.assertTrue(deposer(vite, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED,
                                "photo " + i);
                    }
                    Stored refusee = deposer(vite, UUID.randomUUID(), jpeg, false, null);
                    helper.assertTrue(refusee.outcome() == Outcome.TOO_FAST && refusee.id() == null,
                            "septième : " + refusee.outcome());
                    helper.assertTrue(moteur(helper).index().countBy(vite.uuid()) == 6, "rien d'inscrit au refus");
                    helper.assertTrue(deposer(autre, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED,
                            "le frein est par joueur");
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur(helper).pendingWrites() == 0, "écritures en cours"))
                .thenExecute(() -> {
                    vite.quitter();
                    autre.quitter();
                })
                .thenSucceed();
    }

    /** Une photo ancienne posée à la main (index et fichier), pour un balayage sans toucher à l'horloge. */
    private static UUID ancienne(PhotoStore.Engine moteur, UUID auteur, String nom, byte[] jpeg) {
        UUID id = UUID.randomUUID();
        long vieille = EconomyClock.now() - 2 * PhotoRules.SWEEP_GRACE_MILLIS;
        moteur.index().add(new PhotoIndex.Entry(id, auteur, nom, UUID.randomUUID(), vieille, jpeg.length, false, null));
        try {
            moteur.files().write(id, jpeg);
        } catch (IOException e) {
            throw new IllegalStateException("écriture d'une photo ancienne d'essai");
        }
        return id;
    }

    @GameTest(template = "test/plancher", batch = STOCK, timeoutTicks = 300)
    public static void leBalayageGardeLaCiteSupprimeLOrphelineEtLeFichierSansEntree(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        PhotoStore.Engine moteur = moteur(helper);
        UUID auteur = UUID.nameUUIDFromBytes("PhotoBalai".getBytes());
        byte[] jpeg = vraieImage(3);
        UUID cite = ancienne(moteur, auteur, "PhotoBalai", jpeg);
        UUID orpheline = ancienne(moteur, auteur, "PhotoBalai", jpeg);
        UUID sansEntree = UUID.randomUUID();
        try {
            moteur.files().write(sansEntree, jpeg);
        } catch (IOException e) {
            helper.fail("fichier d'essai : " + e.getClass().getSimpleName());
        }
        // Les photos des autres essais du lot restent citées : seule l'orpheline de celui-ci est visée.
        Runnable retrait = PhotoStore.addReferenceSource(s -> {
            Set<UUID> toutes = new java.util.HashSet<>(PhotoStore.engine(s).index().live());
            toutes.remove(orpheline);
            return toutes;
        });
        AtomicInteger resultat = new AtomicInteger(Integer.MIN_VALUE);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(moteur.index().countBy(auteur) == 2, "deux photos au départ");
                    PhotoStore.sweep(serveur, resultat::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(resultat.get() != Integer.MIN_VALUE, "balayage pas fini"))
                .thenIdle(5)
                .thenExecute(() -> {
                    retrait.run();
                    helper.assertTrue(resultat.get() == 2, "deux suppressions (orpheline et fichier seul) : "
                            + resultat.get());
                    helper.assertTrue(moteur.index().get(cite).isPresent()
                            && Files.exists(dossier.resolve(cite + ".jpg")), "la citée reste");
                    helper.assertTrue(moteur.index().get(orpheline).isEmpty()
                            && !Files.exists(dossier.resolve(orpheline + ".jpg")), "l'orpheline part");
                    helper.assertTrue(!Files.exists(dossier.resolve(sansEntree + ".jpg")), "le fichier sans entrée part");
                    helper.assertTrue(moteur.index().countBy(auteur) == 1, "quota libéré : "
                            + moteur.index().countBy(auteur));
                    PhotoLog.Line ligne = moteur.log().latest(100).stream().filter(l -> l.photo().equals(orpheline))
                            .findFirst().orElse(null);
                    helper.assertTrue(ligne != null && ligne.kind() == PhotoLog.Kind.SWEPT
                            && ligne.author().equals(auteur), "ligne de balayage : " + ligne);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = SANS_SOURCE, timeoutTicks = 200)
    public static void sansSourceDeReferencesLeBalayageNeSupprimeRien(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        PhotoStore.Engine moteur = moteur(helper);
        UUID auteur = UUID.nameUUIDFromBytes("PhotoSansSource".getBytes());
        UUID id = ancienne(moteur, auteur, "PhotoSansSource", vraieImage(4));
        AtomicInteger resultat = new AtomicInteger(Integer.MIN_VALUE);
        helper.startSequence()
                .thenExecute(() -> PhotoStore.sweep(serveur, resultat::set))
                .thenWaitUntil(() -> helper.assertTrue(resultat.get() != Integer.MIN_VALUE, "balayage pas fini"))
                .thenExecute(() -> {
                    helper.assertTrue(resultat.get() == -1, "sans source, rien n'est balayé : " + resultat.get());
                    helper.assertTrue(moteur.index().get(id).isPresent() && Files.exists(dossier.resolve(id + ".jpg")),
                            "la photo ancienne reste");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot quota (plafond d'un joueur)
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = QUOTA, timeoutTicks = 300)
    public static void leQuotaDuJoueurRefuseSansRienEcrireEtSeLibereAuBalayage(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest plein = joueur(helper, "PhotoPlein");
        JoueurDeTest libre = joueur(helper, "PhotoLibre");
        PhotoStore.Engine moteur = moteur(helper);
        byte[] jpeg = vraieImage(5);
        List<UUID> ids = new ArrayList<>();
        AtomicInteger resultat = new AtomicInteger(Integer.MIN_VALUE);
        Runnable[] retrait = new Runnable[1];
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 3; i++) {
                        Stored s = deposer(plein, UUID.randomUUID(), jpeg, false, null);
                        helper.assertTrue(s.outcome() == Outcome.STORED, "photo " + i + " : " + s.outcome());
                        ids.add(s.id());
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "écritures en cours"))
                .thenExecute(() -> {
                    int fichiers = moteur.files().present().size();
                    int entrees = moteur.index().size();
                    Stored refusee = deposer(plein, UUID.randomUUID(), jpeg, false, null);
                    helper.assertTrue(refusee.outcome() == Outcome.PLAYER_FULL && refusee.id() == null,
                            "quatrième : " + refusee.outcome());
                    helper.assertTrue(moteur.pendingWrites() == 0, "aucune écriture lancée au refus");
                    helper.assertTrue(moteur.index().size() == entrees, "rien d'inscrit au refus");
                    helper.assertTrue(moteur.files().present().size() == fichiers, "aucun fichier au refus");
                    helper.assertTrue(deposer(libre, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED,
                            "l'autre joueur n'est pas touché");
                    // Les photos de « plein » ne sont plus citées par rien : elles sont plus vieilles que la grâce.
                    for (UUID id : ids) {
                        PhotoIndex.Entry e = moteur.index().get(id).orElseThrow();
                        moteur.index().remove(id);
                        moteur.index().add(new PhotoIndex.Entry(id, e.author(), e.authorName(), e.phoneId(),
                                EconomyClock.now() - 2 * PhotoRules.SWEEP_GRACE_MILLIS, e.bytes(), false, null));
                    }
                    retrait[0] = PhotoStore.addReferenceSource(s -> Set.of());
                    PhotoStore.sweep(serveur, resultat::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(resultat.get() != Integer.MIN_VALUE, "balayage pas fini"))
                .thenExecute(() -> {
                    retrait[0].run();
                    helper.assertTrue(moteur.index().countBy(plein.uuid()) == 0, "quota libéré par le balayage");
                    helper.assertTrue(deposer(plein, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED,
                            "une photo de nouveau acceptée");
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "écritures en cours"))
                .thenExecute(() -> {
                    plein.quitter();
                    libre.quitter();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot quota du serveur
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = QUOTA_SERVEUR, timeoutTicks = 300)
    public static void leQuotaDuServeurRefuseATousSansRienEcrire(GameTestHelper helper) {
        JoueurDeTest a = joueur(helper, "PhotoServA");
        JoueurDeTest b = joueur(helper, "PhotoServB");
        JoueurDeTest c = joueur(helper, "PhotoServC");
        PhotoStore.Engine moteur = moteur(helper);
        byte[] jpeg = vraieImage(6);
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 2; i++) {
                        helper.assertTrue(deposer(a, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED
                                && deposer(b, UUID.randomUUID(), jpeg, false, null).outcome() == Outcome.STORED,
                                "photos " + i);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(moteur.pendingWrites() == 0, "écritures en cours"))
                .thenExecute(() -> {
                    int fichiers = moteur.files().present().size();
                    Stored refusee = deposer(c, UUID.randomUUID(), jpeg, false, null);
                    helper.assertTrue(refusee.outcome() == Outcome.SERVER_FULL && refusee.id() == null,
                            "cinquième : " + refusee.outcome());
                    helper.assertTrue(moteur.pendingWrites() == 0 && moteur.index().size() == 4
                            && moteur.files().present().size() == fichiers, "rien d'écrit ni d'inscrit au refus");
                    helper.assertTrue(moteur.index().countBy(c.uuid()) == 0, "rien de réservé pour C");
                    a.quitter();
                    b.quitter();
                    c.quitter();
                })
                .thenSucceed();
    }
}
