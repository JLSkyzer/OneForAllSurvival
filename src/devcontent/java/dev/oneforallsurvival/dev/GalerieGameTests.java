package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket.Kind;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoActions;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.client.PhotoDownload;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La galerie et la lecture des photos (lot T4, tâche 4), jouées par le gestionnaire de paquets : la liste après un envoi,
 * la lecture d'une photo de sa galerie par morceaux (une image à la fois, quatre morceaux au plus par tic), la lecture refusée d'une
 * photo d'un autre (même réponse qu'une photo inconnue), la suppression puis le balayage (fichier parti, quota libéré),
 * deux copies d'un téléphone qui partagent la galerie, le retrait par l'équipe qui pousse l'oubli aux clients qui la
 * tiennent, la galerie pleine, l'effacement du téléphone, et {@code /phone photos voir} qui envoie l'image à l'équipe.
 * Chaque essai a ses joueurs sous des noms qui lui sont propres (les essais d'un lot tournent ensemble). Dans les
 * séquences, aucune exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class GalerieGameTests {

    static final String LOT = "telephone_photos_galerie";

    private GalerieGameTests() {}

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

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static PhotoStore.Engine moteur(GameTestHelper helper) {
        return PhotoStore.engine(helper.getLevel().getServer());
    }

    private static UUID telephone(GameTestHelper helper, JoueurDeTest j) {
        Optional<PhoneSession> s = PhoneService.session(j.uuid());
        helper.assertTrue(s.isPresent(), "session ouverte attendue");
        return s.map(PhoneSession::phoneId).orElse(new UUID(0L, 0L));
    }

    /** Range une photo au nom de {@code j} ; avec {@code enGalerie}, la galerie de son téléphone la cite. */
    private static UUID deposer(GameTestHelper helper, JoueurDeTest j, byte[] jpeg, boolean enGalerie) {
        UUID phone = telephone(helper, j);
        PhotoStore.Stored s = PhotoStore.store(j.joueur(), phone, jpeg, false);
        helper.assertTrue(s.outcome() == Outcome.STORED && s.id() != null, "dépôt : " + s.outcome());
        if (s.id() == null) {
            return new UUID(0L, 0L);
        }
        if (enGalerie) {
            PhotoIndex.Entry e = moteur(helper).index().get(s.id()).orElse(null);
            helper.assertTrue(e != null, "entrée à l'index");
            if (e != null) {
                PhoneGallery.get(helper.getLevel().getServer()).add(phone, new PhotoRef(e.id(), e.atMillis(),
                        e.selfie()));
            }
        }
        return s.id();
    }

    private static boolean ecrite(GameTestHelper helper, UUID id) {
        return Files.exists(moteur(helper).files().directory().resolve(id + ".jpg"));
    }

    /** Ce que les paquets de morceaux d'une photo disent, remis bout à bout comme le client le fait ; nul si incomplet. */
    private static byte[] reassembler(List<PhoneMediaStatePacket> recus, UUID photo) {
        PhotoDownload download = new PhotoDownload();
        for (PhoneMediaStatePacket p : recus) {
            if (p.kind() == Kind.PART && p.photo().equals(photo)
                    && download.accept(p.index(), p.total(), p.data()) == PhotoDownload.Result.BAD) {
                return null;
            }
        }
        return download.image();
    }

    private static List<PhoneMediaStatePacket> genre(List<PhoneMediaStatePacket> recus, Kind kind) {
        return recus.stream().filter(p -> p.kind() == kind).toList();
    }

    private static PhoneMediaStatePacket derniereGalerie(GameTestHelper helper, List<PhoneMediaStatePacket> recus,
            String qui) {
        List<PhoneMediaStatePacket> galeries = genre(recus, Kind.GALLERY);
        helper.assertTrue(!galeries.isEmpty(), qui + " : une galerie attendue, vus " + recus);
        return galeries.isEmpty() ? PhoneMediaStatePacket.gallery(List.of()) : galeries.get(galeries.size() - 1);
    }

    private static List<UUID> ids(PhoneMediaStatePacket galerie) {
        return galerie.photos().stream().map(PhotoRef::id).toList();
    }

    // ---------------------------------------------------------------------------------------------
    // Les essais
    // ---------------------------------------------------------------------------------------------

    /**
     * Après un envoi complet, la galerie du téléphone cite la photo (l'état arrive avec l'issue) ; le geste {@code LIST}
     * la redonne ; {@code FETCH} la sert en neuf morceaux d'au plus 30 000 octets, au plus {@code CHUNKS_PER_TICK} par tic (tâche 12),
     * remis bout à bout à l'identique.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void uneListeApresEnvoiEtLaLectureParMorceauxDUnePhotoDeSaGalerie(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "GalLecture");
        byte[] jpeg = PhotoEnvoiGameTests.image(1, 8 * PhotoRules.CHUNK_BYTES + 4_000);
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        UUID[] id = new UUID[1];
        int[] parTic = new int[1];
        helper.startSequence()
                .thenExecute(() -> {
                    j.etatsMediaRecus();
                    PhotoEnvoiGameTests.envoyerTout(helper, j, 5, jpeg, false);
                })
                .thenWaitUntil(() -> {
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(genre(recus, Kind.OUTCOME).size() == 1, "issue pas encore publiée");
                })
                .thenExecute(() -> {
                    PhoneMediaStatePacket issue = genre(recus, Kind.OUTCOME).get(0);
                    helper.assertTrue(issue.outcome() == Outcome.STORED, "issue : " + issue);
                    id[0] = issue.photo();
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "après l'envoi")).equals(List.of(id[0])),
                            "la galerie cite la photo envoyée");
                    helper.assertTrue(moteur(helper).index().get(id[0]).isPresent(), "la photo est à l'index");
                    recus.clear();
                    j.envoyer(PhoneMediaUploadPacket.list(PhotoEnvoiGameTests.session(helper, j)));
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "LIST")).equals(List.of(id[0])),
                            "LIST redonne la galerie");
                    recus.clear();
                    helper.assertTrue(ecrite(helper, id[0]), "le fichier est écrit");
                    j.envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, j), id[0]));
                    helper.assertTrue(j.etatsMediaRecus().isEmpty(), "rien ne part sur le fil du serveur même tic");
                })
                .thenWaitUntil(() -> {
                    List<PhoneMediaStatePacket> nouveaux = j.etatsMediaRecus();
                    parTic[0] = Math.max(parTic[0], genre(nouveaux, Kind.PART).size());
                    recus.addAll(nouveaux);
                    helper.assertTrue(genre(recus, Kind.PART).size() == 9, "morceaux reçus : "
                            + genre(recus, Kind.PART).size());
                })
                .thenExecute(() -> {
                    helper.assertTrue(parTic[0] >= 2 && parTic[0] <= dev.oneforallsurvival.phone.photo.PhotoActions.CHUNKS_PER_TICK,
                            "plusieurs morceaux par tic, quatre au plus : " + parTic[0]);
                    List<PhoneMediaStatePacket> parts = genre(recus, Kind.PART);
                    helper.assertTrue(parts.stream().allMatch(p -> p.data().length <= PhotoRules.CHUNK_BYTES
                            && p.total() == 9), "morceaux bornés, neuf en tout");
                    byte[] image = reassembler(recus, id[0]);
                    helper.assertTrue(image != null && java.util.Arrays.equals(image, jpeg),
                            "l'image reçue est celle envoyée");
                    helper.assertTrue(genre(recus, Kind.MISSING).isEmpty(), "rien d'introuvable");
                })
                .thenSucceed();
    }

    /**
     * Un joueur qui ne connaît que l'identifiant d'une photo (copié) reçoit exactement la réponse d'une photo inconnue :
     * « introuvable », rien d'autre, aucun morceau.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void laLectureDUnePhotoDUnAutreRepondCommeUneInconnue(GameTestHelper helper) {
        JoueurDeTest proprietaire = PhotoEnvoiGameTests.porteur(helper, "GalProprio");
        JoueurDeTest curieux = PhotoEnvoiGameTests.porteur(helper, "GalCurieux");
        byte[] jpeg = PhotoEnvoiGameTests.image(2, PhotoRules.CHUNK_BYTES + 500);
        UUID[] id = new UUID[1];
        UUID inconnue = UUID.randomUUID();
        List<PhoneMediaStatePacket> chezLeCurieux = new ArrayList<>();
        List<PhoneMediaStatePacket> chezLeProprio = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(helper, proprietaire, jpeg, true))
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, id[0]), "photo pas écrite"))
                .thenExecute(() -> {
                    curieux.etatsMediaRecus();
                    proprietaire.etatsMediaRecus();
                    int s = PhotoEnvoiGameTests.session(helper, curieux);
                    curieux.envoyer(PhoneMediaUploadPacket.fetch(s, id[0]));
                    curieux.envoyer(PhoneMediaUploadPacket.fetch(s, inconnue));
                    // Il tente aussi de l'enregistrer et de la retirer de sa galerie : même silence.
                    AppelPaquetsGameTests.oublierFrein(helper, curieux.uuid());
                    curieux.envoyer(PhoneMediaUploadPacket.save(s, id[0]));
                    chezLeCurieux.addAll(curieux.etatsMediaRecus());
                    // Le propriétaire, lui, la lit.
                    proprietaire.envoyer(PhoneMediaUploadPacket.fetch(
                            PhotoEnvoiGameTests.session(helper, proprietaire), id[0]));
                })
                .thenWaitUntil(() -> {
                    chezLeProprio.addAll(proprietaire.etatsMediaRecus());
                    helper.assertTrue(genre(chezLeProprio, Kind.PART).size() == 2, "le propriétaire reçoit ses morceaux");
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    chezLeCurieux.addAll(curieux.etatsMediaRecus());
                    List<PhoneMediaStatePacket> manquants = genre(chezLeCurieux, Kind.MISSING);
                    helper.assertTrue(manquants.size() == 3 && chezLeCurieux.size() == 3, "trois « introuvable » : "
                            + chezLeCurieux);
                    PhoneMediaStatePacket volee = manquants.get(0);
                    PhoneMediaStatePacket neuve = manquants.get(1);
                    helper.assertTrue(volee.photo().equals(id[0]) && neuve.photo().equals(inconnue),
                            "chaque réponse reprend l'identifiant demandé");
                    // Même réponse, au champ près : seule l'identifiant demandé change.
                    helper.assertTrue(volee.toString().equals(neuve.toString()) && volee.kind() == neuve.kind()
                            && volee.data().length == neuve.data().length && volee.photos().equals(neuve.photos()),
                            "une photo d'un autre et une inconnue ne se distinguent pas");
                    helper.assertTrue(genre(chezLeCurieux, Kind.PART).isEmpty(), "aucun octet d'image");
                    helper.assertTrue(PhotoActions.servingQueued(curieux.uuid()) == 0, "rien en file");
                    helper.assertTrue(!PhoneGallery.get(helper.getLevel().getServer()).contains(
                            telephone(helper, curieux), id[0]), "« Enregistrer » d'une photo qu'on ne voit pas : refusé");
                })
                .thenSucceed();
    }

    /**
     * Retirer une photo de sa galerie la laisse à qui la cite encore ; sans citation, le balayage supprime le fichier,
     * l'entrée et libère le quota de l'auteur.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void supprimerDeLaGaleriePuisBalayerLibereLeFichierEtLeQuota(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "GalBalai");
        byte[] jpeg = PhotoEnvoiGameTests.image(3, PhotoRules.CHUNK_BYTES + 100);
        UUID[] id = new UUID[1];
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        AtomicInteger balayees = new AtomicInteger(Integer.MIN_VALUE);
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(helper, j, jpeg, true))
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, id[0]), "photo pas écrite"))
                .thenExecute(() -> {
                    PhotoStore.Engine moteur = moteur(helper);
                    // Une photo d'il y a une heure : passé le délai de grâce du balayage.
                    PhotoIndex.Entry e = moteur.index().get(id[0]).orElseThrow();
                    moteur.index().remove(id[0]);
                    moteur.index().add(new PhotoIndex.Entry(e.id(), e.author(), e.authorName(), e.phoneId(),
                            e.atMillis() - 3_600_000L, e.bytes(), e.selfie(), null));
                    helper.assertTrue(moteur.index().countBy(j.uuid()) == 1, "une photo au quota");
                    // Une photo qu'on ne cite pas dans sa galerie ne se supprime pas.
                    j.etatsMediaRecus();
                    int s = PhotoEnvoiGameTests.session(helper, j);
                    AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
                    j.envoyer(PhoneMediaUploadPacket.delete(s, UUID.randomUUID()));
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "retrait d'une inconnue")).equals(List.of(id[0])),
                            "la galerie ne change pas");
                })
                .thenExecute(() -> {
                    // Tant qu'une galerie la cite, le balayage la garde.
                    PhotoStore.sweep(serveur, balayees::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees.get() != Integer.MIN_VALUE, "balayage pas fini"))
                .thenExecute(() -> {
                    helper.assertTrue(moteur(helper).index().get(id[0]).isPresent() && ecrite(helper, id[0]),
                            "citée par la galerie : gardée");
                    // Le geste DELETE par paquet (frein du téléphone oublié : le geste précédent est du même tic).
                    AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
                    recus.clear();
                    j.etatsMediaRecus();
                    j.envoyer(PhoneMediaUploadPacket.delete(PhotoEnvoiGameTests.session(helper, j), id[0]));
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "DELETE")).isEmpty(), "la galerie est vide");
                    balayees.set(Integer.MIN_VALUE);
                    PhotoStore.sweep(serveur, balayees::set);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees.get() != Integer.MIN_VALUE, "balayage pas fini"))
                .thenWaitUntil(() -> helper.assertTrue(!ecrite(helper, id[0]), "fichier pas encore supprimé"))
                .thenExecute(() -> {
                    helper.assertTrue(balayees.get() >= 1, "au moins cette orpheline balayée : " + balayees.get());
                    helper.assertTrue(moteur(helper).index().get(id[0]).isEmpty(), "entrée oubliée");
                    helper.assertTrue(moteur(helper).index().countBy(j.uuid()) == 0, "quota de l'auteur libéré");
                })
                .thenSucceed();
    }

    /** Deux copies d'un même téléphone (même identifiant) partagent la galerie : la photo de l'une se lit par l'autre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void deuxCopiesDUnTelephoneSontUneSeuleGalerie(GameTestHelper helper) {
        JoueurDeTest a = PhotoEnvoiGameTests.porteur(helper, "GalCopieA");
        JoueurDeTest b = PhotoStockageGameTests.joueur(helper, "GalCopieB");
        byte[] jpeg = PhotoEnvoiGameTests.image(4, PhotoRules.CHUNK_BYTES + 100);
        UUID[] id = new UUID[1];
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    id[0] = deposer(helper, a, jpeg, true);
                    ItemStack copie = a.joueur().getMainHandItem().copy();
                    helper.assertTrue(PhoneItem.phoneId(copie).equals(PhoneItem.phoneId(a.joueur().getMainHandItem()))
                            && PhoneItem.phoneId(copie).isPresent(), "la copie porte le même identifiant");
                    b.joueur().setItemInHand(InteractionHand.MAIN_HAND, copie);
                    AppelPaquetsGameTests.ouvrir(helper, b);
                    AppelPaquetsGameTests.ecran(helper, b, PhoneActionPacket.Action.UNLOCK, AppelPaquetsGameTests.CODE);
                    b.etatsMediaRecus();
                    b.envoyer(PhoneMediaUploadPacket.list(PhotoEnvoiGameTests.session(helper, b)));
                    recus.addAll(b.etatsMediaRecus());
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "copie B")).equals(List.of(id[0])),
                            "la copie voit la photo de l'autre");
                    recus.clear();
                })
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, id[0]), "photo pas écrite"))
                .thenExecute(() -> b.envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, b), id[0])))
                .thenWaitUntil(() -> {
                    recus.addAll(b.etatsMediaRecus());
                    helper.assertTrue(genre(recus, Kind.PART).size() == 2, "morceaux pas encore reçus");
                })
                .thenExecute(() -> {
                    byte[] image = reassembler(recus, id[0]);
                    helper.assertTrue(image != null && java.util.Arrays.equals(image, jpeg), "la copie lit l'image");
                    helper.assertTrue(PhoneGallery.get(helper.getLevel().getServer()).phones() >= 1
                            && PhoneGallery.get(helper.getLevel().getServer()).count(telephone(helper, a)) == 1
                            && telephone(helper, a).equals(telephone(helper, b)), "une seule galerie pour les deux");
                })
                .thenSucceed();
    }

    /**
     * Le retrait par l'équipe pousse {@code REMOVED} et la galerie à jour aux clients qui tiennent la photo (reçue en
     * entier, ou dans leur galerie ouverte), pas aux autres ; plus rien ne se lit, le quota est libéré et la galerie
     * relue après une écriture sur fichier ne l'a plus.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leRetraitParLEquipePousseLOubliEtRetireLaPhotoDePartout(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest a = PhotoEnvoiGameTests.porteur(helper, "GalRetraitA");
        JoueurDeTest etranger = PhotoEnvoiGameTests.porteur(helper, "GalRetraitB");
        byte[] jpeg = PhotoEnvoiGameTests.image(5, PhotoRules.CHUNK_BYTES + 100);
        UUID[] id = new UUID[1];
        UUID equipe = UUID.nameUUIDFromBytes("GalEquipe".getBytes());
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(helper, a, jpeg, true))
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, id[0]), "photo pas écrite"))
                .thenExecute(() -> {
                    a.etatsMediaRecus();
                    a.envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, a), id[0]));
                })
                .thenWaitUntil(() -> {
                    recus.addAll(a.etatsMediaRecus());
                    helper.assertTrue(genre(recus, Kind.PART).size() == 2, "morceaux pas encore reçus");
                })
                .thenExecute(() -> {
                    recus.clear();
                    etranger.etatsMediaRecus();
                    helper.assertTrue(moteur(helper).index().countBy(a.uuid()) == 1, "une photo au quota");
                    helper.assertTrue(PhotoStore.remove(serveur, id[0], equipe).isPresent(), "retrait accepté");
                    recus.addAll(a.etatsMediaRecus());
                    List<PhoneMediaStatePacket> retraits = genre(recus, Kind.REMOVED);
                    helper.assertTrue(retraits.size() == 1 && retraits.get(0).photo().equals(id[0]),
                            "A est prévenu : " + recus);
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "après retrait")).isEmpty(),
                            "sa galerie est à jour");
                    helper.assertTrue(etranger.etatsMediaRecus().isEmpty(), "un autre client ne reçoit rien");
                    helper.assertTrue(moteur(helper).index().countBy(a.uuid()) == 0, "quota libéré");
                    // Plus rien ne se lit.
                    a.envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, a), id[0]));
                    List<PhoneMediaStatePacket> apres = a.etatsMediaRecus();
                    helper.assertTrue(apres.size() == 1 && apres.get(0).kind() == Kind.MISSING,
                            "une retirée est introuvable : " + apres);
                    // Relance : la galerie et l'index relus ne la gardent pas.
                    CompoundTag galerie = PhoneGallery.get(serveur).save(new CompoundTag());
                    CompoundTag index = moteur(helper).index().save(new CompoundTag());
                    helper.assertTrue(!PhoneGallery.load(galerie).referenced().contains(id[0]),
                            "la galerie relue ne la cite plus");
                    PhotoIndex relu = PhotoIndex.load(index);
                    helper.assertTrue(relu.get(id[0]).filter(en -> !en.live()).isPresent() && relu.countBy(a.uuid()) == 0,
                            "l'index relu la dit retirée");
                })
                .thenSucceed();
    }

    /** Une galerie pleine refuse l'envoi dès le début, sans rien réserver. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void uneGaleriePleineRefuseLEnvoiAvantTout(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "GalPleine");
        byte[] jpeg = PhotoEnvoiGameTests.image(6, PhotoRules.CHUNK_BYTES + 100);
        helper.startSequence()
                .thenExecute(() -> {
                    PhoneGallery galeries = PhoneGallery.get(helper.getLevel().getServer());
                    UUID phone = telephone(helper, j);
                    for (int i = 0; i < PhoneConfig.galleryMax(); i++) {
                        galeries.add(phone, new PhotoRef(UUID.randomUUID(), i, false));
                    }
                    j.etatsMediaRecus();
                    j.envoyer(PhoneMediaUploadPacket.begin(PhotoEnvoiGameTests.session(helper, j), 1, jpeg.length, false));
                    PhoneMediaStatePacket refus = PhotoEnvoiGameTests.unique(helper, j.etatsMediaRecus(), "galerie pleine");
                    helper.assertTrue(refus.kind() == Kind.OUTCOME && refus.outcome() == Outcome.PLAYER_FULL,
                            "galerie pleine : " + refus);
                    helper.assertTrue(!PhotoActions.uploading(j.uuid()), "rien réservé au refus");
                    helper.assertTrue(moteur(helper).index().countBy(j.uuid()) == 0, "rien rangé");
                })
                .thenSucceed();
    }

    /**
     * « Enregistrer » une photo déjà dans sa galerie ne la double pas ; effacer le téléphone vide sa galerie, qui ne cite
     * plus la photo.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void enregistrerSansDoublonEtEffacerLeTelephoneVideLaGalerie(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "GalEfface");
        byte[] jpeg = PhotoEnvoiGameTests.image(7, PhotoRules.CHUNK_BYTES + 100);
        UUID[] id = new UUID[1];
        UUID[] phone = new UUID[1];
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    id[0] = deposer(helper, j, jpeg, true);
                    phone[0] = telephone(helper, j);
                    j.etatsMediaRecus();
                    AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
                    j.envoyer(PhoneMediaUploadPacket.save(PhotoEnvoiGameTests.session(helper, j), id[0]));
                    recus.addAll(j.etatsMediaRecus());
                    helper.assertTrue(ids(derniereGalerie(helper, recus, "SAVE")).equals(List.of(id[0]))
                            && PhoneGallery.get(serveur).count(phone[0]) == 1, "pas de doublon");
                    // Effacer le téléphone : le code est demandé, l'effacement vide la galerie.
                    AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
                    j.envoyer(new PhoneActionPacket(PhotoEnvoiGameTests.session(helper, j),
                            PhoneActionPacket.Action.ERASE, AppelPaquetsGameTests.CODE, "", false));
                    helper.assertTrue(PhoneService.session(j.uuid()).isEmpty(), "écran fermé par l'effacement");
                    helper.assertTrue(PhoneGallery.get(serveur).count(phone[0]) == 0
                            && !PhoneGallery.get(serveur).referenced().contains(id[0]),
                            "la galerie de ce téléphone est vide, la photo n'y est plus citée");
                })
                .thenSucceed();
    }

    /** Une source de commande qui garde ce qu'on lui dit. */
    private record Ecoute(List<Component> messages) implements CommandSource {
        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message);
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }

    /**
     * {@code /phone photos voir <id>} envoie l'image au membre de l'équipe qui tape la commande, sans galerie ; un joueur
     * sans droit n'obtient ni la fiche ni l'image ; une photo retirée n'est pas envoyée.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void voirParLEquipeEnvoieLImageSansGalerieEtRefuseAuxAutres(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest auteur = PhotoEnvoiGameTests.porteur(helper, "GalVoirAuteur");
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "GalVoirChef");
        JoueurDeTest simple = PhotoStockageGameTests.joueur(helper, "GalVoirSimple");
        byte[] jpeg = PhotoEnvoiGameTests.image(8, 2 * PhotoRules.CHUNK_BYTES + 100);
        UUID[] id = new UUID[1];
        List<Component> sortie = new ArrayList<>();
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> id[0] = deposer(helper, auteur, jpeg, false))
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, id[0]), "photo pas écrite"))
                .thenExecute(() -> {
                    chef.etatsMediaRecus();
                    simple.etatsMediaRecus();
                    CommandSourceStack sansDroit = simple.joueur().createCommandSourceStack()
                            .withSource(new Ecoute(sortie)).withPermission(0);
                    helper.assertTrue(serveur.getCommands().performPrefixedCommand(sansDroit,
                            "phone photos voir " + id[0]) == 0, "niveau 0 : refusé");
                    CommandSourceStack equipe = chef.joueur().createCommandSourceStack().withSource(new Ecoute(sortie))
                            .withPermission(2);
                    int r = serveur.getCommands().performPrefixedCommand(equipe, "phone photos voir " + id[0]);
                    helper.assertTrue(r == 1, "niveau 2 : accepté (" + r + ")");
                })
                .thenWaitUntil(() -> {
                    recus.addAll(chef.etatsMediaRecus());
                    helper.assertTrue(genre(recus, Kind.PART).size() == 3, "morceaux pas encore reçus");
                })
                .thenExecute(() -> {
                    byte[] image = reassembler(recus, id[0]);
                    helper.assertTrue(image != null && java.util.Arrays.equals(image, jpeg),
                            "l'équipe reçoit l'image envoyée");
                    helper.assertTrue(simple.etatsMediaRecus().isEmpty(), "le joueur sans droit ne reçoit rien");
                    // Une retirée : la fiche dit « retirée », aucune image.
                    PhotoStore.remove(serveur, id[0], chef.uuid());
                    chef.etatsMediaRecus();
                    CommandSourceStack equipe = chef.joueur().createCommandSourceStack().withSource(new Ecoute(sortie))
                            .withPermission(2);
                    serveur.getCommands().performPrefixedCommand(equipe, "phone photos voir " + id[0]);
                    helper.assertTrue(genre(chef.etatsMediaRecus(), Kind.PART).isEmpty(), "une retirée ne s'envoie pas");
                })
                .thenSucceed();
    }
}
