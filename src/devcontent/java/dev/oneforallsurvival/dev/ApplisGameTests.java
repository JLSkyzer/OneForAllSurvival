package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.apps.AdsBook;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.apps.AppOutcome;
import dev.oneforallsurvival.phone.apps.MapMemory;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.apps.NotesBook;
import dev.oneforallsurvival.phone.apps.NotesService;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les applis Annonces, Carte et Notes côté serveur (lot T5, tâche 7), jouées sur des joueurs d'essai : appli non
 * installée « inconnue » aux trois ; notes liées au téléphone et écrites sans réseau ; effacement du téléphone (équipe et
 * propriétaire) ; annonces (plafond, frein, coût à l'antenne, « Contacter », droits, expiration, retrait par l'équipe) ;
 * carte (antennes captées par ce téléphone seul, notées une fois, état dit avec le réseau seulement).
 *
 * <p>Lots : {@code telephone_t5_applis} ; {@code telephone_t5_applis_horloge} (change l'horloge) et
 * {@code telephone_t5_applis_equipe} (remplit le livre des annonces et lit le journal global), chacun seul.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ApplisGameTests {

    static final String LOT = "telephone_t5_applis";
    static final String LOT_HORLOGE = "telephone_t5_applis_horloge";
    static final String LOT_EQUIPE = "telephone_t5_applis_equipe";

    /** Une troisième place d'antenne, rangée par {@code Essai.fermer}. */
    private static final BlockPos C = new BlockPos(6, 0, 1);
    private static final long JOUR = 86_400_000L;

    private ApplisGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        vider(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AppelGameTests.apres();
        vider(level);
    }

    @BeforeBatch(batch = LOT_HORLOGE)
    public static void avantHorloge(ServerLevel level) {
        vider(level);
    }

    @AfterBatch(batch = LOT_HORLOGE)
    public static void apresHorloge(ServerLevel level) {
        EconomyClock.reset();
        AppelGameTests.apres();
        vider(level);
    }

    @BeforeBatch(batch = LOT_EQUIPE)
    public static void avantEquipe(ServerLevel level) {
        vider(level);
    }

    @AfterBatch(batch = LOT_EQUIPE)
    public static void apresEquipe(ServerLevel level) {
        AppelGameTests.apres();
        vider(level);
    }

    private static void vider(ServerLevel level) {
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
        return AppelGameTests.paire(helper, "al_" + prefixe);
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
    }

    private static void installer(GameTestHelper helper, UUID telephone, StoreApp app) {
        PhoneApps.get(serveur(helper)).install(telephone, app, true);
    }

    private static void attendu(GameTestHelper helper, AppOutcome vu, AppOutcome voulu, String quand) {
        helper.assertTrue(vu == voulu, quand + " : " + voulu + " attendu, vu " + vu);
    }

    private static UUID publier(GameTestHelper helper, JoueurDeTest j, String titre, boolean numero) {
        AdsService.Posted r = AdsService.post(j.joueur(), session(helper, j), titre, "texte", "3 pains", numero);
        attendu(helper, r.outcome(), AppOutcome.OK, "publication");
        return r.id();
    }

    private static UUID noter(GameTestHelper helper, JoueurDeTest j, String texte) {
        NotesService.Saved r = NotesService.save(j.joueur(), session(helper, j), null, texte);
        attendu(helper, r.outcome(), AppOutcome.OK, "note");
        return r.id();
    }

    private static void carte(GameTestHelper helper, Paire p, SimCard carte, SimCard.State etat) {
        helper.assertTrue(p.essai().registre().setState(carte.simId(), etat), "carte " + etat);
    }

    private static long lignes(GameTestHelper helper, ModerationLog.Kind genre) {
        return ModerationLog.get(serveur(helper)).recent(ModerationLog.Family.ADS, 2_000).stream()
                .filter(l -> l.kind() == genre).count();
    }

    // ---------------------------------------------------------------------------------------------
    // Appli installée
    // ---------------------------------------------------------------------------------------------

    /**
     * Sans l'appli sur ce téléphone, chaque geste des trois répond « inconnue » (même sans réseau) sans rien écrire ;
     * verrouillé répond verrouillé ; un faux joueur au nom du porteur n'a rien, applis installées.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void uneAppliNonInstalleeRepondInconnueSansRienEcrire(GameTestHelper helper) {
        Paire p = paire(helper, "inc");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    int s = session(helper, m);
                    UUID tel = telephone(p, m);
                    UUID x = UUID.randomUUID();
                    for (int passe = 0; passe < 2; passe++) {
                        attendu(helper, AdsService.post(m.joueur(), s, "titre", "t", "", true).outcome(),
                                AppOutcome.UNKNOWN_APP, "annonce");
                        attendu(helper, AdsService.list(m.joueur(), s, false, null).outcome(), AppOutcome.UNKNOWN_APP,
                                "liste des annonces");
                        attendu(helper, AdsService.delete(m.joueur(), s, x), AppOutcome.UNKNOWN_APP, "suppression");
                        attendu(helper, AdsService.contact(m.joueur(), s, x).outcome(), AppOutcome.UNKNOWN_APP,
                                "contacter");
                        attendu(helper, MapService.view(m.joueur(), s).outcome(), AppOutcome.UNKNOWN_APP, "carte");
                        attendu(helper, NotesService.list(m.joueur(), s).outcome(), AppOutcome.UNKNOWN_APP,
                                "liste des notes");
                        attendu(helper, NotesService.open(m.joueur(), s, x).outcome(), AppOutcome.UNKNOWN_APP,
                                "note ouverte");
                        attendu(helper, NotesService.save(m.joueur(), s, null, "secret").outcome(),
                                AppOutcome.UNKNOWN_APP, "note écrite");
                        attendu(helper, NotesService.delete(m.joueur(), s, x), AppOutcome.UNKNOWN_APP, "note effacée");
                        carte(helper, p, p.carteM(), SimCard.State.SUSPENDED);
                    }
                    carte(helper, p, p.carteM(), SimCard.State.ACTIVE);
                    helper.assertTrue(NotesBook.get(serveur(helper)).count(tel) == 0
                            && AdsBook.get(serveur(helper)).countOf(m.uuid()) == 0, "rien d'écrit aux refus");
                    for (StoreApp app : StoreApp.values()) {
                        installer(helper, tel, app);
                    }
                    attendu(helper, NotesService.list(m.joueur(), s + 1).outcome(), AppOutcome.NO_SESSION,
                            "session périmée");
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                            new GameProfile(m.uuid(), "al_inc_faux"));
                    faux.setItemInHand(InteractionHand.MAIN_HAND, p.phoneM().copy());
                    attendu(helper, NotesService.save(faux, s, null, "x").outcome(), AppOutcome.NO_SESSION,
                            "faux joueur : note");
                    attendu(helper, AdsService.post(faux, s, "x", "", "", false).outcome(), AppOutcome.NO_SESSION,
                            "faux joueur : annonce");
                    attendu(helper, MapService.view(faux, s).outcome(), AppOutcome.NO_SESSION, "faux joueur : carte");
                    AppelPaquetsGameTests.ecran(helper, m, PhoneActionPacket.Action.LOCK, "");
                    attendu(helper, NotesService.list(m.joueur(), s).outcome(), AppOutcome.LOCKED, "verrouillé");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Notes
    // ---------------------------------------------------------------------------------------------

    /** Sans réseau ni carte SIM : écrire, lister en extraits, ouvrir, réécrire ; plafond ; une copie les partage. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lesNotesSontLieesAuTelephoneEtSEcriventSansReseau(GameTestHelper helper) {
        Paire p = paire(helper, "not");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    UUID tel = telephone(p, m);
                    installer(helper, tel, StoreApp.NOTES);
                    installer(helper, telephone(p, p.l()), StoreApp.NOTES);
                    carte(helper, p, p.carteM(), SimCard.State.SUSPENDED);
                    PhoneSims.Remove retrait = PhoneSims.remove(m.joueur(), m.joueur().getMainHandItem());
                    helper.assertTrue(!PhoneSims.line(serveur(helper), m.joueur().getMainHandItem()).isPresent(),
                            "témoin : carte retirée (" + retrait + ")");
                    int s = session(helper, m);
                    String longue = "Courses\u202E du jour\n" + "pain ".repeat(100);
                    UUID id = noter(helper, m, longue);
                    NotesService.Listing liste = NotesService.list(m.joueur(), s);
                    attendu(helper, liste.outcome(), AppOutcome.OK, "liste sans carte");
                    helper.assertTrue(liste.notes().size() == 1 && liste.notes().get(0).excerpt().equals("Courses du jour")
                            && liste.notes().get(0).length() > NotesBook.EXCERPT, "extrait nettoyé, note non envoyée");
                    NotesService.Opened ouverte = NotesService.open(m.joueur(), s, id);
                    helper.assertTrue(ouverte.note() != null && ouverte.note().text().startsWith("Courses du jour\n"),
                            "note entière à l'ouverture");
                    attendu(helper, NotesService.save(m.joueur(), s, null, "  \n ").outcome(), AppOutcome.INVALID, "vide");
                    attendu(helper, NotesService.save(m.joueur(), s, null, "x".repeat(PhoneConfig.noteMaxText() + 1))
                            .outcome(), AppOutcome.INVALID, "trop longue");
                    attendu(helper, NotesService.save(m.joueur(), s, UUID.randomUUID(), "x").outcome(),
                            AppOutcome.NOT_FOUND, "identifiant inventé");
                    for (int i = 1; i < PhoneConfig.notesPerPhone(); i++) {
                        noter(helper, m, "note " + i);
                    }
                    attendu(helper, NotesService.save(m.joueur(), s, null, "de trop").outcome(), AppOutcome.LIMIT,
                            "plafond");
                    attendu(helper, NotesService.save(m.joueur(), s, id, "réécrite").outcome(), AppOutcome.OK,
                            "réécrire au plafond");
                    helper.assertTrue(NotesBook.get(serveur(helper)).count(tel) == PhoneConfig.notesPerPhone(),
                            "compte au plafond");
                    attendu(helper, NotesService.open(p.l().joueur(), session(helper, p.l()), id).outcome(),
                            AppOutcome.NOT_FOUND, "un autre téléphone ne la voit pas");
                    attendu(helper, NotesService.delete(p.l().joueur(), session(helper, p.l()), id),
                            AppOutcome.NOT_FOUND, "ni ne l'efface");
                    p.l().joueur().setItemInHand(InteractionHand.MAIN_HAND, m.joueur().getMainHandItem().copy());
                    AppelPaquetsGameTests.ouvrir(helper, p.l());
                    AppelPaquetsGameTests.ecran(helper, p.l(), PhoneActionPacket.Action.UNLOCK, AppelPaquetsGameTests.CODE);
                    NotesService.Opened copie = NotesService.open(p.l().joueur(), session(helper, p.l()), id);
                    helper.assertTrue(copie.note() != null && copie.note().text().equals("réécrite"),
                            "la copie du téléphone partage les notes");
                    attendu(helper, NotesService.delete(p.l().joueur(), session(helper, p.l()), id), AppOutcome.OK,
                            "effacer");
                    attendu(helper, NotesService.open(m.joueur(), s, id).outcome(), AppOutcome.NOT_FOUND, "effacée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** L'effacement par le propriétaire (Réglages) et {@code /phone reset} vident notes et carte du téléphone. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void effacerLeTelephoneVideNotesEtCarte(GameTestHelper helper) {
        Paire p = paire(helper, "eff");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    NotesBook notes = NotesBook.get(serveur(helper));
                    MapMemory memoire = MapMemory.get(serveur(helper));
                    for (JoueurDeTest j : List.of(p.m(), p.l())) {
                        installer(helper, telephone(p, j), StoreApp.NOTES);
                        noter(helper, j, "secret");
                        helper.assertTrue(memoire.of(telephone(p, j)).size() == 1, "témoin : antenne captée");
                    }
                    UUID telM = telephone(p, p.m());
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.ERASE, AppelPaquetsGameTests.CODE);
                    helper.assertTrue(notes.count(telM) == 0, "effacé par le propriétaire : notes parties");
                    helper.assertTrue(memoire.of(telM).isEmpty(), "effacé par le propriétaire : carte vide");
                    UUID telL = telephone(p, p.l());
                    helper.assertTrue(notes.count(telL) == 1, "l'autre téléphone garde les siennes");
                    int fait = serveur(helper).getCommands().performPrefixedCommand(
                            p.l().joueur().createCommandSourceStack().withPermission(4), "phone reset");
                    helper.assertTrue(fait == 1, "reset : " + fait);
                    helper.assertTrue(notes.count(telL) == 0 && memoire.of(telL).isEmpty(), "reset vide notes et carte");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Annonces
    // ---------------------------------------------------------------------------------------------

    /**
     * Publier paie l'antenne une fois ; trois actives au plus ; « Contacter » ne donne le numéro que s'il est joint ; la
     * liste ne le porte pas ; seul l'auteur supprime ; sans réseau, ni lecture ni écriture.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lesAnnoncesOntLeurPlafondEtNeDonnentLeNumeroQueJoint(GameTestHelper helper) {
        Paire p = paire(helper, "ann");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    JoueurDeTest l = p.l();
                    installer(helper, telephone(p, m), StoreApp.ADS);
                    installer(helper, telephone(p, l), StoreApp.ADS);
                    int sm = session(helper, m);
                    int sl = session(helper, l);
                    attendu(helper, AdsService.post(m.joueur(), sm, "  ", "t", "", false).outcome(), AppOutcome.INVALID,
                            "titre vide");
                    attendu(helper, AdsService.post(m.joueur(), sm, "x".repeat(41), "t", "", false).outcome(),
                            AppOutcome.INVALID, "titre trop long");
                    attendu(helper, AdsService.post(m.joueur(), sm, "t", "x".repeat(281), "", false).outcome(),
                            AppOutcome.INVALID, "texte trop long");
                    attendu(helper, AdsService.post(m.joueur(), sm, "t", "", "x".repeat(25), false).outcome(),
                            AppOutcome.INVALID, "prix trop long");
                    int avant = EchoGameTests.reserve(essai);
                    UUID avec = publier(helper, m, "Vends\nune pioche", true);
                    helper.assertTrue(avant - EchoGameTests.reserve(essai) == PhoneConfig.antennaMessageFe(),
                            "l'antenne paie une fois : " + (avant - EchoGameTests.reserve(essai)));
                    UUID sans = publier(helper, m, "Cherche du fer", false);
                    publier(helper, m, "Troisième", false);
                    attendu(helper, AdsService.post(m.joueur(), sm, "Quatrième", "", "", false).outcome(),
                            AppOutcome.LIMIT, "trois actives au plus");
                    AdsService.Listing vue = AdsService.list(l.joueur(), sl, false, null);
                    helper.assertTrue(vue.ads().size() == 3 && vue.ads().stream().noneMatch(AdsService.AdView::mine),
                            "L voit les trois, aucune à lui");
                    AdsService.AdView pioche = vue.ads().get(2);
                    helper.assertTrue(pioche.title().equals("Vends une pioche") && pioche.hasNumber(),
                            "titre sur une ligne, numéro annoncé");
                    String numero = SimNumbers.format(p.carteM().number());
                    helper.assertTrue(!vue.ads().toString().contains(numero) && !pioche.title().contains(numero),
                            "la liste ne porte pas le numéro");
                    AdsService.Contact c = AdsService.contact(l.joueur(), sl, avec);
                    helper.assertTrue(c.outcome() == AppOutcome.OK && c.number().equals(numero), "numéro joint donné");
                    AdsService.Contact rien = AdsService.contact(l.joueur(), sl, sans);
                    helper.assertTrue(rien.outcome() == AppOutcome.NO_NUMBER && rien.number().isEmpty(),
                            "numéro non joint jamais donné");
                    attendu(helper, AdsService.delete(l.joueur(), sl, avec), AppOutcome.NOT_FOUND,
                            "l'annonce d'un autre ne se supprime pas");
                    helper.assertTrue(AdsService.list(m.joueur(), sm, true, null).ads().size() == 3
                            && AdsService.list(l.joueur(), sl, true, null).ads().isEmpty(), "« mes annonces »");
                    attendu(helper, AdsService.delete(m.joueur(), sm, avec), AppOutcome.OK, "l'auteur supprime");
                    attendu(helper, AdsService.contact(l.joueur(), sl, avec).outcome(), AppOutcome.NOT_FOUND, "partie");
                    carte(helper, p, p.carteM(), SimCard.State.SUSPENDED);
                    attendu(helper, AdsService.post(m.joueur(), sm, "Hors réseau", "", "", false).outcome(),
                            AppOutcome.NO_NETWORK, "publier sans réseau");
                    attendu(helper, AdsService.list(m.joueur(), sm, false, null).outcome(), AppOutcome.NO_NETWORK,
                            "lire sans réseau");
                    attendu(helper, AdsService.delete(m.joueur(), sm, sans), AppOutcome.NO_NETWORK,
                            "supprimer sans réseau");
                    helper.assertTrue(AdsBook.get(serveur(helper)).countOf(m.uuid()) == 2, "rien d'écrit sans réseau");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Supprimer pour republier n'inonde pas : au-delà de {@code adsPostsPerHour}, refus sans rien écrire ni payer. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leFreinDesAnnoncesArreteSupprimerPuisRepublier(GameTestHelper helper) {
        Paire p = paire(helper, "fre");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    installer(helper, telephone(p, m), StoreApp.ADS);
                    int s = session(helper, m);
                    for (int i = 0; i < PhoneConfig.adsPostsPerHour(); i++) {
                        UUID id = publier(helper, m, "Boucle " + i, false);
                        attendu(helper, AdsService.delete(m.joueur(), s, id), AppOutcome.OK, "suppression " + i);
                    }
                    int avant = EchoGameTests.reserve(essai);
                    attendu(helper, AdsService.post(m.joueur(), s, "De trop", "", "", false).outcome(),
                            AppOutcome.TOO_FAST, "frein");
                    helper.assertTrue(AdsBook.get(serveur(helper)).countOf(m.uuid()) == 0
                            && EchoGameTests.reserve(essai) == avant, "rien écrit ni payé");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Carte
    // ---------------------------------------------------------------------------------------------

    /**
     * Le relevé du signal note une fois l'antenne captée ; celle d'un autre opérateur, jamais captée, n'apparaît pas ;
     * un autre téléphone ne voit pas ces captures ; sans réseau, la carte reste sans état ; avec le réseau, une antenne
     * démontée est oubliée.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 600)
    public static void laCarteNeMontreQueLesAntennesQueCeTelephoneACaptees(GameTestHelper helper) {
        Paire p = paire(helper, "car");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    UUID telM = telephone(p, p.m());
                    UUID telL = telephone(p, p.l());
                    installer(helper, telM, StoreApp.MAP);
                    installer(helper, telL, StoreApp.MAP);
                    MapService.View vue = MapService.view(p.m().joueur(), session(helper, p.m()));
                    attendu(helper, vue.outcome(), AppOutcome.OK, "carte");
                    BlockPos a = helper.absolutePos(AppelGameTests.A);
                    helper.assertTrue(vue.network() && vue.antennas().size() == 1, "une seule antenne : " + vue);
                    MapService.Antenna seule = vue.antennas().get(0);
                    helper.assertTrue(seule.x() == a.getX() && seule.z() == a.getZ()
                            && seule.state() == MapService.State.UP && seule.operator().equals("Ap al_car Mairie"),
                            "l'antenne A, en service");
                    helper.assertTrue(vue.range() == PhoneConfig.antennaRange()
                            && vue.x() == p.m().joueur().blockPosition().getX(), "portée et position");
                    MapService.View autre = MapService.view(p.l().joueur(), session(helper, p.l()));
                    BlockPos b = helper.absolutePos(AppelGameTests.B);
                    helper.assertTrue(autre.antennas().size() == 1 && autre.antennas().get(0).x() == b.getX()
                            && autre.antennas().get(0).z() == b.getZ(), "L ne voit que la sienne");
                    PhoneOperator mairie = essai.registre().byId(p.carteM().operatorId()).orElseThrow();
                    essai.ajouter(p.m(), C, mairie);
                })
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(C), "seconde antenne en service"))
                .thenExecute(() -> essai.placer(p.m(), C, 0))
                .thenWaitUntil(() -> helper.assertTrue(
                        MapMemory.get(serveur(helper)).of(telephone(p, p.m())).size() == 2,
                        "le relevé du signal note la seconde antenne"))
                .thenIdle(3 * PhoneConfig.signalRefreshTicks())
                .thenExecute(() -> {
                    UUID telM = telephone(p, p.m());
                    helper.assertTrue(MapMemory.get(serveur(helper)).of(telM).size() == 2, "chacune notée une fois");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    helper.setBlock(C, Blocks.AIR);
                    carte(helper, p, p.carteM(), SimCard.State.SUSPENDED);
                    MapService.View hors = MapService.view(p.m().joueur(), session(helper, p.m()));
                    helper.assertTrue(!hors.network() && hors.antennas().size() == 2 && hors.antennas().stream()
                            .allMatch(x -> x.state() == MapService.State.UNKNOWN),
                            "sans réseau : la mémoire, sans état");
                    carte(helper, p, p.carteM(), SimCard.State.ACTIVE);
                    MapService.View rendue = MapService.view(p.m().joueur(), session(helper, p.m()));
                    helper.assertTrue(rendue.network() && rendue.antennas().size() == 1
                            && MapMemory.get(serveur(helper)).of(telM).size() == 1, "l'antenne démontée est oubliée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Expiration (lot à part : l'horloge)
    // ---------------------------------------------------------------------------------------------

    /** Sept jours pile ; une annonce expirée libère sa place ; une horloge qui recule ne la prolonge pas. */
    @GameTest(template = "test/plancher", batch = LOT_HORLOGE, timeoutTicks = 400)
    public static void uneAnnonceExpireAuBoutDeSeptJours(GameTestHelper helper) {
        Paire p = paire(helper, "hor");
        Essai essai = p.essai();
        AtomicLong t = new AtomicLong(EchoGameTests.quatorzeHeures());
        EconomyClock.setClock(t::get);
        long base = t.get();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    installer(helper, telephone(p, m), StoreApp.ADS);
                    int s = session(helper, m);
                    UUID id = publier(helper, m, "Une", true);
                    publier(helper, m, "Deux", false);
                    publier(helper, m, "Trois", false);
                    long garde = PhoneConfig.adsKeepDays() * JOUR;
                    t.set(base + garde - 1);
                    attendu(helper, AdsService.contact(m.joueur(), s, id).outcome(), AppOutcome.OK, "la veille");
                    attendu(helper, AdsService.post(m.joueur(), s, "Quatre", "", "", false).outcome(), AppOutcome.LIMIT,
                            "encore trois actives");
                    t.set(base + garde);
                    attendu(helper, AdsService.contact(m.joueur(), s, id).outcome(), AppOutcome.NOT_FOUND, "expirée");
                    helper.assertTrue(AdsService.list(m.joueur(), s, false, null).ads().isEmpty(), "liste vide");
                    publier(helper, m, "Quatre", false);
                    t.set(base);
                    helper.assertTrue(AdsService.list(m.joueur(), s, false, null).ads().get(0).at() == base,
                            "date du futur ramenée à maintenant");
                    t.set(base + garde);
                    helper.assertTrue(AdsService.list(m.joueur(), s, false, null).ads().isEmpty(),
                            "pas plus de sept jours après la correction");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Équipe (lot à part : livre rempli, journal global)
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code /phone annonces} au niveau 2 seulement (faux joueur refusé) ; retirer note l'auteur réel au journal ; le
     * livre plein ({@code adsMax}) refuse une publication.
     */
    @GameTest(template = "test/plancher", batch = LOT_EQUIPE, timeoutTicks = 400)
    public static void lEquipeRetireUneAnnonceEtLeServeurABorne(GameTestHelper helper) {
        Paire p = paire(helper, "equ");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    MinecraftServer s = serveur(helper);
                    installer(helper, telephone(p, m), StoreApp.ADS);
                    UUID id = publier(helper, m, "À retirer", false);
                    long retraits = lignes(helper, ModerationLog.Kind.REMOVED);
                    CommandSourceStack equipe = p.l().joueur().createCommandSourceStack().withPermission(2);
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                            new GameProfile(p.l().uuid(), "al_equ_faux"));
                    List<CommandSourceStack> refuses = List.of(
                            p.l().joueur().createCommandSourceStack().withPermission(0),
                            p.l().joueur().createCommandSourceStack().withPermission(1),
                            faux.createCommandSourceStack().withPermission(4));
                    for (CommandSourceStack source : refuses) {
                        for (String c : List.of("phone annonces retirer " + id, "phone annonces journal")) {
                            helper.assertTrue(s.getCommands().performPrefixedCommand(source, c) == 0, "refusé : " + c);
                        }
                        var phone = s.getCommands().getDispatcher().getRoot().getChild("phone");
                        helper.assertTrue(!phone.getChild("annonces").canUse(source), "nœud absent de l'arbre");
                    }
                    helper.assertTrue(AdsBook.get(s).get(id).isPresent(), "rien retiré aux refus");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone annonces retirer " + id) == 1,
                            "retirer");
                    helper.assertTrue(AdsBook.get(s).get(id).isEmpty(), "retirée");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone annonces retirer " + id) == 0,
                            "déjà retirée");
                    ModerationLog.Line ligne = ModerationLog.get(s).recent(ModerationLog.Family.ADS, 1).get(0);
                    helper.assertTrue(lignes(helper, ModerationLog.Kind.REMOVED) == retraits + 1
                            && m.uuid().equals(ligne.author()) && p.l().uuid().equals(ligne.staff())
                            && ligne.target().equals(id), "journal : auteur réel et membre de l'équipe");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone annonces journal") >= 2,
                            "journal lu");
                    AdsBook livre = AdsBook.get(s);
                    while (livre.size() < PhoneConfig.adsMax()) {
                        livre.add(new AdsBook.Ad(UUID.randomUUID(), UUID.randomUUID(), "x", "x", "", "", "",
                                EconomyClock.now()));
                    }
                    attendu(helper, AdsService.post(m.joueur(), session(helper, m), "Plein", "", "", false).outcome(),
                            AppOutcome.SERVER_FULL, "livre plein");
                    helper.assertTrue(livre.size() == PhoneConfig.adsMax() && livre.countOf(m.uuid()) == 0,
                            "rien écrit au livre plein");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
