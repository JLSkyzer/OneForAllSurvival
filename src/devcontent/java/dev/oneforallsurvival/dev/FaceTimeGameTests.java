package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.AppelGameTests.A;
import static dev.oneforallsurvival.dev.AppelGameTests.B;

import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.call.CallBook;
import dev.oneforallsurvival.phone.call.CallBook.Call;
import dev.oneforallsurvival.phone.call.CallBook.End;
import dev.oneforallsurvival.phone.call.CallListener;
import dev.oneforallsurvival.phone.call.CallService;
import dev.oneforallsurvival.phone.call.EmergencyService;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket.Action;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import dev.oneforallsurvival.phone.net.AntennaLoad;
import dev.oneforallsurvival.phone.net.TrafficKind;
import dev.oneforallsurvival.phone.voice.VoiceService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.BusBuilder;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * FaceTime côté serveur (lot T4, tâche 8) : une caméra par côté sur un appel décroché, le trafic des antennes qui passe
 * de 9 à 24 FE par tic et revient, la batterie au double, la pose de tête envoyée au seul autre bout, jamais caméra
 * coupée. Deux opérateurs, un joueur par antenne ({@link AppelGameTests#paire}) ; aucun écran sauf mention.
 *
 * <p>Les essais qui ont un secours (rôle policier) sont seuls dans leur lot : tout secours connecté reçoit chaque
 * urgence (même règle que {@code UrgenceGameTests}). L'arrêt du serveur finit tous les appels : son essai est seul aussi.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FaceTimeGameTests {

    /** Consommation des antennes et ce qui finit un appel en FaceTime. */
    static final String LOT_A = "telephone_facetime_a";
    /** Batterie, poses, composer en FaceTime, gestes par paquet. */
    static final String LOT_B = "telephone_facetime_b";
    static final String LOT_URGENCE = "telephone_facetime_urgence";
    static final String LOT_ARRET = "telephone_facetime_arret";

    private static final List<UUID> ROLES = new ArrayList<>();

    private FaceTimeGameTests() {}

    @AfterBatch(batch = LOT_A)
    public static void apresA(ServerLevel level) {
        AppelGameTests.apres();
    }

    @AfterBatch(batch = LOT_B)
    public static void apresB(ServerLevel level) {
        AppelGameTests.apres();
    }

    @AfterBatch(batch = LOT_ARRET)
    public static void apresArret(ServerLevel level) {
        AppelGameTests.apres();
    }

    @AfterBatch(batch = LOT_URGENCE)
    public static void apresUrgence(ServerLevel level) {
        AppelGameTests.apres();
        RoleBook book = RoleSavedData.get(level.getServer()).book();
        for (UUID u : ROLES) {
            book.assign(u, RoleBook.DEFAULT_ROLE_ID);
        }
        ROLES.clear();
        EmergencyService.forgetCooldown();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Compose et fait décrocher : l'appel en ligne, rendu par son numéro. */
    private static int enLigne(GameTestHelper helper, AppelGameTests.Paire p) {
        int id = AppelGameTests.sonner(helper, p.m(), p.phoneM(), p.carteL().number());
        helper.assertTrue(CallService.answer(p.l().joueur(), id), "l'appelé décroche");
        return id;
    }

    /** Le trafic de chaque antenne : {@code attendu} FE par tic de trafic, et la poignée du bon genre une seule fois. */
    private static void trafic(GameTestHelper helper, AppelGameTests.Essai essai, int attendu, TrafficKind genre,
            String cas) {
        for (BlockPosPair a : BlockPosPair.DEUX) {
            AntennaLoad.Breakdown d = essai.conso(a.pos);
            helper.assertTrue(d.traffic() == attendu, cas + " : " + attendu + " FE/t attendus en " + a.pos + ", vu " + d);
            UUID id = essai.antenne(a.pos).antennaId();
            for (TrafficKind k : TrafficKind.values()) {
                int voulu = k == genre ? 1 : 0;
                int vu = essai.registre().traffic(id, k);
                helper.assertTrue(vu == voulu, cas + " : poignées " + k + " en " + a.pos + " : " + voulu + " attendue, "
                        + vu + " vue");
            }
        }
    }

    /** Les deux antennes d'un essai ({@link AppelGameTests#A}, {@link AppelGameTests#B}). */
    private record BlockPosPair(net.minecraft.core.BlockPos pos) {
        static final List<BlockPosPair> DEUX = List.of(new BlockPosPair(A), new BlockPosPair(B));
    }

    private static Call appelDe(GameTestHelper helper, ServerPlayer joueur) {
        Optional<Call> call = CallService.callOf(joueur);
        helper.assertTrue(call.isPresent(), "un appel en cours attendu");
        return call.get();
    }

    private static PhoneCallStatePacket dernier(GameTestHelper helper, List<PhoneCallStatePacket> recus, String quoi) {
        return AppelPaquetsGameTests.dernier(helper, recus, quoi);
    }

    /**
     * Un appel en FaceTime coupé par {@code coupure} : il finit par {@code attendu}, plus aucune poignée de FaceTime
     * ni d'appel ne reste, et la consommation des deux antennes revient à la veille.
     */
    private static void couper(GameTestHelper helper, String prefixe, Consumer<AppelGameTests.Paire> coupure,
            End attendu) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, prefixe);
        AppelGameTests.Essai essai = p.essai();
        AntennaLoad.Breakdown[] veille = new AntennaLoad.Breakdown[2];
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    veille[0] = essai.conso(A);
                    veille[1] = essai.conso(B);
                    helper.assertTrue(veille[0].traffic() == 0 && veille[1].traffic() == 0, "aucun trafic avant");
                    id[0] = enLigne(helper, p);
                    helper.assertTrue(CallService.setCamera(p.m().joueur(), true).isPresent(), "la caméra s'allume");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "en FaceTime");
                    coupure.accept(p);
                })
                .thenWaitUntil(() -> helper.assertTrue(AppelGameTests.fin(id[0]).isPresent(), "l'appel doit finir"))
                .thenIdle(2)
                .thenExecute(() -> {
                    AppelGameTests.finiPar(helper, id[0], attendu);
                    helper.assertTrue(CallService.callOf(p.m().joueur()).isEmpty()
                            && CallService.callOf(p.l().joueur()).isEmpty(), "plus personne en appel");
                    helper.assertTrue(essai.conso(A).equals(veille[0]) && essai.conso(B).equals(veille[1]),
                            "consommation revenue à la veille : " + essai.conso(A) + " " + essai.conso(B) + " au lieu de "
                                    + veille[0] + " " + veille[1]);
                    trafic(helper, essai, 0, null, "après la fin");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_facetime_a : le trafic des antennes
    // ---------------------------------------------------------------------------------------------

    /**
     * 9 FE/t en appel, 24 dès qu'une caméra est allumée, une seule poignée de FaceTime pour une ou deux caméras, retour à 9
     * quand les deux sont coupées, retour à la veille au raccroché ; l'ancienne poignée est fermée à chaque passage.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void lesAntennesPaient24EnFaceTimePuisReviennentA9(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_cons");
        AppelGameTests.Essai essai = p.essai();
        AntennaLoad.Breakdown[] veille = new AntennaLoad.Breakdown[2];
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    veille[0] = essai.conso(A);
                    veille[1] = essai.conso(B);
                    id[0] = enLigne(helper, p);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaCallFe(), TrafficKind.CALL, "en appel");
                    helper.assertTrue(PhoneConfig.antennaCallFe() == 9 && PhoneConfig.antennaFacetimeFe() == 24,
                            "9 puis 24 FE/t : " + PhoneConfig.antennaCallFe() + " " + PhoneConfig.antennaFacetimeFe());
                    Optional<Call> lit = CallService.setCamera(p.m().joueur(), true);
                    helper.assertTrue(lit.isPresent() && lit.get().callerCamera() && !lit.get().calleeCamera(),
                            "la caméra de l'appelant s'allume : " + lit);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "une caméra");
                    CallService.setCamera(p.l().joueur(), true);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "deux caméras");
                    // Rallumer une caméra déjà allumée ne rouvre rien.
                    CallService.setCamera(p.l().joueur(), true);
                    CallService.setCamera(p.m().joueur(), false);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "l'une coupée");
                    CallService.setCamera(p.l().joueur(), false);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaCallFe(), TrafficKind.CALL, "les deux coupées");
                    CallService.setCamera(p.m().joueur(), true);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "rallumée");
                    helper.assertTrue(CallService.hangUp(p.l().joueur(), id[0]), "l'appelé raccroche");
                    AppelGameTests.finiPar(helper, id[0], End.HUNG_UP);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(essai.conso(A).equals(veille[0]) && essai.conso(B).equals(veille[1]),
                            "consommation revenue à la veille : " + essai.conso(A) + " " + essai.conso(B));
                    trafic(helper, essai, 0, null, "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Pas de caméra pendant la sonnerie, hors appel ni pour un faux joueur ; pas de FaceTime vers le 17 et le 15. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void laCameraSeRefuseEnSonnerieEtHorsAppel(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_refus");
        AppelGameTests.Essai essai = p.essai();
        JoueurDeTest x = essai.joueur("ft_refus_x");
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> {
                    helper.assertTrue(CallService.setCamera(x.joueur(), true).isEmpty(), "hors appel : refusée");
                    id[0] = AppelGameTests.sonner(helper, p.m(), p.phoneM(), p.carteL().number());
                    helper.assertTrue(CallService.setCamera(p.m().joueur(), true).isEmpty(),
                            "l'appelant ne se montre pas pendant la sonnerie");
                    helper.assertTrue(CallService.setCamera(p.l().joueur(), true).isEmpty(),
                            "l'appelé non plus avant d'avoir décroché");
                    Call sonne = appelDe(helper, p.m().joueur());
                    helper.assertTrue(!sonne.anyCamera() && sonne.state() == CallBook.State.RINGING,
                            "rien n'a changé : " + sonne);
                    for (String urgence : new String[] {"17", "15"}) {
                        CallService.Dial d = CallService.dialFaceTime(x.joueur(), new ItemStack(PhoneRegistry.PHONE.get()),
                                false, urgence);
                        helper.assertTrue(d.outcome() == CallService.Outcome.FAILED && d.callId() == 0
                                && d.message() != null && d.message().getContents() instanceof TranslatableContents t
                                && t.getKey().equals("message.oneforallsurvival.call.facetime_emergency"),
                                "pas de FaceTime vers « " + urgence + " » : " + d.outcome());
                    }
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaCallFe(), TrafficKind.CALL, "toujours un appel qui sonne");
                    helper.assertTrue(CallService.answer(p.l().joueur(), id[0]), "il décroche");
                    helper.assertTrue(CallService.setCamera(p.l().joueur(), true).isPresent(), "décroché : permise");
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), id[0]), "raccroché");
                    helper.assertTrue(CallService.setCamera(p.m().joueur(), true).isEmpty(), "fini : refusée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void faceTimeFinitQuandOnRaccroche(GameTestHelper helper) {
        couper(helper, "ft_racc", p -> CallService.hangUp(p.l().joueur(),
                appelDe(helper, p.l().joueur()).id()), End.HUNG_UP);
    }

    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void faceTimeFinitQuandUnBoutPart(GameTestHelper helper) {
        couper(helper, "ft_part", p -> p.l().quitter(), End.PARTY_LEFT);
    }

    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void faceTimeFinitQuandUnBoutMeurt(GameTestHelper helper) {
        couper(helper, "ft_mort", p -> p.m().joueur().kill(), End.DIED);
    }

    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void faceTimeFinitQuandUnBoutChangeDeDimension(GameTestHelper helper) {
        couper(helper, "ft_dim", p -> {
            ServerPlayer l = p.l().joueur();
            ServerLevel nether = l.server.getLevel(Level.NETHER);
            helper.assertTrue(nether != null, "le Nether existe");
            l.teleportTo(nether, l.getX(), 120, l.getZ(), 0f, 0f);
        }, End.CHANGED_DIMENSION);
    }

    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 300)
    public static void faceTimeFinitSansBarre(GameTestHelper helper) {
        couper(helper, "ft_barre", p -> p.essai().placer(p.l(), B, 1_000), End.NO_SIGNAL);
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_facetime_arret
    // ---------------------------------------------------------------------------------------------

    /** L'arrêt du serveur finit un appel en FaceTime : aucune poignée ne reste. */
    @GameTest(template = "test/plancher", batch = LOT_ARRET, timeoutTicks = 200)
    public static void lArretDuServeurFinitFaceTime(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_arret");
        AppelGameTests.Essai essai = p.essai();
        AntennaLoad.Breakdown[] veille = new AntennaLoad.Breakdown[2];
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    veille[0] = essai.conso(A);
                    veille[1] = essai.conso(B);
                    id[0] = enLigne(helper, p);
                    CallService.setCamera(p.l().joueur(), true);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "en FaceTime");
                    IEventBus bus = BusBuilder.builder().build();
                    CallService.register(bus);
                    bus.post(new ServerStoppingEvent(essai.serveur()));
                    AppelGameTests.finiPar(helper, id[0], End.SERVER_STOPPING);
                    helper.assertTrue(CallService.callOf(p.m().joueur()).isEmpty(), "aucun appel fantôme");
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(essai.conso(A).equals(veille[0]) && essai.conso(B).equals(veille[1]),
                            "consommation revenue à la veille : " + essai.conso(A) + " " + essai.conso(B));
                    trafic(helper, essai, 0, null, "après l'arrêt");
                    // Après l'arrêt, on rappelle et on se montre comme au premier jour.
                    int encore = enLigne(helper, p);
                    helper.assertTrue(CallService.setCamera(p.m().joueur(), true).isPresent(), "FaceTime comme avant");
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), encore), "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_facetime_urgence
    // ---------------------------------------------------------------------------------------------

    /** Une urgence décrochée n'a pas de caméra : refusée des deux bouts, le trafic reste un appel. */
    @GameTest(template = "test/plancher", batch = LOT_URGENCE, timeoutTicks = 300)
    public static void uneUrgenceNAPasDeCamera(GameTestHelper helper) {
        AppelGameTests.Essai essai = new AppelGameTests.Essai(helper);
        MinecraftServer srv = essai.serveur();
        JoueurDeTest f = essai.joueur("ft_ur_f");
        JoueurDeTest c = essai.joueur("ft_ur_c");
        JoueurDeTest s = essai.joueur("ft_ur_s");
        essai.fonder(f, A, "Ft ur Mairie");
        ItemStack phoneC = sansCarte(c);
        ItemStack phoneS = sansCarte(s);
        s.joueur().getInventory().clearContent();
        s.joueur().setItemInHand(InteractionHand.MAIN_HAND, phoneS);
        RoleSavedData.get(srv).book().assign(s.uuid(), "policier");
        ROLES.add(s.uuid());
        int[] urgence = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A), "antenne en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    CallService.Dial refus = CallService.dialFaceTime(c.joueur(), phoneC, false, "17");
                    helper.assertTrue(refus.outcome() == CallService.Outcome.FAILED && refus.callId() == 0
                            && refus.message() != null
                            && refus.message().getContents() instanceof TranslatableContents t
                            && t.getKey().equals("message.oneforallsurvival.call.facetime_emergency"),
                            "pas de FaceTime vers le 17 : " + refus.outcome());
                    helper.assertTrue(CallService.callOf(c.joueur()).isEmpty(), "rien ne sonne");
                    CallService.Dial d = CallService.dial(c.joueur(), phoneC, false, "17");
                    helper.assertTrue(d.outcome() == CallService.Outcome.RINGING, "le 17 sonne : " + d.outcome());
                    urgence[0] = d.callId();
                    helper.assertTrue(EmergencyService.answer(s.joueur(), PhoneItem.phoneId(phoneS).orElseThrow(),
                            urgence[0]), "le secours prend");
                    c.facetimesRecus();
                    s.facetimesRecus();
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    Call enLigne = appelDe(helper, c.joueur());
                    helper.assertTrue(enLigne.state() == CallBook.State.ACTIVE, "en ligne : " + enLigne);
                    helper.assertTrue(CallService.setCamera(c.joueur(), true).isEmpty(), "l'appelant : refusée");
                    helper.assertTrue(CallService.setCamera(s.joueur(), true).isEmpty(), "le secours : refusée");
                    helper.assertTrue(!appelDe(helper, c.joueur()).anyCamera(), "aucune caméra allumée");
                    helper.assertTrue(essai.conso(A).traffic() == PhoneConfig.antennaCallFe(),
                            "le trafic reste un appel : " + essai.conso(A));
                })
                .thenIdle(8)
                .thenExecute(() -> {
                    helper.assertTrue(c.facetimesRecus().isEmpty() && s.facetimesRecus().isEmpty(),
                            "aucune pose envoyée dans une urgence");
                    helper.assertTrue(CallService.hangUp(c.joueur(), appelDe(helper, c.joueur()).id()), "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }

    private static ItemStack sansCarte(JoueurDeTest j) {
        ItemStack phone = new ItemStack(PhoneRegistry.PHONE.get());
        PhoneItem.ensurePhoneId(phone);
        PhoneItem.store(phone, PhoneConfig.capacity());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, phone);
        return j.joueur().getItemInHand(InteractionHand.MAIN_HAND);
    }

    // ---------------------------------------------------------------------------------------------
    // Lot telephone_facetime_b
    // ---------------------------------------------------------------------------------------------

    /**
     * La batterie de chaque bout paie {@code facetimeDrainPerTick} en FaceTime au lieu de {@code drainPerTick} en appel,
     * écran fermé comme écran ouvert (l'écran ne fait pas payer moins cher). Fenêtres de cent tics, sur des blocs de vingt
     * payés d'avance, mesurées une fois le bloc en cours fini.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 600)
    public static void laBatterieEstAuDoubleEnFaceTime(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_pile");
        AppelGameTests.Essai essai = p.essai();
        int fenetre = 100;
        int[] avant = new int[2];
        int[][] cout = new int[3][2];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> enLigne(helper, p))
                .thenIdle(25)
                .thenExecute(() -> {
                    avant[0] = PhoneItem.stored(p.phoneM());
                    avant[1] = PhoneItem.stored(p.phoneL());
                })
                .thenIdle(fenetre)
                .thenExecute(() -> {
                    cout[0][0] = avant[0] - PhoneItem.stored(p.phoneM());
                    cout[0][1] = avant[1] - PhoneItem.stored(p.phoneL());
                    CallService.setCamera(p.l().joueur(), true);
                })
                // Le bloc de vingt tics en cours se finit au taux d'avant : on mesure après.
                .thenIdle(25)
                .thenExecute(() -> {
                    avant[0] = PhoneItem.stored(p.phoneM());
                    avant[1] = PhoneItem.stored(p.phoneL());
                })
                .thenIdle(fenetre)
                .thenExecute(() -> {
                    cout[1][0] = avant[0] - PhoneItem.stored(p.phoneM());
                    cout[1][1] = avant[1] - PhoneItem.stored(p.phoneL());
                    AppelPaquetsGameTests.ouvrir(helper, p.m());
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    avant[0] = PhoneItem.stored(p.phoneM());
                    avant[1] = PhoneItem.stored(p.phoneL());
                })
                .thenIdle(fenetre)
                .thenExecute(() -> {
                    cout[2][0] = avant[0] - PhoneItem.stored(p.phoneM());
                    cout[2][1] = avant[1] - PhoneItem.stored(p.phoneL());
                    int appel = PhoneConfig.drainPerTick() * fenetre;
                    int visio = PhoneConfig.facetimeDrainPerTick() * fenetre;
                    helper.assertTrue(PhoneConfig.facetimeDrainPerTick() == 2 * PhoneConfig.drainPerTick(),
                            "le double de l'écran : " + PhoneConfig.facetimeDrainPerTick());
                    helper.assertTrue(cout[0][0] == appel && cout[0][1] == appel, "en appel : " + appel + " attendus, vu "
                            + cout[0][0] + " et " + cout[0][1]);
                    helper.assertTrue(cout[1][0] == visio && cout[1][1] == visio, "en FaceTime (une caméra) : " + visio
                            + " attendus pour les deux bouts, vu " + cout[1][0] + " et " + cout[1][1]);
                    helper.assertTrue(cout[2][0] == visio && cout[2][1] == visio, "en FaceTime, écran ouvert d'un côté : "
                            + visio + " attendus, vu " + cout[2][0] + " et " + cout[2][1]);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Le profil part une fois puis les poses, à l'autre bout seulement ; rien caméra coupée, ni au joueur montré, ni à un
     * tiers ; « parle » vrai après un micro simulé, faux une seconde après.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 400)
    public static void laPoseNePartQuALAutreBoutCameraAllumee(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_pose");
        AppelGameTests.Essai essai = p.essai();
        JoueurDeTest tiers = essai.joueur("ft_pose_t");
        ItemStack phoneT = essai.ligne(essai.registre().byName("Ap ft_pose Lagon").orElseThrow(), tiers);
        essai.placer(tiers, B, 0);
        List<PhoneFaceTimePacket> versL = new ArrayList<>();
        List<PhoneFaceTimePacket> versM = new ArrayList<>();
        List<PhoneFaceTimePacket> versT = new ArrayList<>();
        int[] id = new int[1];
        Runnable relever = () -> {
            versL.addAll(p.l().facetimesRecus());
            versM.addAll(p.m().facetimesRecus());
            versT.addAll(tiers.facetimesRecus());
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> {
                    id[0] = enLigne(helper, p);
                    p.m().joueur().setXRot(20f);
                    p.l().joueur().setXRot(-10f);
                })
                // Caméras éteintes : aucune pose, malgré les têtes qui bougent et un micro qui parle.
                .thenExecute(() -> VoiceService.microphone(p.m().uuid(), new byte[] {1, 2, 3}))
                // La fenêtre « parle » (dix tics) passe avant d'allumer : la première pose a « parle » faux.
                .thenIdle(14)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(versL.isEmpty() && versM.isEmpty() && versT.isEmpty(),
                            "caméras éteintes : rien : " + versL + versM + versT);
                    CallService.setCamera(p.m().joueur(), true);
                })
                .thenIdle(8)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(!versL.isEmpty() && versL.get(0).kind() == PhoneFaceTimePacket.Kind.PROFILE
                            && versL.get(0).callId() == id[0] && versL.get(0).name().equals("ap_ft_pose_m"),
                            "l'appelé reçoit d'abord le profil de l'appelant : " + versL);
                    long profils = versL.stream().filter(q -> q.kind() == PhoneFaceTimePacket.Kind.PROFILE).count();
                    helper.assertTrue(profils == 1, "un seul profil : " + profils);
                    List<PhoneFaceTimePacket> poses = versL.stream().filter(q -> q.kind() == PhoneFaceTimePacket.Kind.POSE)
                            .toList();
                    helper.assertTrue(poses.size() == 1 && Math.round(poses.get(0).headPitch()) == 20,
                            "une pose, la tête à 20 degrés (rien ne change ensuite) : " + poses.stream()
                                    .map(q -> q.headPitch()).toList());
                    helper.assertTrue(versM.isEmpty(), "le joueur montré ne reçoit rien de lui-même : " + versM);
                    helper.assertTrue(versT.isEmpty(), "un tiers ne reçoit rien : " + versT);
                    versL.clear();
                    p.m().joueur().setXRot(-35f);
                    VoiceService.microphone(p.m().uuid(), new byte[] {9});
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    relever.run();
                    List<PhoneFaceTimePacket> poses = versL.stream().filter(q -> q.kind() == PhoneFaceTimePacket.Kind.POSE)
                            .toList();
                    helper.assertTrue(!poses.isEmpty(), "la tête a bougé : une pose part");
                    PhoneFaceTimePacket derniere = poses.get(poses.size() - 1);
                    helper.assertTrue(Math.round(derniere.headPitch()) == -35 && derniere.talking(),
                            "tangage -35 et « parle » après le micro : " + derniere.headPitch() + " " + derniere.talking());
                    helper.assertTrue(versL.stream().noneMatch(q -> q.kind() == PhoneFaceTimePacket.Kind.PROFILE),
                            "le profil ne repart pas");
                    versL.clear();
                })
                // Vingt tics sans micro : « parle » retombe.
                .thenIdle(20)
                .thenExecute(() -> {
                    relever.run();
                    List<PhoneFaceTimePacket> poses = versL.stream().filter(q -> q.kind() == PhoneFaceTimePacket.Kind.POSE)
                            .toList();
                    helper.assertTrue(!poses.isEmpty() && !poses.get(poses.size() - 1).talking(),
                            "une seconde sans micro : « parle » faux : " + poses.stream().map(q -> q.talking()).toList());
                    // Un micro coupé ne fait pas « parler » même si la voix passe.
                    versL.clear();
                    CallService.setMuted(p.m().joueur(), true);
                    VoiceService.microphone(p.m().uuid(), new byte[] {5});
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(versL.stream().noneMatch(q -> q.kind() == PhoneFaceTimePacket.Kind.POSE && q.talking()),
                            "micro coupé : pas de « parle » : " + versL);
                    CallService.setMuted(p.m().joueur(), false);
                    // Caméra coupée : plus rien, même si la tête bouge et qu'il parle.
                    CallService.setCamera(p.m().joueur(), false);
                    versL.clear();
                    p.m().joueur().setXRot(5f);
                    VoiceService.microphone(p.m().uuid(), new byte[] {7});
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(versL.isEmpty() && versM.isEmpty() && versT.isEmpty(),
                            "caméra coupée : aucune pose : " + versL + versM + versT);
                    // L'autre sens : la caméra de l'appelé ne montre que l'appelé, à l'appelant.
                    CallService.setCamera(p.l().joueur(), true);
                })
                .thenIdle(8)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(!versM.isEmpty() && versM.get(0).kind() == PhoneFaceTimePacket.Kind.PROFILE
                            && versM.get(0).name().equals("ap_ft_pose_l"), "l'appelant voit l'appelé : " + versM);
                    helper.assertTrue(versL.isEmpty() && versT.isEmpty(), "ni l'appelé lui-même ni un tiers : " + versL
                            + versT);
                    // Caméra rallumée plus tard : le profil repart.
                    versM.clear();
                    CallService.setCamera(p.l().joueur(), false);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    relever.run();
                    versM.clear();
                    CallService.setCamera(p.l().joueur(), true);
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    relever.run();
                    helper.assertTrue(versM.stream().anyMatch(q -> q.kind() == PhoneFaceTimePacket.Kind.PROFILE),
                            "caméra rallumée : le profil repart : " + versM);
                    helper.assertTrue(phoneT != null && CallService.callOf(tiers.joueur()).isEmpty(), "le tiers n'a pas d'appel");
                    CallService.hangUp(p.m().joueur(), id[0]);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Composer en FaceTime : rien ne se montre pendant la sonnerie, la caméra de l'appelant s'allume au décroché, les
     * deux bouts le savent (caméra à soi, caméra de l'autre). Refusé ou raté, rien ne reste : l'appel suivant, composé
     * normalement, n'a pas de caméra.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 300)
    public static void composerEnFaceTimeAllumeLaCameraAuDecroche(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_dial");
        AppelGameTests.Essai essai = p.essai();
        int[] id = new int[2];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> {
                    CallService.Dial d = CallService.dialFaceTime(p.m().joueur(), p.phoneM(), false, p.carteL().number());
                    helper.assertTrue(d.outcome() == CallService.Outcome.RINGING, "ça sonne : " + d.outcome());
                    id[0] = d.callId();
                    AppelPaquetsGameTests.vider(p.m(), p.l());
                    p.m().facetimesRecus();
                    p.l().facetimesRecus();
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    Call sonne = appelDe(helper, p.m().joueur());
                    helper.assertTrue(!sonne.anyCamera(), "aucune caméra pendant la sonnerie : " + sonne);
                    trafic(helper, essai, PhoneConfig.antennaCallFe(), TrafficKind.CALL, "sonnerie");
                    helper.assertTrue(p.l().facetimesRecus().isEmpty(), "rien d'envoyé pendant la sonnerie");
                    helper.assertTrue(CallService.answer(p.l().joueur(), id[0]), "il décroche");
                    Call ligne = appelDe(helper, p.m().joueur());
                    helper.assertTrue(ligne.callerCamera() && !ligne.calleeCamera() && ligne.state() == CallBook.State.ACTIVE,
                            "la caméra de l'appelant est allumée au décroché : " + ligne);
                    PhoneCallStatePacket chezM = dernier(helper, p.m().etatsAppelRecus(), "appelant");
                    PhoneCallStatePacket chezL = dernier(helper, p.l().etatsAppelRecus(), "appelé");
                    helper.assertTrue(chezM.phase() == Phase.ACTIVE && chezM.cameraMine() && !chezM.cameraTheirs(),
                            "l'appelant : ma caméra, pas la sienne : " + chezM);
                    helper.assertTrue(chezL.phase() == Phase.ACTIVE && !chezL.cameraMine() && chezL.cameraTheirs(),
                            "l'appelé : pas la mienne, la sienne : " + chezL);
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    trafic(helper, essai, PhoneConfig.antennaFacetimeFe(), TrafficKind.FACETIME, "en FaceTime dès le décroché");
                    List<PhoneFaceTimePacket> recus = p.l().facetimesRecus();
                    helper.assertTrue(!recus.isEmpty() && recus.get(0).kind() == PhoneFaceTimePacket.Kind.PROFILE,
                            "l'appelé voit l'appelant : " + recus);
                    helper.assertTrue(p.m().facetimesRecus().isEmpty(), "l'appelant ne reçoit rien de sa caméra");
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), id[0]), "raccroché");
                    // Un FaceTime refusé par l'appelé ne laisse rien derrière lui.
                    CallService.Dial refuse = CallService.dialFaceTime(p.m().joueur(), p.phoneM(), false,
                            p.carteL().number());
                    helper.assertTrue(refuse.outcome() == CallService.Outcome.RINGING, "il rappelle : " + refuse.outcome());
                    helper.assertTrue(CallService.decline(p.l().joueur(), refuse.callId()), "l'appelé refuse");
                    id[1] = AppelGameTests.sonner(helper, p.m(), p.phoneM(), p.carteL().number());
                    helper.assertTrue(CallService.answer(p.l().joueur(), id[1]), "décroché, composé normalement");
                    helper.assertTrue(!appelDe(helper, p.m().joueur()).anyCamera(),
                            "un appel normal n'a pas la caméra du FaceTime refusé : " + appelDe(helper, p.m().joueur()));
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), id[1]), "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Les gestes par paquet : allumer exige l'écran déverrouillé sur le téléphone de l'appel et le bon numéro d'appel ;
     * couper n'est jamais freiné ; un geste hors appel ne fait rien ; composer en FaceTime par paquet.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 300)
    public static void lesGestesDeCameraPassentParLesRegles(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_geste");
        AppelGameTests.Essai essai = p.essai();
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> {
                    id[0] = enLigne(helper, p);
                    AppelPaquetsGameTests.vider(p.m(), p.l());
                    // Écran ouvert mais verrouillé (aucun code choisi) : refusé.
                    AppelPaquetsGameTests.ouvrir(helper, p.m());
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, Integer.toString(id[0]), "");
                    helper.assertTrue(!appelDe(helper, p.m().joueur()).anyCamera(), "écran verrouillé : refusé");
                    AppelPaquetsGameTests.ecran(helper, p.m(), dev.oneforallsurvival.phone.PhoneActionPacket.Action.SETUP,
                            AppelPaquetsGameTests.CODE);
                    // Un autre numéro d'appel : refusé.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, Integer.toString(id[0] + 1), "");
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, "abc", "");
                    helper.assertTrue(!appelDe(helper, p.m().joueur()).anyCamera(), "mauvais numéro d'appel : refusé");
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, Integer.toString(id[0]), "");
                    helper.assertTrue(appelDe(helper, p.m().joueur()).callerCamera(), "déverrouillé, bon appel : allumée");
                    PhoneCallStatePacket etat = dernier(helper, p.m().etatsAppelRecus(), "après allumage");
                    helper.assertTrue(etat.cameraMine() && !etat.cameraTheirs(), "l'état le dit : " + etat);
                    // Couper n'est pas freiné : dans le même tic que l'allumage, sans oublier le frein.
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_OFF, Integer.toString(id[0]), "");
                    helper.assertTrue(!appelDe(helper, p.m().joueur()).anyCamera(), "couper n'est jamais freiné");
                    // Allumer juste après est freiné.
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, Integer.toString(id[0]), "");
                    helper.assertTrue(!appelDe(helper, p.m().joueur()).anyCamera(), "rallumer dans le même tic : freiné");
                    // Un geste de caméra de l'appelé qui n'a pas ouvert l'écran : rien (pas de session).
                    p.l().envoyer(new dev.oneforallsurvival.phone.call.PhoneCallActionPacket(1, Action.CAMERA_ON,
                            Integer.toString(id[0]), ""));
                    helper.assertTrue(!appelDe(helper, p.l().joueur()).calleeCamera(), "sans session ouverte : rien");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), id[0]), "raccroché");
                    helper.assertTrue(CallService.callOf(p.m().joueur()).isEmpty(), "fini");
                    // Hors appel : un geste de caméra ne fait rien.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.CAMERA_ON, Integer.toString(id[0]), "");
                    helper.assertTrue(CallService.callOf(p.m().joueur()).isEmpty(), "rien ne naît d'un geste hors appel");
                    // Composer en FaceTime par paquet.
                    AppelPaquetsGameTests.oublierFrein(helper, p.m().uuid());
                    AppelPaquetsGameTests.geste(helper, p.m(), Action.DIAL_FACETIME, p.carteL().number(), "");
                    Call sonne = appelDe(helper, p.m().joueur());
                    helper.assertTrue(sonne.state() == CallBook.State.RINGING && !sonne.anyCamera(), "ça sonne : " + sonne);
                    helper.assertTrue(CallService.answer(p.l().joueur(), sonne.id()), "il décroche");
                    helper.assertTrue(appelDe(helper, p.m().joueur()).callerCamera(), "FaceTime composé par paquet");
                    helper.assertTrue(CallService.hangUp(p.l().joueur(), sonne.id()), "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Un écouteur voit chaque changement de caméra une fois, et aucun quand rien ne change. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void lesEcouteursVoientChaqueChangementDeCamera(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "ft_ecoute");
        AppelGameTests.Essai essai = p.essai();
        List<Call> vus = new ArrayList<>();
        CallListener ecouteur = new CallListener() {
            @Override
            public void changed(Call call) {
                vus.add(call);
            }

            @Override
            public void ended(Call call, End reason) {}
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(essai.enService(A) && essai.enService(B), "antennes en service"))
                .thenExecute(() -> {
                    int id = enLigne(helper, p);
                    CallService.addListener(ecouteur);
                    try {
                        CallService.setCamera(p.m().joueur(), true);
                        CallService.setCamera(p.m().joueur(), true);
                        CallService.setCamera(p.l().joueur(), false);
                        CallService.setCamera(p.m().joueur(), false);
                    } finally {
                        CallService.removeListener(ecouteur);
                    }
                    helper.assertTrue(vus.size() == 2 && vus.get(0).callerCamera() && !vus.get(1).callerCamera(),
                            "deux vrais changements annoncés : " + vus.size());
                    helper.assertTrue(CallService.hangUp(p.m().joueur(), id), "raccroché");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
