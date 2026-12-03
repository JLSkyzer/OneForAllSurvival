package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoListener;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.echo.EchoRules;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.EchoService.Feed;
import dev.oneforallsurvival.phone.echo.EchoService.LikeOutcome;
import dev.oneforallsurvival.phone.echo.EchoService.Outcome;
import dev.oneforallsurvival.phone.echo.EchoView;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Écho côté serveur (lot T5, tâche 2), joué sur deux opérateurs et des joueurs d'essai (même montage que les essais des
 * messages) : publier sans puis avec une photo de sa galerie (coût de 100 puis 400 FE à l'antenne, vignette faite sur le
 * fil des photos), refus dans l'ordre sans rien écrire, payer ni compter, frein à la borne, droit de voir une photo
 * d'une publication, photo retirée par l'équipe, mentions (en ligne, absent, inconnu), « j'aime », suppression, filtres
 * du fil, relecture du livre, compte « Mairie » (maire et équipe, trois par jour), suspension, purge et balayage.
 *
 * <p>Lots : {@code telephone_echo_a} (publier, refus, frein, photos), {@code telephone_echo_b} (« j'aime », fil,
 * relecture), {@code telephone_echo_mentions} (horloge qui avance d'une seconde à chaque lecture : une mention née après
 * l'ouverture de la page est bien plus récente qu'elle), {@code telephone_echo_quota} (horloge de l'économie fixée à
 * 14 h : plafond officiel, suspension à durée, purge par l'âge), {@code telephone_echo_balayage} (le balayage regarde
 * tout l'index : un lot à lui). Chaque essai a ses joueurs sous des noms propres. Dans les séquences, aucune exception
 * autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EchoGameTests {

    static final String LOT_A = "telephone_echo_a";
    static final String LOT_B = "telephone_echo_b";
    static final String LOT_MENTIONS = "telephone_echo_mentions";
    static final String LOT_QUOTA = "telephone_echo_quota";
    static final String LOT_BALAYAGE = "telephone_echo_balayage";

    private static final Vec3 ICI = new Vec3(1, 2, 1);
    private static final String CLE_MENTIONS = "message.oneforallsurvival.echo.mentions_notice";

    private static final List<EchoListener> ECOUTEURS = new CopyOnWriteArrayList<>();
    private static final List<JoueurDeTest> REJOINTS = new CopyOnWriteArrayList<>();
    private static final List<GameProfile> EQUIPE = new CopyOnWriteArrayList<>();
    /** Le maire d'avant le lot, rendu à la fin (l'essai de la Mairie en nomme un). */
    private static volatile Optional<UUID> maireAvant = Optional.empty();

    private EchoGameTests() {}

    // ---------------------------------------------------------------------------------------------
    // Montage des lots
    // ---------------------------------------------------------------------------------------------

    @BeforeBatch(batch = LOT_A)
    public static void avantA(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_A)
    public static void apresA(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_B)
    public static void avantB(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_B)
    public static void apresB(ServerLevel level) {
        demonter(level);
    }

    /** Une horloge qui avance d'une seconde à chaque lecture : jamais deux instants égaux, toujours croissante. */
    @BeforeBatch(batch = LOT_MENTIONS)
    public static void avantMentions(ServerLevel level) {
        monter(level);
        AtomicLong t = new AtomicLong(quatorzeHeures());
        EconomyClock.setClock(() -> t.addAndGet(1_000L));
    }

    @AfterBatch(batch = LOT_MENTIONS)
    public static void apresMentions(ServerLevel level) {
        EconomyClock.reset();
        demonter(level);
    }

    /** L'horloge de l'économie fixée à 14 h aujourd'hui : le quota du jour et les âges se lisent sur un instant connu. */
    @BeforeBatch(batch = LOT_QUOTA)
    public static void avantQuota(ServerLevel level) {
        monter(level);
        maireAvant = RoleSavedData.get(level.getServer()).book().mayor();
        long quatorze = quatorzeHeures();
        EconomyClock.setClock(() -> quatorze);
    }

    @AfterBatch(batch = LOT_QUOTA)
    public static void apresQuota(ServerLevel level) {
        EconomyClock.reset();
        RoleBook roles = RoleSavedData.get(level.getServer()).book();
        if (maireAvant.isPresent()) {
            roles.appointMayor(maireAvant.get());
        } else {
            roles.removeMayor();
        }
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

    private static long quatorzeHeures() {
        ZoneId zone = EconomyCalendar.configuredZone();
        return LocalDate.now(zone).atTime(14, 0).atZone(zone).toInstant().toEpochMilli();
    }

    private static void monter(ServerLevel level) {
        PhotoStockageGameTests.preparer(null);
        PhotoStockageGameTests.viderRegistres(level.getServer());
        EchoService.resetThrottles();
        vider(level.getServer());
    }

    private static void demonter(ServerLevel level) {
        for (EchoListener l : ECOUTEURS) {
            EchoService.removeListener(l);
        }
        ECOUTEURS.clear();
        for (JoueurDeTest j : REJOINTS) {
            if (j.connecte()) {
                j.quitter();
            }
        }
        REJOINTS.clear();
        for (GameProfile profil : EQUIPE) {
            level.getServer().getPlayerList().getOps().remove(profil);
        }
        EQUIPE.clear();
        AppelGameTests.apres();
        vider(level.getServer());
        PhotoStockageGameTests.viderRegistres(level.getServer());
        PhotoStockageGameTests.ranger();
        PhotoStockageGameTests.apresJoueurs();
        EchoService.resetThrottles();
    }

    /** Efface toute publication du monde d'essai (il est partagé par tous les lots). */
    private static void vider(MinecraftServer serveur) {
        EchoBook livre = EchoBook.get(serveur);
        for (EchoPost p : livre.all()) {
            livre.remove(p.id());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "ec_" + prefixe);
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B), "antennes en service");
    }

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static EchoBook livre(GameTestHelper helper) {
        return EchoBook.get(serveur(helper));
    }

    private static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    private static PhoneSession sessionDe(GameTestHelper helper, JoueurDeTest j) {
        Optional<PhoneSession> s = PhoneService.session(j.uuid());
        helper.assertTrue(s.isPresent(), "session ouverte attendue");
        return s.orElse(null);
    }

    private static UUID telephone(ItemStack phone) {
        return PhoneItem.phoneId(phone).orElse(new UUID(0L, 0L));
    }

    private static int reserve(Essai essai) {
        return essai.antenne(AppelGameTests.A).energy().getEnergyStored();
    }

    private static EchoService.Published publier(GameTestHelper helper, JoueurDeTest j, String texte, UUID photo) {
        return EchoService.publish(j.joueur(), session(helper, j), texte, photo, false);
    }

    private static void issue(GameTestHelper helper, EchoService.Published p, Outcome attendue, String quand) {
        helper.assertTrue(p.outcome() == attendue, quand + " : " + attendue + " attendu, vu " + p.outcome());
        helper.assertTrue((p.outcome() == Outcome.POSTED) == (p.id() != null), quand + " : identifiant incohérent");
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
            PhotoIndex.Entry e = PhotoStore.engine(serveur(helper)).index().get(s.id()).orElse(null);
            helper.assertTrue(e != null, "entrée à l'index");
            if (e != null) {
                PhoneGallery.get(serveur(helper)).add(telephone(phone), new PhotoRef(e.id(), e.atMillis(), e.selfie()));
            }
        }
        return s.id();
    }

    private static boolean vignettePrete(GameTestHelper helper, UUID post) {
        return livre(helper).get(post).filter(EchoPost::hasThumb).isPresent();
    }

    private static Optional<EchoView> vue(JoueurDeTest lecteur, UUID post) {
        return EchoService.view(lecteur.joueur(), post);
    }

    /** Tout ce qu'une vue porte, en un texte, pour y chercher un nom ou un identifiant. */
    private static String tout(EchoView v) {
        return v.id() + "|" + v.name() + "|" + v.verified() + "|" + v.text() + "|" + v.photo() + "|" + v.hasThumb()
                + "|" + v.atMinute() + "|" + v.likes() + "|" + v.likedByMe() + "|" + v.mine();
    }

    private static void equipe(GameTestHelper helper, JoueurDeTest j) {
        GameProfile profil = j.joueur().getGameProfile();
        serveur(helper).getPlayerList().getOps().add(new ServerOpListEntry(profil, 4, false));
        EQUIPE.add(profil);
        helper.assertTrue(j.joueur().hasPermissions(2), "le joueur de l'équipe doit être opérateur");
    }

    // ---------------------------------------------------------------------------------------------
    // Lot A : publier, refuser, freiner, photos
    // ---------------------------------------------------------------------------------------------

    /**
     * Publier sans puis avec une photo de sa galerie : 100 puis 400 FE, une seule fois chacune, à l'antenne de l'auteur ;
     * le texte est nettoyé ; la vignette (480 px, JPEG) arrive au tic suivant et se lit par un lecteur avec du réseau ;
     * le lecteur voit le nom de l'auteur et jamais son UUID.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void publierSansPuisAvecPhotoCoutePuisLaVignetteArrive(GameTestHelper helper) {
        Paire p = paire(helper, "pub");
        Essai essai = p.essai();
        UUID[] photo = new UUID[1];
        UUID[] posts = new UUID[2];
        AtomicReference<Optional<byte[]>> lue = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 1, true);
                    int avant = reserve(essai);
                    EchoService.Published sans = publier(helper, p.m(),
                            "  Bonjour" + (char) 0x200B + " l'île" + (char) 0xA0 + " ", null);
                    int paye = avant - reserve(essai);
                    issue(helper, sans, Outcome.POSTED, "sans photo");
                    posts[0] = sans.id();
                    helper.assertTrue(paye == PhoneConfig.antennaMessageFe(),
                            "100 FE une seule fois à l'antenne de M, payé " + paye);
                    EchoPost cree = livre(helper).get(posts[0]).orElse(null);
                    helper.assertTrue(cree != null && cree.text().equals("Bonjour l'île") && !cree.official()
                            && cree.author().equals(p.m().uuid()) && cree.photo() == null,
                            "texte nettoyé, auteur réel, sans photo : " + cree);
                    avant = reserve(essai);
                    EchoService.Published avec = publier(helper, p.m(), "", photo[0]);
                    paye = avant - reserve(essai);
                    issue(helper, avec, Outcome.POSTED, "photo seule (texte vide permis)");
                    posts[1] = avec.id();
                    helper.assertTrue(paye == PhoneConfig.antennaPhotoMessageFe(),
                            "400 FE avec une photo, payé " + paye);
                    helper.assertTrue(livre(helper).get(posts[1]).filter(e -> photo[0].equals(e.photo())).isPresent(),
                            "la publication cite la photo");
                })
                .thenWaitUntil(() -> helper.assertTrue(vignettePrete(helper, posts[1]), "vignette pas encore prête"))
                .thenExecute(() -> {
                    Optional<EchoView> v = vue(p.l(), posts[1]);
                    helper.assertTrue(v.isPresent() && v.get().hasThumb() && photo[0].equals(v.get().photo())
                            && v.get().name().equals("ap_ec_pub_m") && !v.get().verified()
                            && !v.get().mine() && v.get().likes() == 0, "vue pour L : " + v);
                    helper.assertTrue(vue(p.m(), posts[1]).filter(EchoView::mine).isPresent(), "M reconnaît la sienne");
                    helper.assertTrue(v.isPresent() && !tout(v.get()).contains(p.m().uuid().toString()),
                            "jamais l'UUID de l'auteur dans la vue");
                    boolean lance = EchoService.readThumb(p.l().joueur(), sessionDe(helper, p.l()), photo[0], lue::set);
                    helper.assertTrue(lance, "lecture de la vignette lancée pour L (réseau, publication visible)");
                })
                .thenWaitUntil(() -> helper.assertTrue(lue.get() != null, "vignette pas encore lue"))
                .thenExecute(() -> {
                    helper.assertTrue(lue.get().isPresent(), "vignette lue");
                    byte[] jpeg = lue.get().orElse(new byte[0]);
                    helper.assertTrue(jpeg.length > 0 && jpeg.length <= PhoneConfig.echoThumbMaxBytes(),
                            "taille sous le plafond : " + jpeg.length);
                    try {
                        var image = ImageIO.read(new ByteArrayInputStream(jpeg));
                        helper.assertTrue(image != null && image.getWidth() == 480 && image.getHeight() == 270,
                                "vignette 480 x 270 (la photo fait 640 x 360) : "
                                        + (image == null ? "illisible" : image.getWidth() + "x" + image.getHeight()));
                    } catch (IOException e) {
                        helper.fail("vignette illisible : " + e.getClass().getSimpleName());
                    }
                    helper.assertTrue(!EchoService.readThumb(p.l().joueur(), sessionDe(helper, p.l()), UUID.randomUUID(),
                            r -> { }), "une photo inconnue : aucune lecture");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Chaque refus, dans l'ordre, sans rien écrire, payer ni compter : session absente, texte vide, trop long, photo
     * hors galerie (celle d'un autre et une inconnue : même réponse), suspension, carte suspendue, officielle refusée.
     * Puis dix publications passent encore : aucun refus n'a pris sur le frein.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void chaqueRefusNEcritRienNePaieRienEtNeCompteRien(GameTestHelper helper) {
        Paire p = paire(helper, "ref");
        Essai essai = p.essai();
        UUID[] photoDeL = new UUID[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photoDeL[0] = deposer(helper, p.l(), p.phoneL(), 2, true);
                    int taille = livre(helper).size();
                    int fe = reserve(essai);
                    int s = session(helper, p.m());
                    String trop = "x".repeat(PhoneConfig.echoMaxText() + 1);
                    issue(helper, EchoService.publish(p.m().joueur(), s + 1, "salut", null, false), Outcome.NO_SESSION,
                            "numéro de session périmé");
                    issue(helper, publier(helper, p.m(), "   ", null), Outcome.EMPTY, "texte vide");
                    issue(helper, publier(helper, p.m(), "" + (char) 0x200B + (char) 0x202E, null), Outcome.EMPTY,
                            "que des caractères invisibles");
                    issue(helper, publier(helper, p.m(), trop, null), Outcome.TOO_LONG, "281 caractères");
                    issue(helper, publier(helper, p.m(), "x".repeat(10_000), null), Outcome.TOO_LONG, "10 000 caractères");
                    issue(helper, publier(helper, p.m(), "ok", UUID.randomUUID()), Outcome.NOT_IN_GALLERY, "photo inconnue");
                    issue(helper, publier(helper, p.m(), "ok", photoDeL[0]), Outcome.NOT_IN_GALLERY,
                            "photo d'un autre : même réponse que l'inconnue");
                    issue(helper, EchoService.publish(p.m().joueur(), s, "ok", null, true), Outcome.NOT_OFFICIAL,
                            "un citoyen ne publie pas pour la Mairie");
                    livre(helper).suspend(p.m().uuid(), EchoRules.FOREVER);
                    issue(helper, publier(helper, p.m(), "ok", null), Outcome.SUSPENDED, "compte suspendu");
                    livre(helper).lift(p.m().uuid());
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.SUSPENDED), "suspendue");
                    issue(helper, publier(helper, p.m(), "ok", null), Outcome.NO_NETWORK, "carte suspendue");
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.ACTIVE), "rendue");
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    issue(helper, publier(helper, p.m(), "ok", null), Outcome.NO_NETWORK, "hors de portée");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    int pleine = PhoneItem.stored(p.phoneM());
                    PhoneItem.store(p.phoneM(), 0);
                    issue(helper, publier(helper, p.m(), "ok", null), Outcome.NO_BATTERY, "batterie vide");
                    PhoneItem.store(p.phoneM(), pleine);
                    helper.assertTrue(livre(helper).size() == taille, "rien d'écrit : " + livre(helper).size());
                    helper.assertTrue(reserve(essai) == fe, "rien de payé");
                    for (int i = 1; i <= PhoneConfig.echoPostsPerHour(); i++) {
                        issue(helper, publier(helper, p.m(), "valide " + i, null), Outcome.POSTED, "publication " + i);
                    }
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Au dixième par heure : la onzième est refusée avant toute écriture et tout paiement ; L, lui, publie. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void leFreinRefuseLOnziemePublicationAvantDEcrireEtDePayer(GameTestHelper helper) {
        Paire p = paire(helper, "frein");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    int limite = PhoneConfig.echoPostsPerHour();
                    for (int i = 1; i <= limite; i++) {
                        issue(helper, publier(helper, p.m(), "numéro " + i, null), Outcome.POSTED, "publication " + i);
                    }
                    int taille = livre(helper).size();
                    int fe = reserve(essai);
                    issue(helper, publier(helper, p.m(), "de trop", null), Outcome.TOO_FAST, "la suivante");
                    helper.assertTrue(livre(helper).size() == taille, "rien d'écrit à la borne");
                    helper.assertTrue(livre(helper).all().stream().noneMatch(e -> e.text().equals("de trop")),
                            "la publication refusée n'existe pas");
                    helper.assertTrue(reserve(essai) == fe, "rien de payé à la borne");
                    issue(helper, publier(helper, p.l(), "L publie", null), Outcome.POSTED, "un autre joueur n'est pas freiné");
                    helper.assertTrue(EchoService.like(p.l().joueur(), livre(helper).all().get(0).id(), true)
                            == LikeOutcome.DONE, "aimer n'est pas freiné par les publications");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * L'équipe retire la photo d'une publication : la publication reste, sans photo ni vignette ; la photo ne se lit plus
     * (droit de voir), les écouteurs sont prévenus, le fichier de la vignette part.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 500)
    public static void unePhotoRetireeParLEquipeLaisseLaPublicationSansPhoto(GameTestHelper helper) {
        Paire p = paire(helper, "retrait");
        Essai essai = p.essai();
        UUID[] photo = new UUID[1];
        UUID[] post = new UUID[1];
        List<UUID> prevenues = new ArrayList<>();
        EchoListener ecouteur = new EchoListener() {
            @Override
            public void photoRemoved(UUID publication) {
                prevenues.add(publication);
            }
        };
        ECOUTEURS.add(ecouteur);
        EchoService.addListener(ecouteur);
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 4, true);
                    EchoService.Published r = publier(helper, p.m(), "Le phare", photo[0]);
                    issue(helper, r, Outcome.POSTED, "avec photo");
                    post[0] = r.id();
                })
                .thenWaitUntil(() -> helper.assertTrue(vignettePrete(helper, post[0]), "vignette pas prête"))
                .thenExecute(() -> {
                    helper.assertTrue(PhotoAccess.maySee(p.l().joueur(), sessionDe(helper, p.l()), photo[0]),
                            "avant le retrait : L voit la photo de la publication");
                    Optional<PhotoIndex.Entry> retiree = PhotoStore.remove(serveur(helper), photo[0], new UUID(5, 5));
                    helper.assertTrue(retiree.isPresent(), "retrait par l'équipe");
                    EchoPost e = livre(helper).get(post[0]).orElse(null);
                    helper.assertTrue(e != null && e.photo() == null && !e.hasThumb() && e.text().equals("Le phare")
                            && !e.removed(), "la publication reste, sans photo : " + e);
                    Optional<EchoView> v = vue(p.l(), post[0]);
                    helper.assertTrue(v.isPresent() && v.get().photo() == null && !v.get().hasThumb(),
                            "la vue n'a plus de photo : " + v);
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), sessionDe(helper, p.l()), photo[0]),
                            "plus de droit de voir");
                    helper.assertTrue(!PhotoAccess.maySee(p.m().joueur(), sessionDe(helper, p.m()), photo[0]),
                            "même l'auteur : photo retirée");
                    helper.assertTrue(!EchoService.readThumb(p.l().joueur(), sessionDe(helper, p.l()), photo[0], r -> { }),
                            "plus de vignette à lire");
                    helper.assertTrue(prevenues.contains(post[0]), "l'écouteur est prévenu : " + prevenues.size());
                })
                .thenWaitUntil(() -> helper.assertTrue(!Files.exists(PhotoStore.engine(serveur(helper)).files().directory()
                        .resolve("echo-thumbs").resolve(photo[0] + ".jpg")), "vignette pas encore effacée"))
                .thenExecute(essai::fermer)
                .thenSucceed();
    }

    /**
     * Le droit de voir la photo d'une publication : tout joueur dont la session a du réseau, écran déverrouillé ; pas
     * sans réseau ; pas une publication retirée ; pas une photo qu'aucune publication ne cite.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void lePublicVoitLaPhotoPubliee(GameTestHelper helper) {
        Paire p = paire(helper, "voir");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    UUID publiee = deposer(helper, p.m(), p.phoneM(), 5, true);
                    UUID privee = deposer(helper, p.m(), p.phoneM(), 6, true);
                    EchoService.Published r = publier(helper, p.m(), "publiée", publiee);
                    issue(helper, r, Outcome.POSTED, "avec photo");
                    PhoneSession sl = sessionDe(helper, p.l());
                    helper.assertTrue(PhotoAccess.maySee(p.l().joueur(), sl, publiee), "L voit la photo publiée");
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), sl, privee),
                            "la photo de la galerie de M que rien ne publie reste privée");
                    essai.placer(p.l(), AppelGameTests.B, 1_000);
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), sl, publiee), "hors de portée : refusé");
                    essai.placer(p.l(), AppelGameTests.B, 0);
                    helper.assertTrue(PhotoAccess.maySee(p.l().joueur(), sl, publiee), "revenu à portée : visible");
                    EchoPost e = livre(helper).get(r.id()).orElse(null);
                    helper.assertTrue(e != null, "publication");
                    if (e != null) {
                        livre(helper).replace(e.withRemoved(true));
                    }
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), sl, publiee),
                            "publication retirée : la photo n'est plus visible");
                    helper.assertTrue(PhotoAccess.maySee(p.m().joueur(), sessionDe(helper, p.m()), publiee),
                            "l'auteur la voit toujours par sa galerie");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot B : « j'aime », fil, relecture
    // ---------------------------------------------------------------------------------------------

    /** « J'aime » : un par joueur, retirable, compté pour tous, jamais nommé ; un compte suspendu n'aime plus. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 300)
    public static void unJaimeDeuxFoisEnFaitUnEtSeRetire(GameTestHelper helper) {
        Paire p = paire(helper, "jaime");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published r = publier(helper, p.m(), "aimez-moi", null);
                    issue(helper, r, Outcome.POSTED, "publication");
                    UUID id = r.id();
                    helper.assertTrue(EchoService.like(p.l().joueur(), id, true) == LikeOutcome.DONE, "premier");
                    helper.assertTrue(EchoService.like(p.l().joueur(), id, true) == LikeOutcome.UNCHANGED, "deuxième = rien");
                    helper.assertTrue(EchoService.like(p.m().joueur(), id, true) == LikeOutcome.DONE, "l'auteur peut aimer");
                    Optional<EchoView> pourL = vue(p.l(), id);
                    helper.assertTrue(pourL.isPresent() && pourL.get().likes() == 2 && pourL.get().likedByMe(),
                            "deux « j'aime », le mien compté : " + pourL);
                    helper.assertTrue(vue(p.m(), id).filter(v -> v.likes() == 2).isPresent(), "le compte est public");
                    helper.assertTrue(pourL.isPresent() && !tout(pourL.get()).contains(p.l().uuid().toString())
                            && !tout(pourL.get()).contains(p.l().joueur().getGameProfile().getName()),
                            "la vue ne nomme pas ceux qui aiment");
                    helper.assertTrue(EchoService.like(p.l().joueur(), id, false) == LikeOutcome.DONE, "retiré");
                    helper.assertTrue(EchoService.like(p.l().joueur(), id, false) == LikeOutcome.UNCHANGED, "retiré deux fois");
                    helper.assertTrue(vue(p.l(), id).filter(v -> v.likes() == 1 && !v.likedByMe()).isPresent(),
                            "un « j'aime » reste");
                    helper.assertTrue(EchoService.like(p.l().joueur(), UUID.randomUUID(), true) == LikeOutcome.NO_SUCH_POST,
                            "publication inconnue");
                    livre(helper).suspend(p.l().uuid(), EchoRules.FOREVER);
                    helper.assertTrue(EchoService.like(p.l().joueur(), id, true) == LikeOutcome.SUSPENDED,
                            "un compte suspendu n'aime plus");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Le fil : « Tout » de la plus récente à la plus ancienne et par pages (20 au plus) avec curseur ; « Mes
     * publications » ne rend que les miennes ; supprimer sa propre publication la retire pour tous (les autres ne le
     * peuvent pas, et reçoivent la réponse d'une publication inconnue) ; la ligne DELETED reste au journal de
     * modération avec l'auteur réel.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 400)
    public static void leFilSePageLesMiennesSeFiltrentEtSeSupprimentSeulesParLAuteur(GameTestHelper helper) {
        Paire p = paire(helper, "fil");
        Essai essai = p.essai();
        UUID[] ids = new UUID[5];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    for (int i = 0; i < 5; i++) {
                        JoueurDeTest qui = i % 2 == 0 ? p.m() : p.l();
                        EchoService.Published r = publier(helper, qui, "message " + i, null);
                        issue(helper, r, Outcome.POSTED, "message " + i);
                        ids[i] = r.id();
                    }
                    List<EchoView> tout = EchoService.page(p.m().joueur(), Feed.ALL, null, 20);
                    helper.assertTrue(tout.size() == 5 && tout.get(0).id().equals(ids[4])
                            && tout.get(4).id().equals(ids[0]), "tout, la plus récente d'abord : " + tout.size());
                    List<EchoView> p1 = EchoService.page(p.m().joueur(), Feed.ALL, null, 2);
                    List<EchoView> p2 = p1.size() < 2 ? List.of()
                            : EchoService.page(p.m().joueur(), Feed.ALL, p1.get(1).id(), 2);
                    helper.assertTrue(p1.size() == 2 && p2.size() == 2 && p1.get(0).id().equals(ids[4])
                            && p2.get(0).id().equals(ids[2]) && p2.get(1).id().equals(ids[1]),
                            "deux pages de deux, par curseur");
                    helper.assertTrue(EchoService.page(p.m().joueur(), Feed.ALL, null, 1_000).size() == 5,
                            "une page ne dépasse jamais 20");
                    helper.assertTrue(EchoService.page(p.m().joueur(), Feed.ALL, UUID.randomUUID(), 5).isEmpty(),
                            "un curseur inconnu ne rend rien");
                    List<EchoView> miennes = EchoService.page(p.m().joueur(), Feed.MINE, null, 20);
                    helper.assertTrue(miennes.size() == 3 && miennes.stream().allMatch(EchoView::mine),
                            "mes publications : " + miennes.size());
                    helper.assertTrue(!EchoService.delete(p.l().joueur(), ids[0]), "pas celle d'un autre");
                    helper.assertTrue(livre(helper).visible(ids[0]).isPresent(), "elle est restée");
                    helper.assertTrue(!EchoService.delete(p.l().joueur(), UUID.randomUUID()), "inconnue : même réponse");
                    helper.assertTrue(EchoService.like(p.l().joueur(), ids[0], true) == LikeOutcome.DONE, "un « j'aime » dessus");
                    helper.assertTrue(EchoService.delete(p.m().joueur(), ids[0]), "la sienne");
                    helper.assertTrue(livre(helper).get(ids[0]).isEmpty() && livre(helper).likeCount(ids[0]) == 0,
                            "disparue avec ses « j'aime »");
                    helper.assertTrue(EchoService.page(p.l().joueur(), Feed.ALL, null, 20).size() == 4, "plus que quatre");
                    ModerationLog.Line ligne = ModerationLog.get(serveur(helper)).recent(ModerationLog.Family.ECHO, 50)
                            .stream().filter(l -> l.target().equals(ids[0]) && l.kind() == ModerationLog.Kind.DELETED)
                            .findFirst().orElse(null);
                    helper.assertTrue(ligne != null && p.m().uuid().equals(ligne.author()) && ligne.staff() == null
                            && ligne.authorName().equals("ap_ec_fil_m"), "ligne DELETED avec l'auteur réel : " + ligne);
                    helper.assertTrue(!EchoService.delete(p.m().joueur(), ids[0]), "deux fois : plus rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Le livre écrit puis relu (la relance du monde) rend les mêmes publications, « j'aime », suspension et mentions. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 300)
    public static void leLivreSeRelitIdentique(GameTestHelper helper) {
        Paire p = paire(helper, "relu");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published r = publier(helper, p.m(), "avant la relance @ap_ec_relu_l", null);
                    issue(helper, r, Outcome.POSTED, "publication");
                    EchoService.like(p.l().joueur(), r.id(), true);
                    livre(helper).suspend(p.l().uuid(), EchoRules.FOREVER);
                    EchoBook relu = EchoBook.load(livre(helper).save(new CompoundTag()));
                    EchoPost avant = livre(helper).get(r.id()).orElse(null);
                    EchoPost apres = relu.get(r.id()).orElse(null);
                    helper.assertTrue(avant != null && apres != null && avant.equals(apres),
                            "même publication après relecture");
                    helper.assertTrue(apres != null && apres.mentions().equals(List.of(p.l().uuid())), "mention gardée");
                    helper.assertTrue(relu.likeCount(r.id()) == 1 && relu.liked(r.id(), p.l().uuid()),
                            "« j'aime » gardé");
                    helper.assertTrue(relu.suspended(p.l().uuid(), EconomyClock.now()), "« toujours » tient après relance");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot mentions : horloge qui avance
    // ---------------------------------------------------------------------------------------------

    /**
     * Les mentions : un joueur connu en ligne est annoncé (écouteur, pas de message à la connexion suivante), un absent
     * a son avis à la connexion (une seule fois), un nom inconnu et soi-même ne sont pas des mentions, cinq noms au plus
     * sont examinés ; le mentionné lit sa page « Mentions » (qui les compte comme vues).
     */
    @GameTest(template = "test/plancher", batch = LOT_MENTIONS, timeoutTicks = 400)
    public static void lesMentionsPrevienentLeJoueurConnuEtIgnorentLeReste(GameTestHelper helper) {
        Paire p = paire(helper, "men");
        Essai essai = p.essai();
        JoueurDeTest x = essai.joueur("ec_men_x");
        List<String> annonces = new ArrayList<>();
        EchoListener ecouteur = new EchoListener() {
            @Override
            public void mentioned(UUID joueur, UUID publication) {
                annonces.add(joueur + "/" + publication);
            }
        };
        ECOUTEURS.add(ecouteur);
        EchoService.addListener(ecouteur);
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published r = publier(helper, p.m(),
                            "Salut @EC_MEN_X et @ec_men_x, @personne_inconnue_9 et @ap_ec_men_m !", null);
                    issue(helper, r, Outcome.POSTED, "avec mentions");
                    EchoPost e = livre(helper).get(r.id()).orElse(null);
                    helper.assertTrue(e != null && e.mentions().equals(List.of(x.uuid())),
                            "seul le joueur connu est mentionné, ni l'inconnu ni soi-même : "
                                    + (e == null ? "?" : e.mentions().size()));
                    helper.assertTrue(e != null && e.text().contains("@personne_inconnue_9"),
                            "une mention d'un nom inconnu reste du texte");
                    helper.assertTrue(annonces.equals(List.of(x.uuid() + "/" + r.id())),
                            "l'écouteur annonce au mentionné en ligne : " + annonces.size());
                    helper.assertTrue(EchoService.unreadMentions(x.uuid(), serveur(helper)) == 1, "une mention non vue");
                    List<EchoView> mentions = EchoService.page(x.joueur(), Feed.MENTIONS, null, 20);
                    helper.assertTrue(mentions.size() == 1 && mentions.get(0).id().equals(r.id()),
                            "page Mentions de X : " + mentions.size());
                    helper.assertTrue(EchoService.unreadMentions(x.uuid(), serveur(helper)) == 0,
                            "ouvrir « Mentions » les compte comme vues");
                    helper.assertTrue(EchoService.page(p.m().joueur(), Feed.MENTIONS, null, 20).isEmpty(),
                            "M n'est pas mentionné par lui-même");
                    StringBuilder six = new StringBuilder();
                    for (int i = 1; i <= 6; i++) {
                        six.append("@ec_inconnu_").append(i).append(' ');
                    }
                    six.append("@ec_men_x");
                    EchoService.Published sixieme = publier(helper, p.m(), six.toString(), null);
                    issue(helper, sixieme, Outcome.POSTED, "six noms");
                    helper.assertTrue(livre(helper).get(sixieme.id()).map(EchoPost::mentions).filter(List::isEmpty).isPresent(),
                            "le sixième nom (le seul connu) n'est pas examiné");
                    x.quitter();
                    EchoService.Published absente = publier(helper, p.m(), "Reviens @ec_men_x", null);
                    issue(helper, absente, Outcome.POSTED, "mention d'un absent");
                    helper.assertTrue(annonces.size() == 1, "un absent n'est pas annoncé par l'écouteur");
                    EchoPost horsLigne = livre(helper).get(absente.id()).orElse(null);
                    if (serveur(helper).getProfileCache() == null && horsLigne != null && horsLigne.mentions().isEmpty()) {
                        // Le serveur de GameTest n'a pas de cache des profils : un absent n'y est pas « connu » (même
                        // limite que le jumelage). On pose alors la mention à la main pour éprouver l'avis à la connexion.
                        EchoPost avecMention = new EchoPost(horsLigne.id(), horsLigne.author(), horsLigne.authorName(),
                                horsLigne.official(), horsLigne.text(), horsLigne.photo(), horsLigne.hasThumb(),
                                horsLigne.at(), List.of(x.uuid()), horsLigne.removed());
                        livre(helper).replace(avecMention);
                        horsLigne = avecMention;
                    }
                    String etat = "mentions de la publication " + (horsLigne == null ? "?" : horsLigne.mentions().size())
                            + ", non vues " + EchoService.unreadMentions(x.uuid(), serveur(helper));
                    JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), "ec_men_x", helper.absoluteVec(ICI));
                    REJOINTS.add(revenu);
                    helper.assertTrue(revenu.messagesALaConnexion().contains(CLE_MENTIONS),
                            "avis à la connexion : " + revenu.messagesALaConnexion() + " ; " + etat);
                    helper.assertTrue(EchoService.unreadMentions(revenu.uuid(), serveur(helper)) == 1,
                            "la pastille compte la mention non vue");
                    revenu.quitter();
                    JoueurDeTest encore = JoueurDeTest.rejoindre(helper.getLevel(), "ec_men_x", helper.absoluteVec(ICI));
                    REJOINTS.add(encore);
                    helper.assertTrue(!encore.messagesALaConnexion().contains(CLE_MENTIONS),
                            "l'avis n'est dit qu'une fois : " + encore.messagesALaConnexion());
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot quota : horloge fixée à 14 h
    // ---------------------------------------------------------------------------------------------

    /**
     * Le compte « Mairie » : le maire et l'équipe publient en son nom (nom affiché « Mairie », vérifié, jamais le vrai
     * nom ni l'UUID dans ce que lit un autre), un citoyen est refusé ; trois par jour, la quatrième est refusée sans rien
     * écrire ; supprimer une officielle ne rend pas le quota ; le lendemain, trois de plus ; l'automatique ne compte pas.
     * Le journal de modération garde qui a publié.
     */
    @GameTest(template = "test/plancher", batch = LOT_QUOTA, timeoutTicks = 400)
    public static void leMaireEtLEquipePublientEnMairieTroisParJour(GameTestHelper helper) {
        Paire p = paire(helper, "mairie");
        Essai essai = p.essai();
        MinecraftServer srv = serveur(helper);
        RoleBook roles = RoleSavedData.get(srv).book();
        UUID[] ids = new UUID[3];
        long t0 = EconomyClock.now();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    int sm = session(helper, p.m());
                    int sl = session(helper, p.l());
                    issue(helper, EchoService.publish(p.m().joueur(), sm, "faux", null, true), Outcome.NOT_OFFICIAL,
                            "un citoyen");
                    roles.appointMayor(p.m().uuid());
                    int fe = reserve(essai);
                    EchoService.Published r1 = EchoService.publish(p.m().joueur(), sm, "Réunion à midi", null, true);
                    issue(helper, r1, Outcome.POSTED, "le maire en Mairie");
                    ids[0] = r1.id();
                    helper.assertTrue(fe - reserve(essai) == PhoneConfig.antennaMessageFe(), "payée comme une publication");
                    equipe(helper, p.l());
                    EchoService.Published r2 = EchoService.publish(p.l().joueur(), sl, "Coupure de courant", null, true);
                    issue(helper, r2, Outcome.POSTED, "l'équipe en Mairie");
                    ids[1] = r2.id();
                    Optional<EchoView> v = vue(p.l(), ids[0]);
                    helper.assertTrue(v.isPresent() && v.get().name().equals("Mairie") && v.get().verified()
                            && !v.get().mine(), "pour L : « Mairie » vérifiée : " + v);
                    helper.assertTrue(v.isPresent() && !tout(v.get()).contains("ap_ec_mairie_m")
                            && !tout(v.get()).contains(p.m().uuid().toString()), "ni le nom ni l'UUID du maire");
                    helper.assertTrue(vue(p.m(), ids[0]).filter(EchoView::mine).isPresent(),
                            "l'auteur reconnaît la sienne");
                    ModerationLog.Line ligne = ModerationLog.get(srv).recent(ModerationLog.Family.ECHO, 50).stream()
                            .filter(l -> l.target().equals(ids[0]) && l.kind() == ModerationLog.Kind.OFFICIAL_POSTED)
                            .findFirst().orElse(null);
                    helper.assertTrue(ligne != null && p.m().uuid().equals(ligne.author()), "journal : " + ligne);
                    EchoService.Published r3 = EchoService.publish(p.m().joueur(), sm, "Marché samedi", null, true);
                    issue(helper, r3, Outcome.POSTED, "la troisième du jour");
                    ids[2] = r3.id();
                    int taille = livre(helper).size();
                    fe = reserve(essai);
                    issue(helper, EchoService.publish(p.m().joueur(), sm, "quatrième", null, true), Outcome.OFFICIAL_LIMIT,
                            "la quatrième du jour");
                    helper.assertTrue(livre(helper).size() == taille && reserve(essai) == fe,
                            "la quatrième n'écrit ni ne paie");
                    helper.assertTrue(EchoService.delete(p.m().joueur(), ids[2]), "supprimée par son auteur");
                    issue(helper, EchoService.publish(p.m().joueur(), sm, "quatrième bis", null, true),
                            Outcome.OFFICIAL_LIMIT, "supprimer ne rend pas le quota");
                    issue(helper, EchoService.publish(p.m().joueur(), sm, "en mon nom", null, false), Outcome.POSTED,
                            "ordinaire : le quota officiel ne la touche pas");
                    helper.assertTrue(EchoService.publishOfficial(srv, "Taxe levée", EchoService.Origin.AUTOMATIC).isPresent(),
                            "publication automatique");
                    helper.assertTrue(EchoService.publishOfficial(srv, "   ", EchoService.Origin.AUTOMATIC).isEmpty(),
                            "texte vide refusé");
                    issue(helper, EchoService.publish(p.l().joueur(), sl, "l'équipe, quatrième", null, true),
                            Outcome.OFFICIAL_LIMIT, "le compte du jour est commun au maire et à l'équipe");
                    EconomyClock.setClock(() -> t0 + EchoRules.DAY);
                    issue(helper, EchoService.publish(p.l().joueur(), sl, "le lendemain", null, true), Outcome.POSTED,
                            "un nouveau jour");
                    EconomyClock.setClock(() -> t0);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Une suspension à durée : refusée jusqu'à l'instant de fin, puis levée d'elle-même ; « toujours » tient ; la levée rend la parole. */
    @GameTest(template = "test/plancher", batch = LOT_QUOTA, timeoutTicks = 300)
    public static void uneSuspensionADureeSeLeveALHeureDite(GameTestHelper helper) {
        Paire p = paire(helper, "susp");
        Essai essai = p.essai();
        long t0 = EconomyClock.now();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    livre(helper).suspend(p.m().uuid(), EchoRules.suspensionUntil(t0, 2));
                    issue(helper, publier(helper, p.m(), "muet", null), Outcome.SUSPENDED, "pendant la suspension");
                    EconomyClock.setClock(() -> t0 + 2 * 3_600_000L - 1);
                    issue(helper, publier(helper, p.m(), "muet", null), Outcome.SUSPENDED, "une milliseconde avant la fin");
                    EconomyClock.setClock(() -> t0 + 2 * 3_600_000L);
                    issue(helper, publier(helper, p.m(), "libre", null), Outcome.POSTED, "à l'heure dite");
                    livre(helper).suspend(p.m().uuid(), EchoRules.FOREVER);
                    EconomyClock.setClock(() -> t0 + 400L * EchoRules.DAY);
                    issue(helper, publier(helper, p.m(), "muet", null), Outcome.SUSPENDED, "« toujours » tient");
                    helper.assertTrue(livre(helper).lift(p.m().uuid()), "levée par l'équipe");
                    issue(helper, publier(helper, p.m(), "enfin", null), Outcome.POSTED, "après la levée");
                    EconomyClock.setClock(() -> t0);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** La purge : les publications de plus de 30 jours tombent, les récentes restent ; l'écouteur le sait. */
    @GameTest(template = "test/plancher", batch = LOT_QUOTA, timeoutTicks = 300)
    public static void laPurgeFaitTomberLesPublicationsPerimees(GameTestHelper helper) {
        Paire p = paire(helper, "purge");
        Essai essai = p.essai();
        long t0 = EconomyClock.now();
        UUID[] ids = new UUID[2];
        List<UUID> tombees = new ArrayList<>();
        EchoListener ecouteur = new EchoListener() {
            @Override
            public void postRemoved(UUID publication) {
                tombees.add(publication);
            }
        };
        ECOUTEURS.add(ecouteur);
        EchoService.addListener(ecouteur);
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published ancienne = publier(helper, p.m(), "vieille", null);
                    issue(helper, ancienne, Outcome.POSTED, "ancienne");
                    ids[0] = ancienne.id();
                    int jours = PhoneConfig.echoKeepDays();
                    EconomyClock.setClock(() -> t0 + jours * EchoRules.DAY);
                    EchoService.Published recente = publier(helper, p.m(), "récente", null);
                    issue(helper, recente, Outcome.POSTED, "récente");
                    ids[1] = recente.id();
                    helper.assertTrue(EchoService.purge(serveur(helper)) == 0, "30 jours exactement : rien ne tombe");
                    EconomyClock.setClock(() -> t0 + jours * EchoRules.DAY + 1);
                    int n = EchoService.purge(serveur(helper));
                    // Les essais du lot partagent le livre : d'autres publications du jour ont aussi vieilli.
                    helper.assertTrue(n >= 1 && livre(helper).get(ids[0]).isEmpty() && livre(helper).get(ids[1]).isPresent(),
                            "la vieille tombe, la récente reste : " + n);
                    helper.assertTrue(tombees.contains(ids[0]) && !tombees.contains(ids[1]),
                            "l'écouteur est prévenu de la chute de la vieille seule");
                    EconomyClock.setClock(() -> t0);
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot balayage
    // ---------------------------------------------------------------------------------------------

    /**
     * Une publication retient sa photo au balayage (même sortie de la galerie) ; supprimée, elle ne la retient plus : la
     * photo est balayée (entrée partie).
     */
    @GameTest(template = "test/plancher", batch = LOT_BALAYAGE, timeoutTicks = 600)
    public static void uneSuppressionLibereLaPhotoAuBalayage(GameTestHelper helper) {
        Paire p = paire(helper, "bal");
        Essai essai = p.essai();
        MinecraftServer srv = serveur(helper);
        UUID[] photo = new UUID[1];
        UUID[] post = new UUID[1];
        int[] balayees = {-1};
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    photo[0] = deposer(helper, p.m(), p.phoneM(), 7, true);
                    EchoService.Published r = publier(helper, p.m(), "garde ma photo", photo[0]);
                    issue(helper, r, Outcome.POSTED, "avec photo");
                    post[0] = r.id();
                    vieillir(helper, photo[0]);
                    PhoneGallery.get(srv).remove(telephone(p.phoneM()), photo[0]);
                    balayees[0] = -1;
                    PhotoStore.sweep(srv, n -> balayees[0] = n);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees[0] >= 0, "balayage pas fini"))
                .thenExecute(() -> {
                    helper.assertTrue(PhotoStore.engine(srv).index().get(photo[0]).filter(PhotoIndex.Entry::live).isPresent(),
                            "la publication retient sa photo");
                    helper.assertTrue(EchoService.delete(p.m().joueur(), post[0]), "suppression");
                    balayees[0] = -1;
                    PhotoStore.sweep(srv, n -> balayees[0] = n);
                })
                .thenWaitUntil(() -> helper.assertTrue(balayees[0] >= 1, "balayage pas fini ou rien de supprimé : " + balayees[0]))
                .thenExecute(() -> {
                    helper.assertTrue(PhotoStore.engine(srv).index().get(photo[0]).isEmpty(), "photo balayée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Vieillit une photo au-delà de la grâce du balayage, sans toucher à l'horloge. */
    private static void vieillir(GameTestHelper helper, UUID id) {
        PhotoStore.Engine moteur = PhotoStore.engine(serveur(helper));
        PhotoIndex.Entry e = moteur.index().get(id).orElse(null);
        helper.assertTrue(e != null, "la photo à vieillir est à l'index");
        if (e != null) {
            moteur.index().remove(id);
            moteur.index().add(new PhotoIndex.Entry(id, e.author(), e.authorName(), e.phoneId(),
                    EconomyClock.now() - 2 * PhotoRules.SWEEP_GRACE_MILLIS, e.bytes(), false, null));
        }
    }
}
