package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoActions;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.PhotoUploads;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'envoi des photos par paquets morcelés (lot T4, tâche 3), joué par le gestionnaire de paquets : les octets sont
 * écrits puis relus comme le serveur les lit, le paquet est traité sur place ({@link JoueurDeTest#envoyer}). Un envoi
 * complet en plusieurs morceaux est rangé et relu identique ; un morceau hors ordre, trop court, un total menteur ou
 * une image qui n'est pas un JPEG ne laissent rien (ni fichier, ni entrée, ni mémoire retenue) ; un joueur qui part ou
 * change de dimension rend sa mémoire ; un envoi abandonné est jeté au bout de 30 s ; un téléphone verrouillé, d'un
 * autre, hors de la main, ou un faux joueur ne passent pas.
 *
 * <p>Deux lots : {@code telephone_photos_envoi} (réglages du jeu) et {@code telephone_photos_envoi_quota} (le quota
 * d'un joueur y est abaissé : un total global a un lot à lui). Chaque essai a ses joueurs sous des noms qui lui sont
 * propres. Dans les séquences, aucune exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PhotoEnvoiGameTests {

    static final String LOT = "telephone_photos_envoi";
    static final String LOT_QUOTA = "telephone_photos_envoi_quota";

    private PhotoEnvoiGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        PhotoStockageGameTests.preparer(null);
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoActions.reset();
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        PhotoActions.reset();
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoStockageGameTests.ranger();
        PhotoStockageGameTests.apresJoueurs();
    }

    @BeforeBatch(batch = LOT_QUOTA)
    public static void avantQuota(ServerLevel level) {
        PhotoStockageGameTests.preparer(new Limits(65_536, 640, 360, 2, 100, 100));
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoActions.reset();
    }

    @AfterBatch(batch = LOT_QUOTA)
    public static void apresQuota(ServerLevel level) {
        PhotoActions.reset();
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoStockageGameTests.ranger();
        PhotoStockageGameTests.apresJoueurs();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Un joueur d'essai, téléphone chargé en main, écran ouvert et déverrouillé. */
    static JoueurDeTest porteur(GameTestHelper helper, String nom) {
        JoueurDeTest j = PhotoStockageGameTests.joueur(helper, nom);
        ItemStack phone = new ItemStack(PhoneRegistry.PHONE.get());
        PhoneItem.store(phone, PhoneConfig.capacity());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, phone);
        AppelPaquetsGameTests.deverrouille(helper, j);
        return j;
    }

    /**
     * Une vraie image 640 x 360, gonflée de segments de commentaire JPEG (65 533 octets au plus chacun) jusqu'à
     * {@code taille} octets : plusieurs morceaux, jusqu'à une photo de la taille d'un écran.
     */
    static byte[] image(int graine, int taille) {
        byte[] vraie = PhotoStockageGameTests.vraieImage(graine);
        int reste = taille - vraie.length;
        if (reste <= 4) {
            return vraie;
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(taille + 16);
        out.write(vraie[0]);
        out.write(vraie[1]);
        while (reste > 4) {
            int segment = Math.min(reste - 2, 65_533);
            out.write(0xFF);
            out.write(0xFE);
            out.write(segment >> 8);
            out.write(segment);
            byte[] remplissage = new byte[segment - 2];
            Arrays.fill(remplissage, (byte) 0x20);
            out.write(remplissage, 0, remplissage.length);
            reste -= segment + 2;
        }
        out.write(vraie, 2, vraie.length - 2);
        return out.toByteArray();
    }

    static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    static byte[] morceau(byte[] jpeg, int rang) {
        int de = rang * PhotoRules.CHUNK_BYTES;
        return Arrays.copyOfRange(jpeg, de, Math.min(jpeg.length, de + PhotoRules.CHUNK_BYTES));
    }

    /** Début, tous les morceaux dans l'ordre, fin. */
    static void envoyerTout(GameTestHelper helper, JoueurDeTest j, int envoi, byte[] jpeg, boolean selfie) {
        int s = session(helper, j);
        int total = PhotoUploads.totalFor(jpeg.length);
        j.envoyer(PhoneMediaUploadPacket.begin(s, envoi, jpeg.length, selfie));
        for (int i = 0; i < total; i++) {
            j.envoyer(PhoneMediaUploadPacket.chunk(s, envoi, i, total, morceau(jpeg, i)));
        }
        j.envoyer(PhoneMediaUploadPacket.end(s, envoi));
    }

    /** Les issues d'envoi parmi les états reçus (la galerie mise à jour arrive avec elles). */
    static List<PhoneMediaStatePacket> issues(List<PhoneMediaStatePacket> recus) {
        return recus.stream().filter(p -> p.kind() == PhoneMediaStatePacket.Kind.OUTCOME).toList();
    }

    static PhoneMediaStatePacket unique(GameTestHelper helper, List<PhoneMediaStatePacket> recus, String qui) {
        helper.assertTrue(recus.size() == 1, qui + " : un état attendu, vus " + recus);
        return recus.isEmpty() ? PhoneMediaStatePacket.outcome(0, Outcome.IO_ERROR, null) : recus.get(0);
    }

    private static PhotoStore.Engine moteur(GameTestHelper helper) {
        return PhotoStore.engine(helper.getLevel().getServer());
    }

    private static void rienEcrit(GameTestHelper helper, JoueurDeTest j, String cas) {
        // Les essais d'un lot tournent ensemble : on ne juge que ce qui touche à ce joueur.
        PhotoStore.Engine moteur = moteur(helper);
        helper.assertTrue(moteur.index().countBy(j.uuid()) == 0, cas + " : rien d'inscrit");
        helper.assertTrue(moteur.files().present().stream().noneMatch(id -> moteur.index().get(id)
                .map(e -> e.author().equals(j.uuid())).orElse(false)), cas + " : aucun fichier à son nom");
        helper.assertTrue(!PhotoActions.uploading(j.uuid()) && PhotoActions.uploadReservedBytes(j.uuid()) == 0,
                cas + " : aucune mémoire retenue");
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_photos_envoi
    // ---------------------------------------------------------------------------------------------

    /**
     * Un envoi complet en plusieurs morceaux : rangé au nom du joueur et du téléphone de sa session, relu identique ;
     * l'issue arrive quand l'écriture est publiée, sans aucun identifiant de titulaire.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unEnvoiCompletEnPlusieursMorceauxEstRangeEtRelu(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest j = porteur(helper, "EnvoiComplet");
        byte[] jpeg = image(1, 2 * PhotoRules.CHUNK_BYTES + 4_000);
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        AtomicReference<Optional<byte[]>> relu = new AtomicReference<>();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(jpeg.length > 2 * PhotoRules.CHUNK_BYTES && jpeg.length <= PhoneConfig.photoMaxBytes(),
                            "image d'essai sur trois morceaux : " + jpeg.length);
                    j.etatsMediaRecus();
                    envoyerTout(helper, j, 11, jpeg, true);
                })
                .thenWaitUntil(() -> {
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(!issues(recus).isEmpty(), "issue pas encore publiée");
                })
                .thenExecute(() -> {
                    PhoneMediaStatePacket issue = unique(helper, issues(recus), "issue de l'envoi");
                    helper.assertTrue(issue.kind() == PhoneMediaStatePacket.Kind.OUTCOME && issue.upload() == 11
                            && issue.outcome() == Outcome.STORED, "issue : " + issue);
                    PhotoIndex.Entry entree = moteur(helper).index().get(issue.photo()).orElse(null);
                    helper.assertTrue(entree != null && entree.author().equals(j.uuid()) && entree.selfie()
                            && entree.bytes() == jpeg.length
                            && PhoneItem.phoneId(j.joueur().getMainHandItem()).equals(Optional.of(entree.phoneId())),
                            "entrée à l'index : " + entree);
                    helper.assertTrue(!PhotoActions.uploading(j.uuid()), "envoi terminé, rien de retenu");
                    helper.assertTrue(recus.stream().anyMatch(p -> p.kind() == PhoneMediaStatePacket.Kind.GALLERY
                            && p.photos().size() == 1 && p.photos().get(0).id().equals(issue.photo())),
                            "la galerie à jour accompagne l'issue");
                    helper.assertTrue(!issue.toString().contains(issue.photo().toString())
                            && !issue.toString().contains(j.uuid().toString()), "descriptif sans identifiant");
                    PhotoStore.read(serveur, issue.photo(), relu::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(relu.get() != null, "lecture pas encore publiée"))
                .thenExecute(() -> helper.assertTrue(relu.get().isPresent() && Arrays.equals(relu.get().get(), jpeg),
                        "les octets relus sont ceux envoyés"))
                .thenSucceed();
    }

    /**
     * Un morceau hors ordre, un morceau trop court, un total menteur, une fin à laquelle manque un morceau et une image
     * qui n'est pas un JPEG : chacun est refusé et ne laisse ni fichier, ni entrée, ni mémoire retenue.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void desMorceauxHorsBornesSontRefusesSansRienEcrire(GameTestHelper helper) {
        JoueurDeTest j = porteur(helper, "EnvoiHorsBornes");
        byte[] jpeg = image(2, 2 * PhotoRules.CHUNK_BYTES + 500);
        int total = PhotoUploads.totalFor(jpeg.length);
        helper.startSequence()
                .thenExecute(() -> {
                    int s = session(helper, j);
                    j.etatsMediaRecus();
                    // 1. Un morceau hors ordre (le deuxième avant le premier).
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 1, jpeg.length, false));
                    j.envoyer(PhoneMediaUploadPacket.chunk(s, 1, 1, total, morceau(jpeg, 1)));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "hors ordre").outcome() == Outcome.INVALID,
                            "hors ordre : refusé");
                    j.envoyer(PhoneMediaUploadPacket.end(s, 1));
                    j.etatsMediaRecus();
                    rienEcrit(helper, j, "hors ordre");
                    // 2. Un morceau trop court au milieu.
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 2, jpeg.length, false));
                    j.envoyer(PhoneMediaUploadPacket.chunk(s, 2, 0, total, new byte[PhotoRules.CHUNK_BYTES - 1]));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "trop court").outcome() == Outcome.INVALID,
                            "trop court : refusé");
                    rienEcrit(helper, j, "trop court");
                    // 3. Un total menteur au début.
                    j.envoyer(new PhoneMediaUploadPacket(s, PhoneMediaUploadPacket.Part.BEGIN, 3, 0, total + 1,
                            jpeg.length, false, new byte[0]));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "total menteur").outcome() == Outcome.INVALID,
                            "total menteur : refusé");
                    rienEcrit(helper, j, "total menteur");
                    // 4. Une taille au-delà du plafond de photoMaxBytes.
                    int enorme = PhoneConfig.photoMaxBytes() + 1;
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 4, enorme, false));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "trop gros").outcome() == Outcome.INVALID,
                            "trop gros : refusé");
                    rienEcrit(helper, j, "trop gros");
                    // 5. La fin sans le dernier morceau.
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 5, jpeg.length, false));
                    for (int i = 0; i < total - 1; i++) {
                        j.envoyer(PhoneMediaUploadPacket.chunk(s, 5, i, total, morceau(jpeg, i)));
                    }
                    helper.assertTrue(j.etatsMediaRecus().isEmpty(), "les bons morceaux ne répondent rien");
                    j.envoyer(PhoneMediaUploadPacket.end(s, 5));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "fin incomplète").outcome() == Outcome.INVALID,
                            "fin incomplète : refusée");
                    rienEcrit(helper, j, "fin incomplète");
                    // 6. Tous les morceaux dans l'ordre, mais ce n'est pas un JPEG.
                    byte[] fausse = new byte[jpeg.length];
                    Arrays.fill(fausse, (byte) 7);
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 6, fausse.length, false));
                    for (int i = 0; i < total; i++) {
                        j.envoyer(PhoneMediaUploadPacket.chunk(s, 6, i, total, morceau(fausse, i)));
                    }
                    j.envoyer(PhoneMediaUploadPacket.end(s, 6));
                    helper.assertTrue(unique(helper, j.etatsMediaRecus(), "pas un JPEG").outcome() == Outcome.INVALID,
                            "pas un JPEG : refusé");
                    rienEcrit(helper, j, "pas un JPEG");
                })
                .thenSucceed();
    }

    /** Deux envois en même temps : le second est refusé, le premier va à son terme. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unSecondEnvoiEnMemeTempsEstRefuseLePremierAboutit(GameTestHelper helper) {
        JoueurDeTest j = porteur(helper, "EnvoiDouble");
        byte[] jpeg = image(3, PhotoRules.CHUNK_BYTES + 3_000);
        int total = PhotoUploads.totalFor(jpeg.length);
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    int s = session(helper, j);
                    j.etatsMediaRecus();
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 1, jpeg.length, false));
                    j.envoyer(PhoneMediaUploadPacket.chunk(s, 1, 0, total, morceau(jpeg, 0)));
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 2, jpeg.length, false));
                    PhoneMediaStatePacket refus = unique(helper, j.etatsMediaRecus(), "second début");
                    helper.assertTrue(refus.upload() == 2 && refus.outcome() == Outcome.INVALID, "second refusé : " + refus);
                    helper.assertTrue(PhotoActions.uploading(j.uuid()), "le premier reste");
                    j.envoyer(PhoneMediaUploadPacket.chunk(s, 1, 1, total, morceau(jpeg, 1)));
                    j.envoyer(PhoneMediaUploadPacket.end(s, 1));
                })
                .thenWaitUntil(() -> {
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(!issues(recus).isEmpty(), "issue pas encore publiée");
                })
                .thenExecute(() -> helper.assertTrue(issues(recus).size() == 1 && issues(recus).get(0).upload() == 1
                        && issues(recus).get(0).outcome() == Outcome.STORED, "le premier a abouti : " + recus))
                .thenSucceed();
    }

    /** Un joueur qui part, ou qui change de dimension, au milieu d'un envoi : la mémoire est rendue, rien n'est écrit. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unJoueurPartiOuChangeDeDimensionRendLaMemoire(GameTestHelper helper) {
        JoueurDeTest parti = porteur(helper, "EnvoiParti");
        JoueurDeTest voyageur = porteur(helper, "EnvoiVoyageur");
        byte[] jpeg = image(4, 2 * PhotoRules.CHUNK_BYTES + 100);
        int total = PhotoUploads.totalFor(jpeg.length);
        helper.startSequence()
                .thenExecute(() -> {
                    for (JoueurDeTest j : List.of(parti, voyageur)) {
                        int s = session(helper, j);
                        j.envoyer(PhoneMediaUploadPacket.begin(s, 1, jpeg.length, false));
                        j.envoyer(PhoneMediaUploadPacket.chunk(s, 1, 0, total, morceau(jpeg, 0)));
                    }
                    helper.assertTrue(PhotoActions.uploading(parti.uuid()) && PhotoActions.uploading(voyageur.uuid())
                            && PhotoActions.uploadReservedBytes(parti.uuid()) > 0, "deux envois en cours");
                    parti.quitter();
                    helper.assertTrue(!PhotoActions.uploading(parti.uuid()) && PhotoActions.uploading(voyageur.uuid()),
                            "le départ jette son envoi, pas celui d'un autre");
                    MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(voyageur.joueur(),
                            net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
                    helper.assertTrue(!PhotoActions.uploading(voyageur.uuid())
                            && PhotoActions.uploadReservedBytes(voyageur.uuid()) == 0,
                            "le changement de dimension jette le sien");
                    rienEcrit(helper, parti, "joueur parti");
                    rienEcrit(helper, voyageur, "voyageur");
                })
                .thenSucceed();
    }

    /**
     * Un envoi dont plus rien n'arrive est jeté au bout de 30 s (600 tics) et son joueur prévenu. La borne exacte et le
     * compte remis à zéro par un morceau sont prouvés en JUnit ({@code PhotoUploadsTest}) ; ici, le crochet du tic.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 900)
    public static void unEnvoiAbandonneEstJeteAuBoutDeTrenteSecondes(GameTestHelper helper) {
        JoueurDeTest j = porteur(helper, "EnvoiAbandon");
        byte[] jpeg = image(5, PhotoRules.CHUNK_BYTES + 100);
        int total = PhotoUploads.totalFor(jpeg.length);
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    int s = session(helper, j);
                    j.etatsMediaRecus();
                    j.envoyer(PhoneMediaUploadPacket.begin(s, 9, jpeg.length, false));
                    j.envoyer(PhoneMediaUploadPacket.chunk(s, 9, 0, total, morceau(jpeg, 0)));
                    helper.assertTrue(PhotoActions.uploading(j.uuid()), "envoi ouvert");
                })
                .thenIdle(550)
                .thenExecute(() -> helper.assertTrue(PhotoActions.uploading(j.uuid())
                        && j.etatsMediaRecus().isEmpty(), "550 tics après le dernier morceau, il tient encore"))
                .thenIdle(60)
                .thenExecute(() -> {
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(!PhotoActions.uploading(j.uuid()), "abandonné après 30 s sans morceau");
                    PhoneMediaStatePacket prevenu = unique(helper, recus, "abandon");
                    helper.assertTrue(prevenu.upload() == 9 && prevenu.outcome() == Outcome.INVALID,
                            "le joueur est prévenu : " + prevenu);
                    rienEcrit(helper, j, "abandon");
                })
                .thenSucceed();
    }

    /**
     * Téléphone verrouillé, téléphone qui a quitté la main, numéro de session d'un autre joueur, faux joueur : le geste
     * ne mène à rien (aucune réponse, rien d'écrit, rien retenu).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unTelephoneVerrouilleOuDUnAutreOuUnFauxJoueurSontRefuses(GameTestHelper helper) {
        JoueurDeTest verrouille = porteur(helper, "EnvoiVerrou");
        JoueurDeTest absent = porteur(helper, "EnvoiPileAbsente");
        JoueurDeTest voleur = porteur(helper, "EnvoiVoleur");
        JoueurDeTest victime = porteur(helper, "EnvoiVictime");
        byte[] jpeg = image(6, PhotoRules.CHUNK_BYTES + 100);
        helper.startSequence()
                .thenExecute(() -> {
                    // Un téléphone verrouillé : écran fermé puis rouvert (le code est posé, l'écran est verrouillé).
                    AppelPaquetsGameTests.ecran(helper, verrouille, PhoneActionPacket.Action.CLOSE, "");
                    AppelPaquetsGameTests.ouvrir(helper, verrouille);
                    verrouille.etatsMediaRecus();
                    envoyerTout(helper, verrouille, 1, jpeg, false);
                    helper.assertTrue(verrouille.etatsMediaRecus().isEmpty(), "verrouillé : aucune réponse");
                    rienEcrit(helper, verrouille, "verrouillé");
                    // Le téléphone a quitté la main de la session.
                    int s = session(helper, absent);
                    absent.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    absent.etatsMediaRecus();
                    absent.envoyer(PhoneMediaUploadPacket.begin(s, 1, jpeg.length, false));
                    helper.assertTrue(absent.etatsMediaRecus().isEmpty(), "pile absente : aucune réponse");
                    rienEcrit(helper, absent, "pile absente");
                    // Le numéro de session d'un autre joueur.
                    int celleDeLaVictime = session(helper, victime);
                    voleur.etatsMediaRecus();
                    voleur.envoyer(PhoneMediaUploadPacket.begin(celleDeLaVictime, 1, jpeg.length, false));
                    helper.assertTrue(voleur.etatsMediaRecus().isEmpty() && !PhotoActions.uploading(voleur.uuid())
                            && !PhotoActions.uploading(victime.uuid()),
                            "numéro d'un autre : aucune réponse, rien d'ouvert");
                    // Un faux joueur au nom d'un joueur qui a une session.
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                            new GameProfile(victime.uuid(), "EnvoiFauxVictime"));
                    PhotoActions.act(faux, PhoneMediaUploadPacket.begin(celleDeLaVictime, 1, jpeg.length, false));
                    helper.assertTrue(!PhotoActions.uploading(victime.uuid()), "faux joueur : rien d'ouvert");
                    rienEcrit(helper, victime, "faux joueur");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_photos_envoi_quota (quota d'un joueur abaissé à 2)
    // ---------------------------------------------------------------------------------------------

    /**
     * Quota atteint : le début de l'envoi est refusé tout de suite (« Mémoire pleine »), rien n'est réservé. Quota qui se
     * remplit pendant l'envoi (deux appareils) : la fin est refusée, rien n'est écrit.
     */
    @GameTest(template = "test/plancher", batch = LOT_QUOTA, timeoutTicks = 400)
    public static void leQuotaSeJugeAuDebutEtSeRejugeALaFin(GameTestHelper helper) {
        JoueurDeTest plein = porteur(helper, "EnvoiPlein");
        JoueurDeTest course = porteur(helper, "EnvoiCourse");
        byte[] jpeg = image(7, PhotoRules.CHUNK_BYTES + 100);
        int total = PhotoUploads.totalFor(jpeg.length);
        helper.startSequence()
                .thenExecute(() -> {
                    PhotoStore.Engine moteur = moteur(helper);
                    // Plein : deux photos rangées au quota de 2.
                    for (int i = 0; i < 2; i++) {
                        helper.assertTrue(PhotoStore.store(plein.joueur(), UUID.randomUUID(), jpeg, false)
                                .outcome() == Outcome.STORED, "photo " + i);
                    }
                    plein.etatsMediaRecus();
                    plein.envoyer(PhoneMediaUploadPacket.begin(session(helper, plein), 1, jpeg.length, false));
                    PhoneMediaStatePacket refus = unique(helper, plein.etatsMediaRecus(), "quota plein");
                    helper.assertTrue(refus.outcome() == Outcome.PLAYER_FULL && refus.upload() == 1,
                            "quota plein dès le début : " + refus);
                    helper.assertTrue(!PhotoActions.uploading(plein.uuid()), "rien réservé au refus");
                    // Course : une place, l'envoi s'ouvre ; l'autre appareil la prend ; la fin est refusée.
                    helper.assertTrue(PhotoStore.store(course.joueur(), UUID.randomUUID(), jpeg, false)
                            .outcome() == Outcome.STORED, "première photo");
                    int s = session(helper, course);
                    course.etatsMediaRecus();
                    course.envoyer(PhoneMediaUploadPacket.begin(s, 2, jpeg.length, false));
                    course.envoyer(PhoneMediaUploadPacket.chunk(s, 2, 0, total, morceau(jpeg, 0)));
                    helper.assertTrue(PhotoActions.uploading(course.uuid()), "envoi ouvert : il restait une place");
                    helper.assertTrue(PhotoStore.store(course.joueur(), UUID.randomUUID(), jpeg, false)
                            .outcome() == Outcome.STORED, "l'autre appareil prend la dernière place");
                    int avant = moteur.index().countBy(course.uuid());
                    course.envoyer(PhoneMediaUploadPacket.chunk(s, 2, 1, total, morceau(jpeg, 1)));
                    course.envoyer(PhoneMediaUploadPacket.end(s, 2));
                    PhoneMediaStatePacket fin = unique(helper, course.etatsMediaRecus(), "course");
                    helper.assertTrue(fin.outcome() == Outcome.PLAYER_FULL && fin.upload() == 2,
                            "quota rejugé à la fin : " + fin);
                    helper.assertTrue(moteur.index().countBy(course.uuid()) == avant && avant == 2,
                            "rien d'inscrit à la fin refusée : " + moteur.index().countBy(course.uuid()));
                    helper.assertTrue(!PhotoActions.uploading(course.uuid()), "rien retenu");
                })
                .thenSucceed();
    }

    /** Le plein du serveur se juge de la même façon (essai avec le téléphone d'un autre joueur sous le même plafond). */
    @GameTest(template = "test/plancher", batch = LOT_QUOTA, timeoutTicks = 300)
    public static void lEnvoiNEstPasRefuseAuxAutresQuandUnJoueurEstPlein(GameTestHelper helper) {
        JoueurDeTest plein = porteur(helper, "EnvoiPleinSeul");
        JoueurDeTest libre = porteur(helper, "EnvoiLibre");
        byte[] jpeg = image(8, PhotoRules.CHUNK_BYTES + 100);
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 2; i++) {
                        PhotoStore.store(plein.joueur(), UUID.randomUUID(), jpeg, false);
                    }
                    libre.etatsMediaRecus();
                    envoyerTout(helper, libre, 1, jpeg, false);
                })
                .thenWaitUntil(() -> {
                    recus.addAll(libre.etatsMediaRecus());
                    helper.assertTrue(!issues(recus).isEmpty(), "issue pas encore publiée");
                })
                .thenExecute(() -> helper.assertTrue(issues(recus).size() == 1
                        && issues(recus).get(0).outcome() == Outcome.STORED, "le quota est par joueur : " + recus))
                .thenSucceed();
    }
}
