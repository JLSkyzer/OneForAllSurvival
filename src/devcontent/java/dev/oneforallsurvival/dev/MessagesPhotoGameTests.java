package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.message.Message;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.message.MessageService.Outcome;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Kind;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import dev.oneforallsurvival.phone.photo.PhotoActions;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.client.PhotoDownload;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le partage d'une photo dans Messages (lot T4, tâche 7), joué par le gestionnaire de paquets sur deux opérateurs et
 * deux joueurs d'essai (même montage que {@link MessageGestesGameTests}) : une photo de sa galerie part et se lit chez le
 * destinataire (droit de voir par le fil de sa carte, jamais par un autre téléphone), une photo qui n'est pas dans sa
 * galerie ou qui n'existe pas est refusée sans rien ranger, sans réseau elle reste non distribuée et se renvoie, chaque
 * antenne du trajet paie 400 FE, « Enregistrer » ne crée ni fichier ni quota, le frein des messages compte les photos,
 * l'équipe qui retire une photo la fait voir « retirée » dans le fil, et le balayage garde la photo tant qu'un fil la
 * cite. Chaque essai a ses joueurs sous des noms propres (les essais d'un lot tournent ensemble). Dans les séquences,
 * aucune exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MessagesPhotoGameTests {

    static final String LOT = "telephone_messages_photo";
    /** Le balayage regarde tout l'index : un lot à lui, ses photos ne sont pas celles des autres essais. */
    static final String LOT_BALAYAGE = "telephone_messages_photo_balayage";

    private MessagesPhotoGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_BALAYAGE)
    public static void avantBalayage(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_BALAYAGE)
    public static void apresBalayage(ServerLevel level) {
        demonter(level);
    }

    private static void monter(ServerLevel level) {
        PhotoStockageGameTests.preparer(null);
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoActions.reset();
    }

    private static void demonter(ServerLevel level) {
        PhotoActions.reset();
        AppelGameTests.apres();
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoStockageGameTests.ranger();
        PhotoStockageGameTests.apresJoueurs();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "mp_" + prefixe);
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B), "antennes en service");
    }

    private static PhotoStore.Engine moteur(GameTestHelper helper) {
        return PhotoStore.engine(helper.getLevel().getServer());
    }

    private static UUID telephone(ItemStack phone) {
        return PhoneItem.phoneId(phone).orElse(new UUID(0L, 0L));
    }

    /** Range une photo au nom de {@code j} ; avec {@code enGalerie}, la galerie du téléphone {@code phone} la cite. */
    private static UUID deposer(GameTestHelper helper, JoueurDeTest j, ItemStack phone, int graine, boolean enGalerie) {
        PhotoStore.Stored s = PhotoStore.store(j.joueur(), telephone(phone), PhotoStockageGameTests.vraieImage(graine),
                false);
        helper.assertTrue(s.outcome() == PhotoStore.Outcome.STORED && s.id() != null, "dépôt : " + s.outcome());
        if (s.id() == null) {
            return new UUID(0L, 0L);
        }
        if (enGalerie) {
            PhotoIndex.Entry e = moteur(helper).index().get(s.id()).orElse(null);
            helper.assertTrue(e != null, "entrée à l'index");
            if (e != null) {
                PhoneGallery.get(helper.getLevel().getServer()).add(telephone(phone),
                        new PhotoRef(e.id(), e.atMillis(), e.selfie()));
            }
        }
        return s.id();
    }

    /** Les fichiers du dossier des photos d'essai. */
    private static long fichiers(GameTestHelper helper) {
        try (var flux = Files.list(moteur(helper).files().directory())) {
            return flux.count();
        } catch (java.io.IOException e) {
            helper.fail("dossier des photos illisible : " + e.getClass().getSimpleName());
            return -1;
        }
    }

    /** Vieillit une photo au-delà de la grâce du balayage (sans toucher à l'horloge) : sans cela, il ne la regarde pas. */
    private static void vieillir(GameTestHelper helper, UUID id) {
        PhotoStore.Engine moteur = moteur(helper);
        PhotoIndex.Entry e = moteur.index().get(id).orElse(null);
        helper.assertTrue(e != null, "la photo à vieillir est à l'index");
        if (e != null) {
            moteur.index().remove(id);
            moteur.index().add(new PhotoIndex.Entry(id, e.author(), e.authorName(), e.phoneId(),
                    dev.oneforallsurvival.economy.EconomyClock.now() - 2 * dev.oneforallsurvival.phone.photo.PhotoRules
                            .SWEEP_GRACE_MILLIS, e.bytes(), false, null));
        }
    }

    private static boolean ecrite(GameTestHelper helper, UUID id) {
        return Files.exists(moteur(helper).files().directory().resolve(id + ".jpg"));
    }

    /** Un geste de messagerie envoyé par paquet, au numéro de session ouvert du joueur ; le frein est oublié d'abord. */
    private static void geste(GameTestHelper helper, JoueurDeTest j, Action action, String numero, String texte) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        j.envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, j), action, numero, texte));
    }

    private static void envoyerPhoto(GameTestHelper helper, JoueurDeTest j, String numero, UUID photo, String legende) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        j.envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, j), Action.SEND_PHOTO, numero,
                legende, photo));
    }

    private static void vider(JoueurDeTest... joueurs) {
        AppelPaquetsGameTests.vider(joueurs);
        for (JoueurDeTest j : joueurs) {
            j.etatsMessageRecus();
            j.etatsMediaRecus();
        }
    }

    private static List<Message> fil(GameTestHelper helper, SimCard carte, String numero) {
        return PhoneMessages.get(helper.getLevel().getServer()).thread(carte.simId(), numero);
    }

    private static PhoneMessageStatePacket de(GameTestHelper helper, List<PhoneMessageStatePacket> recus, Kind genre,
            String qui) {
        List<PhoneMessageStatePacket> trouves = recus.stream().filter(e -> e.kind() == genre).toList();
        helper.assertTrue(trouves.size() == 1, qui + " : un état " + genre + " attendu, vus "
                + recus.stream().map(e -> e.kind().name()).toList());
        return trouves.isEmpty() ? PhoneMessageStatePacket.list(List.of()) : trouves.get(0);
    }

    private static void avion(MinecraftServer srv, ItemStack phone, boolean on) {
        PhoneItem.phoneId(phone).ifPresent(phoneId -> {
            PhoneData data = PhoneData.get(srv);
            PhoneData.PhoneRecord r = data.record(phoneId);
            data.put(phoneId, new PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(), r.codeHash(),
                    r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
        });
    }

    private static Optional<PhoneSession> session(JoueurDeTest j) {
        return PhoneService.session(j.uuid());
    }

    private static boolean voit(GameTestHelper helper, JoueurDeTest j, UUID photo) {
        Optional<PhoneSession> s = session(j);
        helper.assertTrue(s.isPresent(), "session ouverte attendue");
        return s.isPresent() && PhotoAccess.maySee(j.joueur(), s.get(), photo);
    }

    private static List<PhoneMediaStatePacket> genre(List<PhoneMediaStatePacket> recus, PhoneMediaStatePacket.Kind kind) {
        return recus.stream().filter(p -> p.kind() == kind).toList();
    }

    // ---------------------------------------------------------------------------------------------
    // Les essais
    // ---------------------------------------------------------------------------------------------

    /**
     * Une photo de la galerie de M part à L avec une légende : rangée des deux côtés (même identifiant de message, même
     * photo), M reçoit l'issue, son fil et sa liste avec la photo, L (écran ouvert) peut la lire par le fil de sa carte
     * (une photo qu'il ne connaissait pas), alors qu'un troisième joueur qui connaît l'identifiant reçoit « introuvable ».
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unePhotoDeLaGalerieSEnvoieEtLeDestinataireLaLit(GameTestHelper helper) {
        Paire p = paire(helper, "envoi");
        Essai essai = p.essai();
        JoueurDeTest x = PhotoEnvoiGameTests.porteur(helper, "mp_envoi_x");
        String versL = p.carteL().number();
        UUID[] photo = new UUID[1];
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        List<PhoneMediaStatePacket> chezX = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 1, true);
                    vider(p.m(), p.l(), x);
                    // Avant le partage, ni L ni le tiers ne voient la photo.
                    helper.assertTrue(!voit(helper, p.l(), photo[0]) && !voit(helper, x, photo[0]),
                            "personne d'autre ne voit la photo avant le partage");
                    envoyerPhoto(helper, p.m(), versL, photo[0], "regarde le phare");
                    List<Message> chezM = fil(helper, p.carteM(), versL);
                    List<Message> chezL = fil(helper, p.carteL(), p.carteM().number());
                    helper.assertTrue(chezM.size() == 1 && chezL.size() == 1
                            && photo[0].equals(chezM.get(0).photo()) && photo[0].equals(chezL.get(0).photo())
                            && chezM.get(0).text().equals("regarde le phare")
                            && chezM.get(0).dir() == Message.Direction.OUT && chezL.get(0).dir() == Message.Direction.IN
                            && chezL.get(0).id().equals(chezM.get(0).id()), "rangé des deux côtés : " + chezM + chezL);

                    List<PhoneMessageStatePacket> m = p.m().etatsMessageRecus();
                    PhoneMessageStatePacket issue = de(helper, m, Kind.OUTCOME, "expéditeur");
                    helper.assertTrue(issue.outcome() == Outcome.DELIVERED, "issue : " + issue);
                    PhoneMessageStatePacket filM = de(helper, m, Kind.THREAD, "expéditeur");
                    helper.assertTrue(filM.lines().size() == 1 && photo[0].equals(filM.lines().get(0).photo())
                            && !filM.lines().get(0).photoGone() && filM.lines().get(0).out()
                            && filM.lines().get(0).text().equals("regarde le phare"), "fil de M : " + filM.lines());
                    PhoneMessageStatePacket listeM = de(helper, m, Kind.LIST, "expéditeur");
                    helper.assertTrue(listeM.chats().size() == 1 && listeM.chats().get(0).photo(),
                            "la liste dit que le dernier message est une photo : " + listeM.chats());
                    List<PhoneMessageStatePacket> l = p.l().etatsMessageRecus();
                    helper.assertTrue(!l.isEmpty() && l.stream().anyMatch(e -> e.kind() == Kind.LIST
                            && e.chats().get(0).photo() && e.chats().get(0).unread() == 1), "liste de L : un non lu, photo");

                    // Le droit de voir suit la carte du fil : L oui, le tiers non.
                    helper.assertTrue(voit(helper, p.l(), photo[0]), "L voit la photo par le fil de sa carte");
                    helper.assertTrue(!voit(helper, x, photo[0]), "le tiers ne la voit pas");
                    helper.assertTrue(voit(helper, p.m(), photo[0]), "M la voit par sa galerie");
                })
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, photo[0]), "fichier pas encore écrit"))
                .thenExecute(() -> {
                    vider(p.l(), x);
                    p.l().envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, p.l()), photo[0]));
                    x.envoyer(PhoneMediaUploadPacket.fetch(PhotoEnvoiGameTests.session(helper, x), photo[0]));
                })
                .thenWaitUntil(() -> {
                    recus.addAll(p.l().etatsMediaRecus());
                    chezX.addAll(x.etatsMediaRecus());
                    helper.assertTrue(!genre(recus, PhoneMediaStatePacket.Kind.PART).isEmpty()
                            && !chezX.isEmpty(), "réponses pas encore arrivées");
                })
                .thenExecute(() -> {
                    PhotoDownload download = new PhotoDownload();
                    for (PhoneMediaStatePacket e : genre(recus, PhoneMediaStatePacket.Kind.PART)) {
                        download.accept(e.index(), e.total(), e.data());
                    }
                    helper.assertTrue(download.image() != null
                            && java.util.Arrays.equals(download.image(), PhotoStockageGameTests.vraieImage(1)),
                            "L lit la photo envoyée, identique");
                    helper.assertTrue(chezX.size() == 1 && chezX.get(0).kind() == PhoneMediaStatePacket.Kind.MISSING,
                            "le tiers reçoit « introuvable », rien d'autre : " + chezX);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Une photo qui n'est pas dans la galerie du téléphone de l'expéditeur (déposée sans y être, celle d'un autre
     * téléphone, ou inconnue) est refusée : {@code NO_PHOTO}, rien n'est rangé ni chez lui ni chez l'autre.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unePhotoHorsDeSaGalerieEstRefusee(GameTestHelper helper) {
        Paire p = paire(helper, "hors");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    UUID horsGalerie = deposer(helper, p.m(), p.phoneM(), 2, false);
                    UUID deL = deposer(helper, p.l(), p.phoneL(), 3, true);
                    UUID inconnue = UUID.randomUUID();
                    int avant = moteur(helper).index().all().size();
                    for (UUID refusee : new UUID[] {horsGalerie, deL, inconnue}) {
                        vider(p.m(), p.l());
                        envoyerPhoto(helper, p.m(), versL, refusee, "non");
                        PhoneMessageStatePacket issue = de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "refus");
                        helper.assertTrue(issue.outcome() == Outcome.NO_PHOTO, "issue : " + issue.outcome());
                        helper.assertTrue(fil(helper, p.carteM(), versL).isEmpty()
                                && fil(helper, p.carteL(), p.carteM().number()).isEmpty(),
                                "rien de rangé pour " + (refusee == inconnue ? "l'inconnue" : "la photo refusée"));
                        helper.assertTrue(p.l().etatsMessageRecus().isEmpty(), "L n'est pas prévenu");
                    }
                    helper.assertTrue(moteur(helper).index().all().size() == avant, "aucune photo de plus à l'index");
                    // Un geste photo sans identifiant ne fait rien (paquet construit sans photo).
                    vider(p.m());
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    p.m().envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, p.m()),
                            Action.SEND_PHOTO, versL, "sans photo"));
                    helper.assertTrue(p.m().etatsMessageRecus().isEmpty()
                            && fil(helper, p.carteM(), versL).isEmpty(), "un geste photo sans photo n'envoie rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Sans réseau (M en mode avion) la photo reste chez M, non distribuée, avec sa photo ; une fois le réseau revenu,
     * « Renvoyer » la livre sous le même identifiant de message, et L la voit.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void sansReseauLaPhotoResteNonDistribueeEtSeRenvoie(GameTestHelper helper) {
        Paire p = paire(helper, "renvoi");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        UUID[] photo = new UUID[1];
        UUID[] message = new UUID[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 4, true);
                    avion(essai.serveur(), p.phoneM(), true);
                    vider(p.m(), p.l());
                    envoyerPhoto(helper, p.m(), versL, photo[0], "");
                    PhoneMessageStatePacket issue = de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "sans réseau");
                    helper.assertTrue(issue.outcome() == Outcome.UNDELIVERED, "issue : " + issue.outcome());
                    List<Message> chezM = fil(helper, p.carteM(), versL);
                    helper.assertTrue(chezM.size() == 1 && chezM.get(0).status() == Message.Status.UNDELIVERED
                            && photo[0].equals(chezM.get(0).photo()) && chezM.get(0).text().isEmpty(),
                            "non distribuée, photo gardée, sans légende : " + chezM);
                    helper.assertTrue(fil(helper, p.carteL(), p.carteM().number()).isEmpty(), "rien chez L");
                    message[0] = chezM.get(0).id();
                    avion(essai.serveur(), p.phoneM(), false);
                    vider(p.m(), p.l());
                    geste(helper, p.m(), Action.RESEND, versL, message[0].toString());
                    PhoneMessageStatePacket renvoi = de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "renvoi");
                    helper.assertTrue(renvoi.outcome() == Outcome.DELIVERED, "renvoi : " + renvoi.outcome());
                    List<Message> apres = fil(helper, p.carteM(), versL);
                    List<Message> chezL = fil(helper, p.carteL(), p.carteM().number());
                    helper.assertTrue(apres.size() == 1 && apres.get(0).status() == Message.Status.SENT
                            && message[0].equals(apres.get(0).id()) && photo[0].equals(apres.get(0).photo()),
                            "renvoyée, même identifiant, même photo : " + apres);
                    helper.assertTrue(chezL.size() == 1 && message[0].equals(chezL.get(0).id())
                            && photo[0].equals(chezL.get(0).photo()), "livrée à L : " + chezL);
                    helper.assertTrue(voit(helper, p.l(), photo[0]), "L la voit");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Un message avec photo coûte {@code antennaPhotoMessageFe} (400) à chaque antenne du trajet, un message de texte
     * {@code antennaMessageFe} (100), relevés dans le même tic que l'envoi.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unMessagePhotoCouteQuatreCentsFEAChaqueAntenne(GameTestHelper helper) {
        Paire p = paire(helper, "cout");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    UUID photo = deposer(helper, p.m(), p.phoneM(), 5, true);
                    helper.assertTrue(PhoneConfig.antennaPhotoMessageFe() == 400 && PhoneConfig.antennaMessageFe() == 100,
                            "400 et 100 FE par défaut : " + PhoneConfig.antennaPhotoMessageFe());
                    vider(p.m(), p.l());
                    int a = essai.antenne(AppelGameTests.A).energy().getEnergyStored();
                    int b = essai.antenne(AppelGameTests.B).energy().getEnergyStored();
                    envoyerPhoto(helper, p.m(), versL, photo, "");
                    int a2 = essai.antenne(AppelGameTests.A).energy().getEnergyStored();
                    int b2 = essai.antenne(AppelGameTests.B).energy().getEnergyStored();
                    helper.assertTrue(a - a2 == 400 && b - b2 == 400, "400 FE sur chaque antenne : A " + (a - a2)
                            + ", B " + (b - b2));
                    helper.assertTrue(fil(helper, p.carteM(), versL).size() == 1, "la photo est partie");
                    geste(helper, p.m(), Action.SEND, versL, "un mot");
                    int a3 = essai.antenne(AppelGameTests.A).energy().getEnergyStored();
                    int b3 = essai.antenne(AppelGameTests.B).energy().getEnergyStored();
                    helper.assertTrue(a2 - a3 == 100 && b2 - b3 == 100, "100 FE pour un texte : A " + (a2 - a3)
                            + ", B " + (b2 - b3));
                    // Une photo refusée ne coûte rien.
                    envoyerPhoto(helper, p.m(), versL, UUID.randomUUID(), "");
                    helper.assertTrue(essai.antenne(AppelGameTests.A).energy().getEnergyStored() == a3,
                            "un refus ne coûte rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * « Enregistrer » chez le destinataire : la photo entre dans la galerie de son téléphone sans nouveau fichier, sans
     * nouvelle entrée à l'index et sans toucher au quota de personne (L n'a rien envoyé, M garde sa photo) ; une photo qu'il
     * n'a vue dans aucun fil se répond « introuvable ».
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void enregistrerUnePhotoRecueNAjouteNiFichierNiQuota(GameTestHelper helper) {
        Paire p = paire(helper, "save");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        MinecraftServer srv = essai.serveur();
        UUID[] photo = new UUID[1];
        int[] avant = new int[2];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 6, true);
                    envoyerPhoto(helper, p.m(), versL, photo[0], "pour toi");
                    helper.assertTrue(!PhoneGallery.get(srv).contains(telephone(p.phoneL()), photo[0]),
                            "pas encore dans la galerie de L");
                })
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, photo[0]), "fichier pas encore écrit"))
                .thenExecute(() -> {
                    vider(p.l());
                    avant[0] = moteur(helper).index().all().size();
                    avant[1] = (int) fichiers(helper);
                    helper.assertTrue(moteur(helper).index().countBy(p.m().uuid()) == 1
                            && moteur(helper).index().countBy(p.l().uuid()) == 0, "quotas avant : M 1, L 0");
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(PhoneMediaUploadPacket.save(PhotoEnvoiGameTests.session(helper, p.l()), photo[0]));
                    helper.assertTrue(PhoneGallery.get(srv).contains(telephone(p.phoneL()), photo[0]),
                            "dans la galerie de L");
                    List<PhoneMediaStatePacket> l = p.l().etatsMediaRecus();
                    List<PhoneMediaStatePacket> galeries = genre(l, PhoneMediaStatePacket.Kind.GALLERY);
                    helper.assertTrue(!galeries.isEmpty() && galeries.get(galeries.size() - 1).photos().stream()
                            .anyMatch(r -> r.id().equals(photo[0])), "la galerie à jour est envoyée à L : " + l);
                    helper.assertTrue(moteur(helper).index().all().size() == avant[0]
                            && moteur(helper).index().countBy(p.m().uuid()) == 1
                            && moteur(helper).index().countBy(p.l().uuid()) == 0, "ni entrée ni quota de plus");
                    helper.assertTrue(fichiers(helper) == avant[1], "ni fichier de plus");
                    // Une seconde fois : déjà là, rien n'est doublé.
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(PhoneMediaUploadPacket.save(PhotoEnvoiGameTests.session(helper, p.l()), photo[0]));
                    helper.assertTrue(PhoneGallery.get(srv).count(telephone(p.phoneL())) == 1, "pas de doublon");
                    // Une photo qu'aucun fil de L ne cite : « introuvable », et rien n'entre dans sa galerie.
                    UUID etrangere = deposer(helper, p.m(), p.phoneM(), 7, true);
                    vider(p.l());
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(PhoneMediaUploadPacket.save(PhotoEnvoiGameTests.session(helper, p.l()), etrangere));
                    List<PhoneMediaStatePacket> refus = p.l().etatsMediaRecus();
                    helper.assertTrue(refus.size() == 1 && refus.get(0).kind() == PhoneMediaStatePacket.Kind.MISSING
                            && !PhoneGallery.get(srv).contains(telephone(p.phoneL()), etrangere),
                            "photo inconnue de ses fils : introuvable : " + refus);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Le frein des messages compte les photos : {@code messagesPerMinute} photos partent, la suivante est refusée
     * {@code TOO_FAST} (le même frein que le texte, jamais un contournement par la photo).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leFreinDesMessagesCompteLesPhotos(GameTestHelper helper) {
        Paire p = paire(helper, "frein");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    UUID photo = deposer(helper, p.m(), p.phoneM(), 8, true);
                    int permis = PhoneConfig.messagesPerMinute();
                    // Le frein des gestes de l'écran : deux photos dans le même tic, la seconde n'est pas lue.
                    envoyerPhoto(helper, p.m(), versL, photo, "");
                    p.m().envoyer(new PhoneMessageActionPacket(AppelPaquetsGameTests.session(helper, p.m()),
                            Action.SEND_PHOTO, versL, "", photo));
                    helper.assertTrue(fil(helper, p.carteM(), versL).size() == 1,
                            "le frein de l'écran écarte la seconde photo du même tic : "
                                    + fil(helper, p.carteM(), versL).size());
                    for (int i = 1; i < permis; i++) {
                        MessageService.Send s = MessageService.sendPhoto(p.m().joueur(), p.phoneM(), false, versL, photo, "");
                        helper.assertTrue(s.outcome() == Outcome.DELIVERED, "photo " + i + " : " + s.outcome());
                    }
                    MessageService.Send trop = MessageService.sendPhoto(p.m().joueur(), p.phoneM(), false, versL, photo, "");
                    helper.assertTrue(trop.outcome() == Outcome.TOO_FAST, "la suivante est refusée : " + trop.outcome());
                    MessageService.Send texte = MessageService.send(p.m().joueur(), p.phoneM(), false, versL, "mot");
                    helper.assertTrue(texte.outcome() == Outcome.TOO_FAST, "le texte aussi : " + texte.outcome());
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Le serveur revérifie le geste photo : un numéro de session faux, la session d'un autre joueur, un téléphone
     * verrouillé ne rangent rien ; le témoin en règle passe.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unGestePhotoSansSessionOuVerrouilleEstRefuse(GameTestHelper helper) {
        Paire p = paire(helper, "refus");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    UUID photo = deposer(helper, p.m(), p.phoneM(), 9, true);
                    vider(p.m(), p.l());
                    int session = AppelPaquetsGameTests.session(helper, p.m());
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    p.m().envoyer(new PhoneMessageActionPacket(session + 1000, Action.SEND_PHOTO, versL, "", photo));
                    helper.assertTrue(fil(helper, p.carteM(), versL).isEmpty() && p.m().etatsMessageRecus().isEmpty(),
                            "session fausse : rien");
                    // La photo de M ne part pas depuis la session de L, même avec le bon numéro de session de M.
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(new PhoneMessageActionPacket(session, Action.SEND_PHOTO, p.carteM().number(), "",
                            photo));
                    helper.assertTrue(fil(helper, p.carteL(), p.carteM().number()).isEmpty(), "session d'un autre : rien");
                    // Verrouillé : l'écran se reverrouille, le geste ne part plus.
                    AppelPaquetsGameTests.ecran(helper, p.m(), dev.oneforallsurvival.phone.PhoneActionPacket.Action.LOCK, "");
                    vider(p.m(), p.l());
                    envoyerPhoto(helper, p.m(), versL, photo, "verrouillé");
                    helper.assertTrue(fil(helper, p.carteM(), versL).isEmpty() && p.m().etatsMessageRecus().isEmpty(),
                            "verrouillé : rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Retirée par l'équipe, la photo disparaît du fil : le client qui l'avait en reçoit « retirée », le fil montre
     * {@code photoGone}, la lire est refusée, l'envoyer de nouveau aussi, et le quota de l'auteur est libéré.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unRetraitParLEquipeMontrePhotoRetireeDansLeFil(GameTestHelper helper) {
        Paire p = paire(helper, "retrait");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        MinecraftServer srv = essai.serveur();
        UUID[] photo = new UUID[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 10, true);
                    envoyerPhoto(helper, p.m(), versL, photo[0], "avant le retrait");
                    helper.assertTrue(voit(helper, p.l(), photo[0]), "L la voit avant");
                    vider(p.m(), p.l());
                    helper.assertTrue(PhotoStore.remove(srv, photo[0], UUID.randomUUID()).isPresent(),
                            "retirée par l'équipe");
                    helper.assertTrue(genre(p.l().etatsMediaRecus(), PhoneMediaStatePacket.Kind.REMOVED).size() == 1,
                            "L reçoit l'oubli de la photo (elle est dans le fil de sa carte)");
                    helper.assertTrue(genre(p.m().etatsMediaRecus(), PhoneMediaStatePacket.Kind.REMOVED).size() == 1,
                            "M aussi");
                    helper.assertTrue(!voit(helper, p.l(), photo[0]) && !voit(helper, p.m(), photo[0]),
                            "plus personne ne la voit");
                    helper.assertTrue(moteur(helper).index().countBy(p.m().uuid()) == 0, "quota de l'auteur libéré");
                    // Le fil rouvert dit « retirée », le texte de la légende reste.
                    geste(helper, p.l(), Action.OPEN, p.carteM().number(), "");
                    PhoneMessageStatePacket f = de(helper, p.l().etatsMessageRecus(), Kind.THREAD, "fil de L");
                    helper.assertTrue(f.lines().size() == 1 && photo[0].equals(f.lines().get(0).photo())
                            && f.lines().get(0).photoGone() && f.lines().get(0).text().equals("avant le retrait"),
                            "le fil montre la photo retirée : " + f.lines());
                    // Elle ne se renvoie pas.
                    vider(p.m());
                    envoyerPhoto(helper, p.m(), versL, photo[0], "encore");
                    helper.assertTrue(de(helper, p.m().etatsMessageRecus(), Kind.OUTCOME, "renvoi").outcome()
                            == Outcome.NO_PHOTO, "une photo retirée ne s'envoie plus");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Le balayage (lot à part)
    // ---------------------------------------------------------------------------------------------

    /**
     * Supprimée de la galerie de l'expéditeur, la photo reste tant qu'un fil la cite (le balayage la garde) ; quand les
     * deux fils sont effacés et qu'aucune galerie ne la cite, le balayage la supprime : fichier et entrée partis, quota de
     * l'auteur libéré.
     */
    @GameTest(template = "test/plancher", batch = LOT_BALAYAGE, timeoutTicks = 600)
    public static void laPhotoCiteeParUnFilSurvitAuBalayageEtPartQuandLesFilsSontEfface(GameTestHelper helper) {
        Paire p = paire(helper, "balayage");
        Essai essai = p.essai();
        String versL = p.carteL().number();
        MinecraftServer srv = essai.serveur();
        UUID[] photo = new UUID[1];
        int[] balayees = {-1};
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 11, true);
                    envoyerPhoto(helper, p.m(), versL, photo[0], "");
                    helper.assertTrue(fil(helper, p.carteL(), p.carteM().number()).size() == 1, "partie");
                })
                .thenWaitUntil(() -> helper.assertTrue(ecrite(helper, photo[0]), "fichier pas encore écrit"))
                .thenExecute(() -> {
                    vieillir(helper, photo[0]);
                    // Retirée de la galerie de M : plus citée par elle, toujours par les deux fils.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    p.m().envoyer(PhoneMediaUploadPacket.delete(PhotoEnvoiGameTests.session(helper, p.m()), photo[0]));
                    helper.assertTrue(!PhoneGallery.get(srv).contains(telephone(p.phoneM()), photo[0]),
                            "plus dans la galerie de M");
                    balayees[0] = -1;
                    PhotoStore.sweep(srv, n -> balayees[0] = n);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees[0] >= 0, "balayage pas fini"))
                .thenExecute(() -> {
                    helper.assertTrue(moteur(helper).index().get(photo[0]).filter(PhotoIndex.Entry::live).isPresent()
                            && ecrite(helper, photo[0]), "gardée : les fils la citent encore (balayées : "
                            + balayees[0] + ")");
                    helper.assertTrue(voit(helper, p.l(), photo[0]), "L la voit encore");
                    // Un seul fil effacé : l'autre la cite toujours.
                    geste(helper, p.m(), Action.DELETE, versL, "");
                    helper.assertTrue(PhoneMessages.get(srv).referencedPhotos().contains(photo[0]),
                            "le fil de L la cite encore");
                    balayees[0] = -1;
                    PhotoStore.sweep(srv, n -> balayees[0] = n);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees[0] >= 0, "balayage pas fini"))
                .thenExecute(() -> {
                    helper.assertTrue(moteur(helper).index().get(photo[0]).filter(PhotoIndex.Entry::live).isPresent(),
                            "toujours gardée : un fil la cite");
                    geste(helper, p.l(), Action.DELETE, p.carteM().number(), "");
                    helper.assertTrue(!PhoneMessages.get(srv).referencedPhotos().contains(photo[0]),
                            "plus aucun fil ne la cite");
                    balayees[0] = -1;
                    PhotoStore.sweep(srv, n -> balayees[0] = n);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees[0] >= 1, "balayage pas fini ou rien de supprimé : "
                        + balayees[0]))
                .thenExecute(() -> {
                    helper.assertTrue(moteur(helper).index().get(photo[0]).filter(PhotoIndex.Entry::live).isEmpty()
                            && !ecrite(helper, photo[0]), "supprimée : entrée et fichier partis");
                    helper.assertTrue(moteur(helper).index().countBy(p.m().uuid()) == 0, "quota de l'auteur libéré");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
