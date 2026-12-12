package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.CentrifugeProcess;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.station.CentrifugeService.Result;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La centrifugeuse et le purificateur alimentés (lot M5, tâche 8) : il faut le coffret et le courant, le traitement
 * prend du temps (rien au tick 0, le résultat à la durée), une coupure le suspend et il reprend sans rien perdre, la
 * réfrigérée va 30 % plus vite, le purificateur suit la même règle, un citoyen est refusé, casser rend le contenu,
 * deux médecins ne le lancent qu'une fois. Chaque essai a son lot (le rayon du coffret dépasse l'espace d'un gabarit).
 * Les stations sont celles d'Hospitals quand le pack est là, des blocs d'essai du tag {@code test_stations} sinon ; les
 * recettes sont celles de {@code test_centrifuge.json} (or et fer vers cuivre et pépites ; émeraude et diamant vers
 * un objet du tag {@code test_purified}).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CentrifugeuseGameTests {

    static final String LOT_COFFRET = "hopital_centrifuge_coffret";
    static final String LOT_TEMPS = "hopital_centrifuge_temps";
    static final String LOT_COUPURE = "hopital_centrifuge_coupure";
    static final String LOT_FROID = "hopital_centrifuge_froid";
    static final String LOT_PURIF = "hopital_centrifuge_purif";
    static final String LOT_CITOYEN = "hopital_centrifuge_citoyen";
    static final String LOT_CASSE = "hopital_centrifuge_casse";
    static final String LOT_DEUX = "hopital_centrifuge_deux";

    static final BlockPos C = new BlockPos(2, 1, 2);
    static final BlockPos S = new BlockPos(4, 1, 2);
    static final Vec3 PRES = new Vec3(4.5, 1, 3.5);
    static final Vec3 LOIN = new Vec3(6.5, 1, 6.5);
    static final String KEY = "message.oneforallsurvival.centrifuge.";
    static final String NO_POWER = "message.oneforallsurvival.hospital.no_power";
    static final String DOCTOR_ONLY = "message.oneforallsurvival.hospital.doctor_only";

    private CentrifugeuseGameTests() {}

    // --- outils (partagés avec CentrifugeuseMenuGameTests) ---

    static void ranger(ServerLevel level) {
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_COFFRET)
    public static void apresCoffret(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_TEMPS)
    public static void apresTemps(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_COUPURE)
    public static void apresCoupure(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_FROID)
    public static void apresFroid(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_PURIF)
    public static void apresPurif(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CITOYEN)
    public static void apresCitoyen(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CASSE)
    public static void apresCasse(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_DEUX)
    public static void apresDeux(ServerLevel level) {
        ranger(level);
    }

    private static Block vraie(String nom, Block essai) {
        Block bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
        return bloc != null && bloc != Blocks.AIR ? bloc : essai;
    }

    static Block centrifugeuse() {
        return StationsGameTests.centrifugeuse();
    }

    static Block froide() {
        return vraie("refridgerated_centrifuge", Blocks.DRIED_KELP_BLOCK);
    }

    static Block purificateur() {
        return vraie("purifier", Blocks.SHROOMLIGHT);
    }

    /** Le coffret (plein ou à sec) et la station posés ; le geste du mod branché. */
    static CabinetBlockEntity salle(GameTestHelper helper, boolean alimente, Block station) {
        CentrifugeService.bind();
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, alimente);
        helper.setBlock(S, station);
        return coffret;
    }

    static void salleEnMarche(GameTestHelper helper, CabinetBlockEntity coffret) {
        helper.assertTrue(coffret.state() == MachineState.RUNNING && StationsGameTests.dansLaSalle(helper, coffret, S),
                "coffret en marche avec la station : " + coffret.state() + " salle " + coffret.room());
    }

    /** L'état de la station ; une assertion qui échoue (jamais une exception qui plante le serveur) quand il n'existe pas. */
    static StationData etat(GameTestHelper helper) {
        StationData d = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(S)).orElse(null);
        if (d == null) {
            helper.fail("la station n'a pas d'état (aucun coffret ne la possède)");
        }
        return d;
    }

    static void chargerFonte(GameTestHelper helper) {
        StationData d = etat(helper);
        d.set(0, new ItemStack(Items.GOLD_INGOT, 1));
        d.set(1, new ItemStack(Items.IRON_INGOT, 2));
    }

    static void chargerPurification(GameTestHelper helper) {
        StationData d = etat(helper);
        d.set(0, new ItemStack(Items.EMERALD, 1));
        d.set(1, new ItemStack(Items.DIAMOND, 1));
    }

    /** Le coffret est rechargé à chaque tick : la réserve de 6 000 FE ne suffit pas à 600 ticks de traitement. */
    static void alimenter(CabinetBlockEntity coffret) {
        coffret.energy().receiveEnergy(200, false);
    }

    static JoueurDeTest medecin(SoinsGameTests.Scene scene, String nom, Vec3 place) {
        return StationsGameTests.joueur(scene, nom, RoleBook.DOCTOR_ROLE_ID, place);
    }

    /** Le geste du bouton « Lancer » : un paquet, repassé par le serveur. */
    static boolean lancer(GameTestHelper helper, JoueurDeTest j) {
        return HospitalPackets.handleAction(j.joueur(), helper.absolutePos(S), HospitalPackets.ACTION_START);
    }

    static boolean vide(StationData d, int... cases) {
        for (int i : cases) {
            if (!d.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    static String contenu(StationData d) {
        return d == null ? "absent" : d.toTag().toString();
    }

    // --- les essais ---

    /** Sans coffret, ou coffret sans courant, rien ne part, avec un message ; avec le courant, ça part. */
    @GameTest(template = "test/plancher", batch = LOT_COFFRET, timeoutTicks = 300)
    public static void ilFautLeCoffret(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CentrifugeService.bind();
        // la station seule : aucun coffret ne la sert
        helper.setBlock(S, centrifugeuse());
        JoueurDeTest med = medecin(scene, "CoffMed", PRES);
        CabinetBlockEntity[] coffret = new CabinetBlockEntity[1];
        helper.startSequence()
                .thenExecute(() -> {
                    med.clesRecues();
                    helper.assertTrue(CentrifugeService.start(med.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.NO_POWER, "sans coffret : refusé");
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    helper.assertTrue(med.clesRecues().contains(NO_POWER), "message « sans courant »");
                    helper.assertTrue(med.joueur().containerMenu == med.joueur().inventoryMenu, "aucun menu");
                    helper.assertTrue(PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(S)).isEmpty(),
                            "aucun état de station sans coffret");
                    // un coffret sans courant
                    coffret[0] = StationsGameTests.poserCoffret(helper, C, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret[0] != null && coffret[0].state() == MachineState.NO_POWER
                        && StationsGameTests.dansLaSalle(helper, coffret[0], S), "coffret sans courant avec la station"))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    med.clesRecues();
                    helper.assertTrue(!lancer(helper, med), "le paquet est refusé sans courant");
                    helper.assertTrue(med.clesRecues().contains(NO_POWER), "message « sans courant » au paquet");
                    helper.assertTrue(!etat(helper).running(), "rien ne tourne");
                    helper.assertTrue(CentrifugeService.start(med.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.NO_POWER, "le service refuse sans courant");
                    for (int i = 0; i < 40; i++) {
                        coffret[0].energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret[0] != null, "coffret posé"))
                .thenWaitUntil(() -> salleEnMarche(helper, coffret[0]))
                .thenExecute(() -> {
                    helper.assertTrue(lancer(helper, med) && etat(helper).running(), "avec le courant : ça part (témoin)");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Rien au tick 0, rien à mi-parcours, le résultat à la durée ; la charge n'est déclarée que pendant le traitement. */
    @GameTest(template = "test/plancher", batch = LOT_TEMPS, timeoutTicks = 1200)
    public static void leTraitementPrendDuTemps(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, centrifugeuse());
        JoueurDeTest med = medecin(scene, "TempsMed", PRES);
        int duree = CentrifugeProcess.duration(StationKind.CENTRIFUGE, false);
        int veille = HospitalConfig.cabinetStandby();
        int charge = HospitalConfig.centrifugeLoad();
        long[] debut = new long[1];
        int[] avant = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    helper.assertTrue(lancer(helper, med), "le geste arrive à la station");
                    debut[0] = helper.getLevel().getGameTime();
                    StationData d = etat(helper);
                    helper.assertTrue(d.running() && d.progress() == 0 && d.total() == duree && duree == 600,
                            "au tick 0 : en marche, progression 0, durée " + duree + " : " + contenu(d));
                    helper.assertTrue(vide(d, 2, 3), "au tick 0, rien dans les sorties");
                    helper.assertTrue(d.get(0).is(Items.GOLD_INGOT) && d.get(1).getCount() == 2,
                            "au tick 0, les entrées sont toujours là");
                })
                .thenExecuteAfter(2, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(
                        avant[0] - coffret.energy().getEnergyStored() == (veille + charge) * 10,
                        "pendant le traitement : veille + charge sur 10 ticks : " + avant[0] + " puis "
                                + coffret.energy().getEnergyStored()))
                .thenExecuteAfter(88, () -> {
                    StationData d = etat(helper);
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    helper.assertTrue(d.running() && Math.abs(d.progress() - ecoule) <= 2 && vide(d, 2, 3),
                            "à 100 ticks : la progression suit le temps (" + d.progress() + " pour " + ecoule
                                    + "), toujours rien dans les sorties");
                })
                .thenWaitUntil(() -> {
                    alimenter(coffret);
                    helper.assertTrue(!etat(helper).running(), "le traitement doit finir");
                })
                .thenExecute(() -> {
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    StationData d = etat(helper);
                    helper.assertTrue(ecoule >= duree && ecoule <= duree + 5,
                            "fini à la durée : " + ecoule + " ticks pour " + duree);
                    helper.assertTrue(d.get(2).is(Items.COPPER_INGOT) && d.get(2).getCount() == 1
                            && d.get(3).is(Items.GOLD_NUGGET) && d.get(3).getCount() == 2 && vide(d, 0, 1),
                            "le résultat est dans les cases, les entrées consommées : " + contenu(d));
                    helper.assertTrue(d.progress() == 0 && d.total() == 0 && !d.running(), "le traitement est remis à zéro");
                })
                .thenExecuteAfter(5, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(avant[0] - coffret.energy().getEnergyStored() == veille * 10,
                            "après le traitement : la veille seule : " + avant[0] + " puis " + coffret.energy().getEnergyStored());
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Une coupure suspend sans rien perdre ; le courant revenu, le traitement reprend où il s'était arrêté. */
    @GameTest(template = "test/plancher", batch = LOT_COUPURE, timeoutTicks = 1500)
    public static void uneCoupureSuspendEtReprend(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, centrifugeuse());
        JoueurDeTest med = medecin(scene, "CoupMed", PRES);
        int duree = CentrifugeProcess.duration(StationKind.CENTRIFUGE, false);
        long[] debut = new long[1];
        int[] arret = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    helper.assertTrue(lancer(helper, med), "le traitement part");
                    debut[0] = helper.getLevel().getGameTime();
                })
                .thenExecuteAfter(100, () -> coffret.drainEnergy(Integer.MAX_VALUE))
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure constatée"))
                .thenExecuteAfter(2, () -> {
                    StationData d = etat(helper);
                    arret[0] = d.progress();
                    helper.assertTrue(d.running() && arret[0] > 90 && arret[0] < duree,
                            "arrêté en cours de route : " + contenu(d));
                })
                .thenExecuteAfter(120, () -> {
                    StationData d = etat(helper);
                    helper.assertTrue(d.progress() == arret[0] && d.running() && d.total() == duree,
                            "pendant la coupure rien n'avance ni ne se perd : " + d.progress() + " pour " + arret[0]);
                    helper.assertTrue(d.get(0).is(Items.GOLD_INGOT) && d.get(1).getCount() == 2 && vide(d, 2, 3),
                            "le contenu est intact pendant la coupure : " + contenu(d));
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecuteAfter(30, () -> {
                    StationData d = etat(helper);
                    helper.assertTrue(d.progress() > arret[0] && d.progress() < arret[0] + 40,
                            "le courant revenu, ça reprend où ça s'était arrêté : " + d.progress() + " pour " + arret[0]);
                })
                .thenWaitUntil(() -> {
                    alimenter(coffret);
                    helper.assertTrue(!etat(helper).running(), "le traitement doit finir");
                })
                .thenExecute(() -> {
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    StationData d = etat(helper);
                    helper.assertTrue(ecoule >= duree + 120, "la pause s'ajoute à la durée : " + ecoule + " pour " + duree);
                    helper.assertTrue(d.get(2).is(Items.COPPER_INGOT) && d.get(3).is(Items.GOLD_NUGGET)
                            && d.get(3).getCount() == 2 && vide(d, 0, 1), "le résultat est complet : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** La réfrigérée va 30 % plus vite (C3) : même résultat, 420 ticks au lieu de 600. */
    @GameTest(template = "test/plancher", batch = LOT_FROID, timeoutTicks = 1000)
    public static void laRefrigereeVaPlusVite(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, froide());
        JoueurDeTest med = medecin(scene, "FroidMed", PRES);
        int normale = CentrifugeProcess.duration(StationKind.CENTRIFUGE, false);
        int froide = CentrifugeProcess.duration(StationKind.CENTRIFUGE, true);
        long[] debut = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    helper.assertTrue(froide == 420 && normale == 600 && froide == Math.round(normale * 0.7),
                            "420 contre 600 ticks : " + froide + " " + normale);
                    chargerFonte(helper);
                    helper.assertTrue(lancer(helper, med), "le traitement part");
                    debut[0] = helper.getLevel().getGameTime();
                    helper.assertTrue(etat(helper).total() == froide, "durée de la réfrigérée : " + etat(helper).total());
                })
                .thenWaitUntil(() -> {
                    alimenter(coffret);
                    helper.assertTrue(!etat(helper).running(), "le traitement doit finir");
                })
                .thenExecute(() -> {
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    StationData d = etat(helper);
                    helper.assertTrue(ecoule >= froide && ecoule <= froide + 5 && ecoule < normale,
                            "fini à 420 ticks, avant les 600 d'une centrifugeuse ordinaire : " + ecoule);
                    helper.assertTrue(d.get(2).is(Items.COPPER_INGOT) && d.get(3).is(Items.GOLD_NUGGET)
                            && d.get(3).getCount() == 2, "même résultat : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Le purificateur suit la règle de la centrifugeuse (C4) : 20 s, sa charge, suspendu par une coupure, sorties du tag. */
    @GameTest(template = "test/plancher", batch = LOT_PURIF, timeoutTicks = 1200)
    public static void lePurificateurSuitLaMemeRegle(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, purificateur());
        JoueurDeTest med = medecin(scene, "PurifMed", PRES);
        int duree = CentrifugeProcess.duration(StationKind.PURIFIER, false);
        int veille = HospitalConfig.cabinetStandby();
        int charge = HospitalConfig.purifierLoad();
        long[] debut = new long[1];
        int[] avant = new int[1];
        int[] arret = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    chargerPurification(helper);
                    helper.assertTrue(lancer(helper, med), "le traitement part");
                    debut[0] = helper.getLevel().getGameTime();
                    StationData d = etat(helper);
                    helper.assertTrue(duree == 400 && d.total() == duree && d.progress() == 0 && vide(d, 2, 3),
                            "20 s, rien au tick 0 : " + contenu(d));
                })
                .thenExecuteAfter(2, () -> avant[0] = coffret.energy().getEnergyStored())
                .thenExecuteAfter(10, () -> helper.assertTrue(
                        avant[0] - coffret.energy().getEnergyStored() == (veille + charge) * 10,
                        "le purificateur déclare sa charge : " + avant[0] + " puis " + coffret.energy().getEnergyStored()))
                .thenExecuteAfter(40, () -> coffret.drainEnergy(Integer.MAX_VALUE))
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure constatée"))
                .thenExecuteAfter(2, () -> arret[0] = etat(helper).progress())
                .thenExecuteAfter(60, () -> {
                    StationData d = etat(helper);
                    helper.assertTrue(d.progress() == arret[0] && d.running() && vide(d, 2, 3),
                            "coupé : suspendu sans rien perdre : " + contenu(d));
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> {
                    alimenter(coffret);
                    helper.assertTrue(!etat(helper).running(), "le traitement doit finir");
                })
                .thenExecute(() -> {
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    StationData d = etat(helper);
                    Item tire = d.get(2).getItem();
                    helper.assertTrue(ecoule >= duree + 60, "pause comprise : " + ecoule + " pour " + duree);
                    helper.assertTrue(List.of(Items.LAPIS_LAZULI, Items.QUARTZ, Items.AMETHYST_SHARD).contains(tire)
                            && d.get(3).is(tire) && d.get(2).getCount() == 1 && d.get(3).getCount() == 1 && vide(d, 0, 1),
                            "deux objets identiques du tag, entrées consommées : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Réservé au médecin (Q3) : le clic, le paquet et le service refusent un citoyen ; le médecin, lui, peut. */
    @GameTest(template = "test/plancher", batch = LOT_CITOYEN, timeoutTicks = 300)
    public static void unCitoyenEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, centrifugeuse());
        helper.setBlock(S.south(), purificateur());
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "CitCent", RoleBook.DEFAULT_ROLE_ID, PRES);
        JoueurDeTest med = medecin(scene, "CitMed", new Vec3(5.5, 1, 4.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && StationsGameTests.dansLaSalle(helper, coffret, S)
                        && StationsGameTests.dansLaSalle(helper, coffret, S.south()), "coffret avec les deux stations"))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    citoyen.clesRecues();
                    StationsGameTests.clic(helper, citoyen, S, ItemStack.EMPTY, false);
                    helper.assertTrue(citoyen.clesRecues().contains(DOCTOR_ONLY), "message « médecin seulement »");
                    helper.assertTrue(citoyen.joueur().containerMenu == citoyen.joueur().inventoryMenu,
                            "aucun menu pour un citoyen");
                    helper.assertTrue(!lancer(helper, citoyen) && !etat(helper).running(), "le paquet d'un citoyen est refusé");
                    helper.assertTrue(CentrifugeService.start(citoyen.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.NO_ROLE, "le service refuse un citoyen");
                    helper.assertTrue(CentrifugeService.start(citoyen.joueur(), helper.getLevel(),
                            helper.absolutePos(S.south())) == Result.NO_ROLE, "le purificateur aussi");
                    helper.assertTrue(!etat(helper).running() && etat(helper).get(0).is(Items.GOLD_INGOT),
                            "rien n'a bougé : " + contenu(etat(helper)));
                    // témoin : le médecin
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    helper.assertTrue(med.joueur().containerMenu != med.joueur().inventoryMenu,
                            "le médecin ouvre le menu (témoin)");
                    helper.assertTrue(lancer(helper, med) && etat(helper).running(), "le médecin lance (témoin)");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Casser la station en plein traitement rend tout ce qu'elle tenait ; rien n'apparaît ensuite. */
    @GameTest(template = "test/plancher", batch = LOT_CASSE, timeoutTicks = 400)
    public static void casserRendLeContenu(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, centrifugeuse());
        JoueurDeTest med = medecin(scene, "CasseMed", LOIN);
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    helper.assertTrue(lancer(helper, med), "le traitement part");
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(etat(helper).progress() > 30, "en cours : " + contenu(etat(helper)));
                    // un bloc remplacé sans événement : le relevé de la salle le voit
                    helper.setBlock(S, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(StationsGameTests.compter(helper, S, Items.GOLD_INGOT) == 1
                        && StationsGameTests.compter(helper, S, Items.IRON_INGOT) == 2,
                        "le contenu tombe : or " + StationsGameTests.compter(helper, S, Items.GOLD_INGOT)
                                + ", fer " + StationsGameTests.compter(helper, S, Items.IRON_INGOT)))
                .thenExecute(() -> helper.assertTrue(!coffret.holdsStation(helper.absolutePos(S)),
                        "l'état de la station cassée est oublié (plus de traitement)"))
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(StationsGameTests.compter(helper, S, Items.COPPER_INGOT) == 0
                            && StationsGameTests.compter(helper, S, Items.GOLD_NUGGET) == 0,
                            "aucun résultat n'apparaît après la casse");
                    helper.assertTrue(StationsGameTests.compter(helper, S, Items.GOLD_INGOT) == 1
                            && StationsGameTests.compter(helper, S, Items.IRON_INGOT) == 2, "rien de perdu ni de doublé");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Deux médecins qui cliquent « Lancer » ne le lancent qu'une fois : le second est prévenu, rien ne repart de zéro. */
    @GameTest(template = "test/plancher", batch = LOT_DEUX, timeoutTicks = 400)
    public static void deuxMedecinsNeLancentPasDeuxFois(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true, centrifugeuse());
        JoueurDeTest a = medecin(scene, "DeuxA", PRES);
        JoueurDeTest b = medecin(scene, "DeuxB", new Vec3(5.5, 1, 3.5));
        int[] progression = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    chargerFonte(helper);
                    a.clesRecues();
                    b.clesRecues();
                    helper.assertTrue(CentrifugeService.start(a.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.STARTED, "le premier lance");
                    helper.assertTrue(CentrifugeService.start(b.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.BUSY, "le second est refusé : déjà en cours");
                })
                .thenExecuteAfter(50, () -> {
                    progression[0] = etat(helper).progress();
                    helper.assertTrue(progression[0] >= 45, "le traitement n'a pas été remis à zéro : " + progression[0]);
                    helper.assertTrue(lancer(helper, b), "le paquet du second arrive à la station");
                    helper.assertTrue(b.clesRecues().contains(KEY + "busy"), "le second lit « déjà en cours »");
                    helper.assertTrue(etat(helper).progress() >= progression[0] && etat(helper).running(),
                            "toujours le même traitement : " + contenu(etat(helper)));
                    // le reste du temps, d'un coup : la fin ne donne qu'un résultat
                    StationData d = etat(helper);
                    CentrifugeProcess.next(StationKind.CENTRIFUGE, d, true, 10_000);
                    helper.assertTrue(!d.running() && d.get(2).getCount() == 1 && d.get(3).getCount() == 2 && vide(d, 0, 1),
                            "un seul résultat, jamais deux : " + contenu(d));
                    helper.assertTrue(CentrifugeService.start(a.joueur(), helper.getLevel(), helper.absolutePos(S))
                            == Result.NOTHING_TO_DO, "les sorties pleines : rien à relancer");
                    scene.ranger();
                })
                .thenSucceed();
    }
}
