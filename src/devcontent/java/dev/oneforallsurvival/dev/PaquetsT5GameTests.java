package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneHomeView;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.apps.AdsBook;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.apps.NotesBook;
import dev.oneforallsurvival.phone.apps.NotesService;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.EchoService.Feed;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreService;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les paquets d'Écho, d'Ombre et de l'App Store (lot T5, tâche 8), joués de bout en bout : chaque geste part encodé
 * comme du client ({@link JoueurDeTest#envoyer}) et chaque état est lu depuis les octets réellement envoyés.
 *
 * <p>Lots : {@code telephone_t5_paquets} (les gestes, les bornes, l'accueil, la vignette, l'anonymat d'Ombre),
 * {@code telephone_t5_paquets_avis} (l'avis de suspension d'Écho). Les publications d'Écho et le catalogue sont communs
 * au monde : un essai ne juge que ce qui porte ses identifiants ; un seul essai publie au catalogue.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PaquetsT5GameTests {

    static final String LOT = "telephone_t5_paquets";
    static final String LOT_AVIS = "telephone_t5_paquets_avis";
    private static final String AVIS = "message.oneforallsurvival.echo.suspended_notice";
    private static final String AVIS_SANS_FIN = "message.oneforallsurvival.echo.suspended_notice_forever";

    private PaquetsT5GameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_AVIS)
    public static void avantAvis(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_AVIS)
    public static void apresAvis(ServerLevel level) {
        demonter(level);
    }

    private static void monter(ServerLevel level) {
        EchoGameTests.monter(level);
        OmbreGameTests.monter(level);
        AppStoreGameTests.monter(level);
        viderAnnonces(level);
    }

    private static void demonter(ServerLevel level) {
        viderAnnonces(level);
        AppStoreGameTests.demonter(level);
        OmbreGameTests.demonter(level);
        EchoGameTests.demonter(level);
    }

    private static void viderAnnonces(ServerLevel level) {
        AdsService.resetThrottles();
        AdsBook livre = AdsBook.get(level.getServer());
        for (AdsBook.Ad annonce : livre.page(a -> true, null, Integer.MAX_VALUE)) {
            livre.remove(annonce.id());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, prefixe);
    }

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    private static UUID telephone(Paire p, JoueurDeTest j) {
        return EchoGameTests.telephone(j == p.m() ? p.phoneM() : p.phoneL());
    }

    private static void ouvrir(GameTestHelper helper, Paire p) {
        AppelPaquetsGameTests.deverrouille(helper, p.m());
        AppelPaquetsGameTests.deverrouille(helper, p.l());
        vider(p.m());
        vider(p.l());
    }

    private static void vider(JoueurDeTest j) {
        j.etatsEchoRecus();
        j.etatsOmbreRecus();
        j.octetsOmbreRecus();
        j.etatsStoreRecus();
        j.etatsMediaRecus();
        j.etatsTelephoneRecus();
        j.composantsRecus();
    }

    /** Un geste du client, frein oublié avant (les essais enchaînent dans le même tic). */
    private static void geste(GameTestHelper helper, JoueurDeTest j, Object paquet) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        j.envoyer(paquet);
    }

    private static <T> T seul(GameTestHelper helper, List<?> recus, Class<T> genre, String quand) {
        List<T> trouves = recus.stream().filter(genre::isInstance).map(genre::cast).toList();
        helper.assertTrue(trouves.size() == 1,
                quand + " : un " + genre.getSimpleName() + " attendu, vu " + trouves.size() + " sur " + recus.size());
        return trouves.get(0);
    }

    private static List<PhoneEchoStatePacket.Body> echo(JoueurDeTest j) {
        return j.etatsEchoRecus().stream().map(PhoneEchoStatePacket::body).toList();
    }

    private static List<PhoneShadowStatePacket.Body> ombre(JoueurDeTest j) {
        return j.etatsOmbreRecus().stream().map(PhoneShadowStatePacket::body).toList();
    }

    private static List<PhoneStoreStatePacket.Body> boutique(JoueurDeTest j) {
        return j.etatsStoreRecus().stream().map(PhoneStoreStatePacket::body).toList();
    }

    private static long publications(GameTestHelper helper, JoueurDeTest auteur) {
        return EchoGameTests.livre(helper).all().stream().filter(p -> p.author().equals(auteur.uuid())).count();
    }

    private static PhoneHomeView accueil(GameTestHelper helper, JoueurDeTest j, String quand) {
        List<PhoneStatePacket> recus = j.etatsTelephoneRecus();
        helper.assertTrue(!recus.isEmpty(), quand + " : aucun état du téléphone reçu");
        return recus.get(recus.size() - 1).home();
    }

    /** Un paquet du mod écrit à la main (numéro puis corps), tel qu'un client trafiqué l'enverrait. */
    private static void brut(JoueurDeTest j, int numero, Consumer<FriendlyByteBuf> corps) {
        FriendlyByteBuf donnees = new FriendlyByteBuf(Unpooled.buffer());
        donnees.writeByte(numero);
        corps.accept(donnees);
        try {
            j.envoyerVanille(new ServerboundCustomPayloadPacket(BenchNetwork.CHANNEL_ID, donnees),
                    ServerboundCustomPayloadPacket::new);
        } catch (RuntimeException e) {
            // Le refus à la lecture peut remonter jusqu'à l'envoi : ce qui compte est que rien n'est écrit.
        }
    }

    /** La lecture du serveur refuse-t-elle ce corps ? */
    private static void refuseALaLecture(GameTestHelper helper, Consumer<FriendlyByteBuf> corps,
            Function<FriendlyByteBuf, Object> lecture, String quoi) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            corps.accept(buf);
            lecture.apply(buf);
            helper.fail(quoi + " : accepté à la lecture");
        } catch (DecoderException e) {
            // Attendu.
        } finally {
            buf.release();
        }
    }

    private static void echoBrut(FriendlyByteBuf b, int session, String texte) {
        b.writeVarInt(session);
        b.writeByte(PhoneEchoActionPacket.Action.POST.ordinal());
        b.writeByte(Feed.ALL.ordinal());
        b.writeBoolean(false);
        b.writeUtf(texte, 32_000);
        b.writeBoolean(false);
        b.writeBoolean(false);
    }

    private static void ombreBrut(FriendlyByteBuf b, int session, String pseudo) {
        b.writeVarInt(session);
        b.writeByte(PhoneShadowActionPacket.Action.PSEUDO.ordinal());
        b.writeUtf("", 32_000);
        b.writeUtf(pseudo, 32_000);
        b.writeBoolean(false);
    }

    private static void noteBrute(FriendlyByteBuf b, int session, String texte, int morceau, int morceaux) {
        b.writeVarInt(session);
        b.writeByte(PhoneStoreActionPacket.Action.NOTES_SAVE.ordinal());
        b.writeBoolean(false);
        b.writeLong(0L);
        b.writeBoolean(false);
        b.writeUtf("", 32_000);
        b.writeUtf(texte, 32_000);
        b.writeUtf("", 32_000);
        b.writeByte(morceau);
        b.writeByte(morceaux);
    }

    private static int notes(GameTestHelper helper, JoueurDeTest j) {
        return NotesService.list(j.joueur(), session(helper, j)).notes().size();
    }

    private static List<Component> avis(JoueurDeTest j) {
        return j.composantsRecus().stream()
                .filter(c -> c.getContents() instanceof TranslatableContents t
                        && (t.getKey().equals(AVIS) || t.getKey().equals(AVIS_SANS_FIN)))
                .toList();
    }

    // ---------------------------------------------------------------------------------------------
    // Écho
    // ---------------------------------------------------------------------------------------------

    /**
     * Publier, lire la page, mentionner (pastille et accueil), aimer et supprimer par paquets : l'auteur reçoit l'issue
     * avec la publication, l'autre écran apprend la suppression ; lire ne consomme pas le frein, un geste qui écrit si.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void echoParPaquetsPublierLireAimerSupprimer(GameTestHelper helper) {
        Paire p = paire(helper, "t8e");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    String nomDeL = p.l().joueur().getGameProfile().getName();
                    geste(helper, p.m(), PhoneEchoActionPacket.post(session(helper, p.m()), "salut @" + nomDeL, null,
                            false));
                    PhoneEchoStatePacket.Outcome publie = seul(helper, echo(p.m()), PhoneEchoStatePacket.Outcome.class,
                            "publier");
                    helper.assertTrue(publie.issue() == PhoneEchoStatePacket.Issue.OK && publie.view().size() == 1,
                            "publiée avec sa vue : " + publie.issue());
                    UUID post = publie.post();
                    PhoneEchoStatePacket.Badge pastille = seul(helper, echo(p.l()), PhoneEchoStatePacket.Badge.class,
                            "mention");
                    helper.assertTrue(pastille.unread() == 1, "pastille : " + pastille.unread());
                    PhoneService.refresh(p.l().joueur());
                    helper.assertTrue(accueil(helper, p.l(), "accueil").echoUnread() == 1, "pastille à l'accueil");

                    // Deux lectures dans le même tic, sans oublier le frein : les deux répondent.
                    p.l().envoyer(PhoneEchoActionPacket.page(session(helper, p.l()), Feed.ALL, null));
                    p.l().envoyer(PhoneEchoActionPacket.page(session(helper, p.l()), Feed.ALL, null));
                    List<PhoneEchoStatePacket.Body> pages = echo(p.l());
                    helper.assertTrue(pages.size() == 2 && pages.stream().allMatch(b -> b
                            instanceof PhoneEchoStatePacket.Page page && page.issue() == PhoneEchoStatePacket.Issue.OK
                            && page.posts().stream().anyMatch(v -> v.id().equals(post))),
                            "deux pages avec la publication : " + pages.size());

                    geste(helper, p.l(), PhoneEchoActionPacket.like(session(helper, p.l()), post));
                    PhoneEchoStatePacket.Outcome aime = seul(helper, echo(p.l()), PhoneEchoStatePacket.Outcome.class,
                            "aimer");
                    helper.assertTrue(aime.issue() == PhoneEchoStatePacket.Issue.OK && aime.view().size() == 1
                            && aime.view().get(0).likes() == 1, "un j'aime : " + aime.issue());
                    // Sous le frein : le geste suivant du même tic est ignoré, rien n'est répondu ni changé.
                    p.l().envoyer(PhoneEchoActionPacket.unlike(session(helper, p.l()), post));
                    helper.assertTrue(echo(p.l()).isEmpty(), "geste freiné sans réponse");
                    geste(helper, p.l(), PhoneEchoActionPacket.unlike(session(helper, p.l()), post));
                    PhoneEchoStatePacket.Outcome retire = seul(helper, echo(p.l()), PhoneEchoStatePacket.Outcome.class,
                            "retirer le j'aime");
                    helper.assertTrue(retire.issue() == PhoneEchoStatePacket.Issue.OK
                            && retire.view().get(0).likes() == 0, "plus de j'aime");
                    geste(helper, p.l(), PhoneEchoActionPacket.delete(session(helper, p.l()), post));
                    helper.assertTrue(seul(helper, echo(p.l()), PhoneEchoStatePacket.Outcome.class, "supprimer d'un autre")
                            .issue() == PhoneEchoStatePacket.Issue.NO_SUCH_POST, "on ne supprime pas celle d'un autre");
                    geste(helper, p.m(), PhoneEchoActionPacket.delete(session(helper, p.m()), post));
                    helper.assertTrue(seul(helper, echo(p.m()), PhoneEchoStatePacket.Outcome.class, "supprimer")
                            .issue() == PhoneEchoStatePacket.Issue.OK, "supprimée");
                    helper.assertTrue(seul(helper, echo(p.l()), PhoneEchoStatePacket.Removed.class, "écran ouvert")
                            .post().equals(post), "l'autre écran apprend la suppression");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Sans réseau, lire, aimer et supprimer sont refusés sans rien changer ; un numéro de session périmé et un écran
     * verrouillé ne reçoivent rien et n'écrivent rien.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void echoSansReseauVerrouilleOuSessionPerimeeNeChangeRien(GameTestHelper helper) {
        Paire p = paire(helper, "t8r");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    geste(helper, p.m(), PhoneEchoActionPacket.post(session(helper, p.m()), "à garder", null, false));
                    UUID post = seul(helper, echo(p.m()), PhoneEchoStatePacket.Outcome.class, "publier").post();
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    geste(helper, p.m(), PhoneEchoActionPacket.page(session(helper, p.m()), Feed.ALL, null));
                    PhoneEchoStatePacket.Page page = seul(helper, echo(p.m()), PhoneEchoStatePacket.Page.class,
                            "page hors réseau");
                    helper.assertTrue(page.issue() == PhoneEchoStatePacket.Issue.NO_NETWORK && page.posts().isEmpty(),
                            "page refusée : " + page.issue());
                    for (PhoneEchoActionPacket paquet : List.of(
                            PhoneEchoActionPacket.like(session(helper, p.m()), post),
                            PhoneEchoActionPacket.delete(session(helper, p.m()), post))) {
                        geste(helper, p.m(), paquet);
                        PhoneEchoStatePacket.Outcome refus = seul(helper, echo(p.m()), PhoneEchoStatePacket.Outcome.class,
                                "hors réseau");
                        helper.assertTrue(refus.issue() == PhoneEchoStatePacket.Issue.NO_NETWORK
                                && refus.view().isEmpty(), "refus sans la publication : " + refus.issue());
                    }
                    helper.assertTrue(EchoGameTests.livre(helper).get(post).filter(x -> !x.removed()).isPresent()
                            && !EchoGameTests.livre(helper).liked(post, p.m().uuid()), "rien n'a changé");
                    essai.placer(p.m(), AppelGameTests.A, 0);

                    geste(helper, p.m(), PhoneEchoActionPacket.post(session(helper, p.m()) + 1, "périmé", null, false));
                    helper.assertTrue(echo(p.m()).isEmpty() && publications(helper, p.m()) == 1, "session périmée");
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.CLOSE, "");
                    AppelPaquetsGameTests.ouvrir(helper, p.m());
                    vider(p.m());
                    geste(helper, p.m(), PhoneEchoActionPacket.post(session(helper, p.m()), "verrouillé", null, false));
                    geste(helper, p.m(), PhoneEchoActionPacket.page(session(helper, p.m()), Feed.ALL, null));
                    geste(helper, p.m(), PhoneEchoActionPacket.delete(session(helper, p.m()), post));
                    helper.assertTrue(echo(p.m()).isEmpty() && publications(helper, p.m()) == 1
                            && EchoGameTests.livre(helper).get(post).filter(x -> !x.removed()).isPresent(),
                            "un écran verrouillé ne reçoit ni n'écrit rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Une vignette d'Écho se demande par paquet : un lecteur qui n'a pas la photo en galerie en reçoit les morceaux,
     * marqués vignette ; une photo inconnue répond « introuvable », marqué vignette aussi.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 600)
    public static void laVignetteDEchoSeDemandeParPaquet(GameTestHelper helper) {
        Paire p = paire(helper, "t8v");
        Essai essai = p.essai();
        UUID[] ids = new UUID[2];
        List<PhoneMediaStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    ids[0] = EchoGameTests.deposer(helper, p.m(), p.phoneM(), 7, true);
                    EchoService.Published publie = EchoGameTests.publier(helper, p.m(), "une image", ids[0]);
                    ids[1] = publie.id();
                    helper.assertTrue(ids[1] != null, "publiée : " + publie.outcome());
                })
                .thenWaitUntil(() -> helper.assertTrue(EchoGameTests.vignettePrete(helper, ids[1]), "vignette prête"))
                .thenExecute(() -> {
                    vider(p.l());
                    geste(helper, p.l(), PhoneMediaUploadPacket.fetchThumb(session(helper, p.l()), ids[0]));
                })
                .thenWaitUntil(() -> {
                    recus.addAll(p.l().etatsMediaRecus());
                    helper.assertTrue(!recus.isEmpty()
                            && recus.get(recus.size() - 1).index() + 1 >= recus.get(recus.size() - 1).total(),
                            "vignette reçue en entier");
                })
                .thenExecute(() -> {
                    ByteArrayOutputStream octets = new ByteArrayOutputStream();
                    for (PhoneMediaStatePacket morceau : recus) {
                        helper.assertTrue(morceau.kind() == PhoneMediaStatePacket.Kind.PART && morceau.thumb()
                                && morceau.photo().equals(ids[0]), "morceau de vignette : " + morceau);
                        octets.writeBytes(morceau.data());
                    }
                    byte[] jpeg = octets.toByteArray();
                    helper.assertTrue(jpeg.length > 3 && (jpeg[0] & 0xFF) == 0xFF && (jpeg[1] & 0xFF) == 0xD8,
                            "un JPEG : " + jpeg.length);
                    recus.clear();
                    geste(helper, p.l(), PhoneMediaUploadPacket.fetchThumb(session(helper, p.l()), UUID.randomUUID()));
                })
                .thenWaitUntil(() -> {
                    recus.addAll(p.l().etatsMediaRecus());
                    helper.assertTrue(!recus.isEmpty(), "réponse à la photo inconnue");
                })
                .thenExecute(() -> {
                    helper.assertTrue(recus.size() == 1 && recus.get(0).kind() == PhoneMediaStatePacket.Kind.MISSING
                            && recus.get(0).thumb(), "introuvable, vignette : " + recus);
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Ombre
    // ---------------------------------------------------------------------------------------------

    /**
     * Tout Ombre par paquets : pseudo, rejoindre, écrire, pastille et accueil du lecteur, lecture du canal, message
     * retiré par l'équipe. Les octets des états reçus par le lecteur ne portent ni l'UUID de l'auteur, ni son nom, ni
     * son {@code phone_id} ; prendre son nom répond comme un pseudo pris ; un écran fermé ne reçoit rien.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void ombreParPaquetsSansRienDeLAuteurDansLesOctets(GameTestHelper helper) {
        Paire p = paire(helper, "t8o");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("t8o_chef");
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    String nomDeM = p.m().joueur().getGameProfile().getName();
                    String canal = "Paquets canal";
                    geste(helper, p.m(), PhoneShadowActionPacket.pseudo(session(helper, p.m()), "Paquet_M"));
                    PhoneShadowStatePacket.Home accueilM = seul(helper, ombre(p.m()), PhoneShadowStatePacket.Home.class,
                            "pseudo de M");
                    helper.assertTrue(accueilM.pseudo().equals("Paquet_M"), "accueil de M");
                    geste(helper, p.m(), PhoneShadowActionPacket.join(session(helper, p.m()), canal));
                    helper.assertTrue(seul(helper, ombre(p.m()), PhoneShadowStatePacket.Outcome.class, "M rejoint").issue()
                            == PhoneShadowStatePacket.Issue.OK, "M rejoint");

                    List<byte[]> recus = new ArrayList<>();
                    for (String pris : new String[] {nomDeM, "paquet_m"}) {
                        geste(helper, p.l(), PhoneShadowActionPacket.pseudo(session(helper, p.l()), pris));
                        PhoneShadowStatePacket.Outcome refus = seul(helper, ombre(p.l()),
                                PhoneShadowStatePacket.Outcome.class, "pseudo refusé");
                        helper.assertTrue(refus.issue() == PhoneShadowStatePacket.Issue.UNAVAILABLE
                                && refus.name().isEmpty() && refus.key().isEmpty(), "même réponse : " + refus.issue());
                    }
                    p.l().octetsOmbreRecus();
                    geste(helper, p.l(), PhoneShadowActionPacket.pseudo(session(helper, p.l()), "Paquet_L"));
                    geste(helper, p.l(), PhoneShadowActionPacket.join(session(helper, p.l()), canal.toUpperCase()));
                    ombre(p.l());

                    geste(helper, p.m(), PhoneShadowActionPacket.send(session(helper, p.m()), canal, "message secret"));
                    List<PhoneShadowStatePacket.Body> chezM = ombre(p.m());
                    PhoneShadowStatePacket.Outcome envoye = seul(helper, chezM, PhoneShadowStatePacket.Outcome.class,
                            "écrire");
                    helper.assertTrue(envoye.issue() == PhoneShadowStatePacket.Issue.OK && envoye.message() != null
                            && chezM.size() == 1, "envoyé, sans pastille pour l'auteur : " + chezM.size());
                    PhoneShadowStatePacket.New neuf = seul(helper, ombre(p.l()), PhoneShadowStatePacket.New.class,
                            "pastille chez L");
                    PhoneService.refresh(p.l().joueur());
                    helper.assertTrue(accueil(helper, p.l(), "accueil de L").shadowNew(), "pastille à l'accueil");
                    // Lire l'accueil d'Ombre puis le canal, dans le même tic et sans oublier le frein : lire n'est pas freiné.
                    p.l().envoyer(PhoneShadowActionPacket.home(session(helper, p.l())));
                    p.l().envoyer(PhoneShadowActionPacket.open(session(helper, p.l()), canal, null));
                    List<PhoneShadowStatePacket.Body> lus = ombre(p.l());
                    PhoneShadowStatePacket.Home accueilL = seul(helper, lus, PhoneShadowStatePacket.Home.class, "accueil");
                    helper.assertTrue(accueilL.channels().size() == 1 && accueilL.channels().get(0).fresh()
                            && accueilL.channels().get(0).key().equals(neuf.key()), "canal marqué neuf");
                    PhoneShadowStatePacket.Channel fil = seul(helper, lus, PhoneShadowStatePacket.Channel.class, "canal");
                    helper.assertTrue(fil.issue() == PhoneShadowStatePacket.Issue.OK && fil.messages().size() == 1
                            && fil.messages().get(0).pseudo().equals("Paquet_M") && !fil.messages().get(0).mine()
                            && fil.messages().get(0).atMinute() % 60_000L == 0, "le message, à la minute, sous pseudo");
                    PhoneService.refresh(p.l().joueur());
                    helper.assertTrue(!accueil(helper, p.l(), "après lecture").shadowNew(), "pastille éteinte");

                    GameProfile profil = chef.joueur().getGameProfile();
                    int fait = serveur(helper).getCommands().performPrefixedCommand(
                            chef.joueur().createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                            "phone ombre retirer " + envoye.message());
                    helper.assertTrue(fait == 1, "retrait par " + (profil == null ? "?" : "l'équipe") + " : " + fait);
                    helper.assertTrue(seul(helper, ombre(p.l()), PhoneShadowStatePacket.Removed.class, "retrait")
                            .message().equals(envoye.message()), "L apprend le retrait");

                    recus.addAll(p.l().octetsOmbreRecus());
                    helper.assertTrue(recus.size() >= 5, "témoin : les octets reçus par L sont gardés : " + recus.size());
                    ByteArrayOutputStream tout = new ByteArrayOutputStream();
                    recus.forEach(tout::writeBytes);
                    helper.assertTrue(new String(tout.toByteArray(), java.nio.charset.StandardCharsets.UTF_8)
                            .contains("message secret"), "témoin : le texte y est bien");
                    ConfidentialiteOmbreGameTests.chercher(helper, tout.toByteArray(), "paquets reçus par L",
                            p.m().uuid(), nomDeM, telephone(p, p.m()));

                    // Écran fermé : ni pastille poussée ni autre état.
                    AppelPaquetsGameTests.ecran(helper, p.l(), PhoneActionPacket.Action.CLOSE, "");
                    vider(p.l());
                    geste(helper, p.m(), PhoneShadowActionPacket.send(session(helper, p.m()), canal, "encore"));
                    helper.assertTrue(ombre(p.l()).isEmpty(), "rien à un écran fermé");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Hors bornes
    // ---------------------------------------------------------------------------------------------

    /**
     * Un client trafiqué qui dépasse une borne est refusé à la lecture : rien n'est écrit. Chaque forme écrite à la main
     * est d'abord prouvée juste (le même paquet dans les bornes écrit bien) ; un joueur par envoi hors bornes.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unPaquetHorsBornesEstRefuseALaLectureSansRienEcrire(GameTestHelper helper) {
        Paire p = paire(helper, "t8h");
        Essai essai = p.essai();
        JoueurDeTest k = essai.joueur("t8h_k");
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    essai.ligne(essai.registre().byName("Ap t8h Mairie").orElseThrow(
                            () -> new AssertionError("opérateur de l'essai introuvable")), k);
                    essai.placer(k, AppelGameTests.A, 0);
                    ouvrir(helper, p);
                    AppelPaquetsGameTests.deverrouille(helper, k);
                    PhoneApps.get(serveur(helper)).install(telephone(p, p.m()), StoreApp.NOTES, true);

                    // Témoins : les trois formes écrites à la main, dans les bornes, sont comprises.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    brut(p.m(), BenchNetwork.ID_PHONE_ECHO_ACTION, b -> echoBrut(b, session(helper, p.m()), "témoin"));
                    helper.assertTrue(publications(helper, p.m()) == 1, "témoin Écho");
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    brut(p.m(), BenchNetwork.ID_PHONE_STORE_ACTION,
                            b -> noteBrute(b, session(helper, p.m()), "témoin", 0, 1));
                    helper.assertTrue(notes(helper, p.m()) == 1, "témoin Notes");
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    brut(p.m(), BenchNetwork.ID_PHONE_SHADOW_ACTION,
                            b -> ombreBrut(b, session(helper, p.m()), "Brut_M"));
                    helper.assertTrue(OmbreGameTests.livre(helper).pseudoOf(telephone(p, p.m())).isPresent(),
                            "témoin Ombre");

                    UUID telM = telephone(p, p.m());
                    int sm = session(helper, p.m());
                    int sl = session(helper, p.l());
                    int sk = session(helper, k);
                    Consumer<FriendlyByteBuf> echoLong = b -> echoBrut(b, sl,
                            "x".repeat(PhoneEchoActionPacket.MAX_TEXT + 1));
                    Consumer<FriendlyByteBuf> pseudoLong = b -> ombreBrut(b, sk,
                            "x".repeat(PhoneShadowActionPacket.MAX_TEXT + 1));
                    Consumer<FriendlyByteBuf> tropDeMorceaux = b -> noteBrute(b, sm, "trop de morceaux", 0,
                            PhoneStoreActionPacket.MAX_PARTS + 1);
                    refuseALaLecture(helper, echoLong, PhoneEchoActionPacket::decode, "texte d'Écho trop long");
                    refuseALaLecture(helper, pseudoLong, PhoneShadowActionPacket::decode, "pseudo trop long");
                    refuseALaLecture(helper, tropDeMorceaux, PhoneStoreActionPacket::decode, "trop de morceaux");
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    brut(p.l(), BenchNetwork.ID_PHONE_ECHO_ACTION, echoLong);
                    helper.assertTrue(publications(helper, p.l()) == 0, "texte d'Écho trop long : rien d'écrit");
                    AppelPaquetsGameTests.oublierFrein(helper, k.uuid());
                    UUID telK = EchoGameTests.telephone(k.joueur().getMainHandItem());
                    brut(k, BenchNetwork.ID_PHONE_SHADOW_ACTION, pseudoLong);
                    helper.assertTrue(OmbreGameTests.livre(helper).pseudoOf(telK).isEmpty(),
                            "pseudo trop long : rien d'écrit");
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    brut(p.m(), BenchNetwork.ID_PHONE_STORE_ACTION, tropDeMorceaux);
                    helper.assertTrue(NotesBook.get(serveur(helper)).count(telM) == 1,
                            "trop de morceaux : rien d'écrit");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // App Store et applis
    // ---------------------------------------------------------------------------------------------

    /**
     * Catalogue, achat, désinstallation et réinstallation par paquets : l'accueil montre l'appli aussitôt, chaque
     * téléchargement retire {@code antennaDownloadFe} une fois à l'antenne, la réinstallation ne coûte aucune pièce.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lAppStoreParPaquetsMetLAccueilAJourEtPaieLeTelechargement(GameTestHelper helper) {
        Paire p = paire(helper, "t8s");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    helper.assertTrue(StoreService.publish(serveur(helper), StoreApp.NOTES, 7, UUID.randomUUID())
                            != StoreService.Publish.BAD_PRICE, "publication au catalogue");
                    PlayerCoins.receiveLoose(p.m().joueur(), Coin.SILVER, 1);
                    geste(helper, p.m(), PhoneStoreActionPacket.catalogue(session(helper, p.m())));
                    PhoneStoreStatePacket.Catalogue vitrine = seul(helper, boutique(p.m()),
                            PhoneStoreStatePacket.Catalogue.class, "catalogue");
                    helper.assertTrue(vitrine.issue() == PhoneStoreStatePacket.Issue.OK && vitrine.apps().stream()
                            .anyMatch(a -> a.app() == StoreApp.NOTES && a.price() == 7 && !a.installed()),
                            "Notes à 7, non installée : " + vitrine);
                    helper.assertTrue(PhoneConfig.antennaDownloadFe() > 0, "témoin : le téléchargement coûte");
                    for (boolean premier : new boolean[] {true, false}) {
                        int avant = OmbreGameTests.reserve(essai);
                        p.m().etatsTelephoneRecus();
                        geste(helper, p.m(), PhoneStoreActionPacket.buy(session(helper, p.m()), "notes", 7));
                        PhoneStoreStatePacket.Outcome achat = seul(helper, boutique(p.m()),
                                PhoneStoreStatePacket.Outcome.class, "achat");
                        helper.assertTrue(achat.issue() == PhoneStoreStatePacket.Issue.OK && achat.app().equals("notes"),
                                (premier ? "achat : " : "réinstallation : ") + achat.issue());
                        helper.assertTrue(avant - OmbreGameTests.reserve(essai) == PhoneConfig.antennaDownloadFe(),
                                "un téléchargement payé une fois à l'antenne : "
                                        + (avant - OmbreGameTests.reserve(essai)));
                        helper.assertTrue(accueil(helper, p.m(), "après l'achat").apps().equals(List.of(StoreApp.NOTES)),
                                "l'accueil montre Notes");
                        geste(helper, p.m(), PhoneStoreActionPacket.uninstall(session(helper, p.m()), "notes"));
                        helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Outcome.class,
                                "désinstaller").issue() == PhoneStoreStatePacket.Issue.OK, "désinstallée");
                        helper.assertTrue(accueil(helper, p.m(), "après retrait").apps().isEmpty(), "accueil sans appli");
                    }
                    helper.assertTrue(PlayerCoins.held(p.m().joueur()).getOrDefault(Coin.COPPER, 0L) == 3L,
                            "payé une seule fois : " + PlayerCoins.held(p.m().joueur()));
                    geste(helper, p.m(), PhoneStoreActionPacket.buy(session(helper, p.m()), "pas une appli", 7));
                    helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Outcome.class, "inconnue")
                            .app().isEmpty(), "une chaîne quelconque n'est pas renvoyée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Une note part en morceaux et le serveur la recolle ; un morceau hors de suite jette l'envoi ; un premier morceau
     * freiné jette le tout ; une note trop longue est refusée sans rien écrire ; liste, ouverture et suppression.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void uneNoteParMorceauxEstRecolleeParLeServeur(GameTestHelper helper) {
        Paire p = paire(helper, "t8n");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    PhoneApps.get(serveur(helper)).install(telephone(p, p.m()), StoreApp.NOTES, true);
                    int s = session(helper, p.m());
                    geste(helper, p.m(), morceau(s, "Un, ", 0, 3));
                    p.m().envoyer(morceau(s, "deux, ", 1, 3));
                    helper.assertTrue(boutique(p.m()).isEmpty() && notes(helper, p.m()) == 0, "rien avant le dernier");
                    p.m().envoyer(morceau(s, "trois.", 2, 3));
                    PhoneStoreStatePacket.Outcome ecrite = seul(helper, boutique(p.m()),
                            PhoneStoreStatePacket.Outcome.class, "note recollée");
                    helper.assertTrue(ecrite.issue() == PhoneStoreStatePacket.Issue.OK && ecrite.id() != null,
                            "écrite : " + ecrite.issue());
                    geste(helper, p.m(), PhoneStoreActionPacket.notesOpen(s, ecrite.id()));
                    helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Note.class, "ouvrir").text()
                            .equals("Un, deux, trois."), "texte recollé");

                    geste(helper, p.m(), morceau(s, "sans suite", 0, 3));
                    p.m().envoyer(morceau(s, "saut", 2, 3));
                    p.m().envoyer(morceau(s, "trop tard", 1, 3));
                    geste(helper, p.m(), morceau(s, "ancien ", 0, 2));
                    // Un nouveau premier morceau dans le même tic est freiné : il jette aussi l'ancien envoi.
                    p.m().envoyer(morceau(s, "neuf ", 0, 2));
                    p.m().envoyer(morceau(s, "fin", 1, 2));
                    helper.assertTrue(boutique(p.m()).isEmpty() && notes(helper, p.m()) == 1, "aucun envoi à trous");

                    List<PhoneStoreActionPacket> longue = PhoneStoreActionPacket.notesSave(s, null,
                            "x".repeat(PhoneStoreActionPacket.MAX_PART + 500));
                    helper.assertTrue(longue.size() == 2, "deux morceaux : " + longue.size());
                    geste(helper, p.m(), longue.get(0));
                    p.m().envoyer(longue.get(1));
                    PhoneStoreStatePacket.Outcome refus = seul(helper, boutique(p.m()),
                            PhoneStoreStatePacket.Outcome.class, "note trop longue");
                    helper.assertTrue(refus.issue() != PhoneStoreStatePacket.Issue.OK && notes(helper, p.m()) == 1,
                            "refusée sans rien écrire : " + refus.issue());

                    p.m().envoyer(PhoneStoreActionPacket.notesList(s));
                    helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Notes.class, "liste").notes()
                            .size() == 1, "une note, lue sans frein");
                    geste(helper, p.m(), PhoneStoreActionPacket.notesDelete(s, ecrite.id()));
                    helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Outcome.class, "supprimer")
                            .issue() == PhoneStoreStatePacket.Issue.OK && notes(helper, p.m()) == 0, "supprimée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    private static PhoneStoreActionPacket morceau(int session, String texte, int rang, int nombre) {
        return new PhoneStoreActionPacket(session, PhoneStoreActionPacket.Action.NOTES_SAVE, null, 0L, false, "", texte,
                "", rang, nombre);
    }

    /** Annonces (publier, lister, contacter, supprimer) et carte par paquets. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lesAnnoncesEtLaCarteParPaquets(GameTestHelper helper) {
        Paire p = paire(helper, "t8a");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    PhoneApps apps = PhoneApps.get(serveur(helper));
                    apps.install(telephone(p, p.m()), StoreApp.ADS, true);
                    apps.install(telephone(p, p.l()), StoreApp.ADS, true);
                    apps.install(telephone(p, p.m()), StoreApp.MAP, true);
                    geste(helper, p.m(), PhoneStoreActionPacket.adsPost(session(helper, p.m()), "Pain", "frais",
                            "3 cuivres", true));
                    PhoneStoreStatePacket.Outcome posee = seul(helper, boutique(p.m()),
                            PhoneStoreStatePacket.Outcome.class, "publier");
                    helper.assertTrue(posee.issue() == PhoneStoreStatePacket.Issue.OK && posee.id() != null,
                            "publiée : " + posee.issue());
                    geste(helper, p.l(), PhoneStoreActionPacket.adsList(session(helper, p.l()), false, null));
                    PhoneStoreStatePacket.Ads liste = seul(helper, boutique(p.l()), PhoneStoreStatePacket.Ads.class,
                            "liste");
                    PhoneStoreStatePacket.Ad annonce = liste.ads().stream().filter(a -> a.id().equals(posee.id()))
                            .findFirst().orElseThrow(() -> new AssertionError("annonce absente de la liste"));
                    helper.assertTrue(annonce.title().equals("Pain") && annonce.hasNumber() && !annonce.mine(),
                            "vue par L");
                    geste(helper, p.l(), PhoneStoreActionPacket.adsContact(session(helper, p.l()), posee.id()));
                    PhoneStoreStatePacket.Contact numero = seul(helper, boutique(p.l()),
                            PhoneStoreStatePacket.Contact.class, "contacter");
                    helper.assertTrue(numero.issue() == PhoneStoreStatePacket.Issue.OK && !numero.number().isEmpty(),
                            "le numéro, au geste seulement : " + numero.issue());
                    geste(helper, p.m(), PhoneStoreActionPacket.map(session(helper, p.m())));
                    PhoneStoreStatePacket.MapPart carte = seul(helper, boutique(p.m()),
                            PhoneStoreStatePacket.MapPart.class, "carte");
                    helper.assertTrue(carte.issue() == PhoneStoreStatePacket.Issue.OK && carte.parts() == 1
                            && carte.antennas().size() == 1, "une antenne : " + carte);
                    geste(helper, p.l(), PhoneStoreActionPacket.adsDelete(session(helper, p.l()), posee.id()));
                    helper.assertTrue(seul(helper, boutique(p.l()), PhoneStoreStatePacket.Outcome.class,
                            "supprimer celle d'un autre").issue() != PhoneStoreStatePacket.Issue.OK, "refusé");
                    geste(helper, p.m(), PhoneStoreActionPacket.adsDelete(session(helper, p.m()), posee.id()));
                    helper.assertTrue(seul(helper, boutique(p.m()), PhoneStoreStatePacket.Outcome.class, "supprimer")
                            .issue() == PhoneStoreStatePacket.Issue.OK, "supprimée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Avis de suspension (lot à part)
    // ---------------------------------------------------------------------------------------------

    /**
     * La suspension prévient le joueur en ligne, avec sa durée et sans rien de son auteur ; un joueur hors ligne ne
     * reçoit rien, pas même à sa reconnexion.
     */
    @GameTest(template = "test/plancher", batch = LOT_AVIS, timeoutTicks = 400)
    public static void laSuspensionDEchoPrevientLeJoueurEnLigne(GameTestHelper helper) {
        Paire p = paire(helper, "t8z");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    vider(p.m());
                    vider(p.l());
                    UUID chef = UUID.randomUUID();
                    String nomDeM = p.m().joueur().getGameProfile().getName();
                    EchoService.suspend(serveur(helper), p.m().uuid(), nomDeM, java.util.OptionalLong.of(5), chef);
                    List<Component> recus = avis(p.m());
                    helper.assertTrue(recus.size() == 1, "un avis : " + recus.size());
                    TranslatableContents t = (TranslatableContents) recus.get(0).getContents();
                    helper.assertTrue(t.getKey().equals(AVIS) && t.getArgs().length == 1 && String.valueOf(t.getArgs()[0]).equals("5"),
                            "la durée, et rien d'autre : " + t.getKey() + " " + Arrays.toString(t.getArgs()));
                    helper.assertTrue(avis(p.l()).isEmpty(), "personne d'autre n'est prévenu");
                    EchoService.suspend(serveur(helper), p.m().uuid(), nomDeM, java.util.OptionalLong.empty(), chef);
                    List<Component> sansFin = avis(p.m());
                    helper.assertTrue(sansFin.size() == 1 && sansFin.get(0).getContents() instanceof TranslatableContents f
                            && f.getKey().equals(AVIS_SANS_FIN) && f.getArgs().length == 0, "avis sans fin");

                    JoueurDeTest absent = JoueurDeTest.rejoindre(helper.getLevel(), "t8z_absent",
                            helper.absoluteVec(EchoGameTests.ICI));
                    EchoGameTests.REJOINTS.add(absent);
                    UUID id = absent.uuid();
                    absent.quitter();
                    EchoService.suspend(serveur(helper), id, "t8z_absent", java.util.OptionalLong.of(2), chef);
                    JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), "t8z_absent",
                            helper.absoluteVec(EchoGameTests.ICI));
                    EchoGameTests.REJOINTS.add(revenu);
                    helper.assertTrue(revenu.uuid().equals(id), "témoin : le même joueur");
                    helper.assertTrue(!revenu.messagesALaConnexion().contains(AVIS) && avis(revenu).isEmpty(),
                            "rien pour un joueur qui était hors ligne");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
