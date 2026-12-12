package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.CentrifugeProcess;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.station.CentrifugeService.Result;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.station.StationMenu;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le menu à quatre cases de la centrifugeuse et du purificateur (lot M5, tâche 8) : les cases survivent à la
 * fermeture et au rechargement, les entrées sont verrouillées pendant un traitement, le menu suit le serveur, le paquet
 * « Lancer » est revérifié, le menu se ferme quand le bloc disparaît, un purificateur ne fait pas le travail d'une
 * centrifugeuse, et (avec le pack) les conversions sont celles d'Hospitals.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CentrifugeuseMenuGameTests {

    static final String LOT_CASES = "hopital_centrifuge_cases";
    static final String LOT_VERROU = "hopital_centrifuge_verrou";
    static final String LOT_DONNEES = "hopital_centrifuge_donnees";
    static final String LOT_PAQUET = "hopital_centrifuge_paquet";
    static final String LOT_FERME = "hopital_centrifuge_ferme";
    static final String LOT_GENRES = "hopital_centrifuge_genres";
    static final String LOT_HOSPITALS = "hopital_centrifuge_hospitals";

    private static final BlockPos S = CentrifugeuseGameTests.S;

    private CentrifugeuseMenuGameTests() {}

    @AfterBatch(batch = LOT_CASES)
    public static void apresCases(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_VERROU)
    public static void apresVerrou(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_DONNEES)
    public static void apresDonnees(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_PAQUET)
    public static void apresPaquet(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_FERME)
    public static void apresFerme(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_GENRES)
    public static void apresGenres(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_HOSPITALS)
    public static void apresHospitals(ServerLevel level) {
        CentrifugeuseGameTests.ranger(level);
    }

    private static StationMenu menu(JoueurDeTest j) {
        return j.joueur().containerMenu instanceof StationMenu m ? m : null;
    }

    /** Pose {@code pile} dans la case du menu comme le ferait un joueur : la pile en main, un clic. */
    private static void poser(JoueurDeTest j, int casse, ItemStack pile) {
        StationMenu m = menu(j);
        m.setCarried(pile);
        m.clicked(casse, 0, ClickType.PICKUP, j.joueur());
    }

    // --- les essais ---

    /** Rien n'est perdu à la fermeture du menu ni au rechargement du coffret ; le menu rouvert montre le même contenu. */
    @GameTest(template = "test/plancher", batch = LOT_CASES, timeoutTicks = 300)
    public static void lesCasesSurvivent(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "CasesMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> CentrifugeuseGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    helper.assertTrue(menu(med) != null, "le clic ouvre le menu de la station (quatre cases)");
                    helper.assertTrue(menu(med).slots.size() == 4 + 36, "4 cases de station + l'inventaire");
                    poser(med, 0, new ItemStack(Items.GOLD_INGOT, 1));
                    poser(med, 1, new ItemStack(Items.IRON_INGOT, 2));
                    StationData d = CentrifugeuseGameTests.etat(helper);
                    helper.assertTrue(d.get(0).is(Items.GOLD_INGOT) && d.get(1).is(Items.IRON_INGOT)
                            && d.get(1).getCount() == 2, "les cases du menu sont celles de la station : " + CentrifugeuseGameTests.contenu(d));
                    // une case de sortie ne reçoit rien
                    poser(med, 2, new ItemStack(Items.DIAMOND, 1));
                    helper.assertTrue(CentrifugeuseGameTests.vide(d, 2), "une sortie ne reçoit rien");
                    med.joueur().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    menu(med).setCarried(ItemStack.EMPTY);
                    med.joueur().closeContainer();
                    helper.assertTrue(med.joueur().containerMenu == med.joueur().inventoryMenu, "menu fermé");
                    helper.assertTrue(d.get(0).is(Items.GOLD_INGOT) && d.get(1).getCount() == 2,
                            "rien n'est perdu à la fermeture : " + CentrifugeuseGameTests.contenu(d));
                    // le coffret écrit puis relit : même contenu
                    coffret.stationChanged();
                    CompoundTag sauvegarde = coffret.saveWithFullMetadata();
                    BlockEntity relu = BlockEntity.loadStatic(helper.absolutePos(CentrifugeuseGameTests.C),
                            coffret.getBlockState(), sauvegarde);
                    StationData apres = relu instanceof CabinetBlockEntity c
                            ? c.stationData(helper.absolutePos(S)).orElse(null) : null;
                    helper.assertTrue(apres != null && apres.get(0).is(Items.GOLD_INGOT) && apres.get(1).getCount() == 2
                            && CentrifugeuseGameTests.vide(apres, 2, 3), "rien n'est perdu au rechargement : "
                            + CentrifugeuseGameTests.contenu(apres));
                    // le menu rouvert montre ce contenu
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    helper.assertTrue(menu(med) != null && menu(med).getSlot(0).getItem().is(Items.GOLD_INGOT)
                            && menu(med).getSlot(1).getItem().getCount() == 2, "le menu rouvert montre le contenu");
                    med.joueur().closeContainer();
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Pendant le traitement les entrées sont verrouillées ; les sorties ne se reprennent qu'à la fin. */
    @GameTest(template = "test/plancher", batch = LOT_VERROU, timeoutTicks = 300)
    public static void leMenuVerrouilleLesEntrees(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "VerrouMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> CentrifugeuseGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    CentrifugeuseGameTests.chargerFonte(helper);
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    StationMenu m = menu(med);
                    helper.assertTrue(m != null && m.getSlot(0).mayPickup(med.joueur()) && m.getSlot(0).mayPlace(
                            new ItemStack(Items.GOLD_INGOT)), "avant le départ, les entrées se manipulent");
                    helper.assertTrue(CentrifugeuseGameTests.lancer(helper, med), "le traitement part");
                    helper.assertTrue(!m.getSlot(0).mayPickup(med.joueur()) && !m.getSlot(1).mayPickup(med.joueur())
                            && !m.getSlot(0).mayPlace(new ItemStack(Items.GOLD_INGOT)), "pendant, les entrées sont verrouillées");
                    helper.assertTrue(!m.getSlot(2).mayPlace(new ItemStack(Items.GOLD_INGOT))
                            && !m.getSlot(3).mayPlace(new ItemStack(Items.GOLD_INGOT)), "une sortie ne reçoit jamais rien");
                    // tentative de reprise à la souris, au clic majuscule, au Q
                    m.clicked(0, 0, ClickType.PICKUP, med.joueur());
                    helper.assertTrue(m.getCarried().isEmpty(), "rien ne se prend à la souris");
                    m.clicked(1, 0, ClickType.QUICK_MOVE, med.joueur());
                    m.clicked(0, 1, ClickType.THROW, med.joueur());
                    StationData d = CentrifugeuseGameTests.etat(helper);
                    helper.assertTrue(d.get(0).is(Items.GOLD_INGOT) && d.get(1).getCount() == 2 && d.running(),
                            "le contenu est toujours là : " + CentrifugeuseGameTests.contenu(d));
                    helper.assertTrue(StationsGameTests.compter(helper, S, Items.GOLD_INGOT) == 0
                            && StationsGameTests.compter(helper, S, Items.IRON_INGOT) == 0, "rien n'a été jeté");
                    // la fin d'un coup : les sorties se reprennent, les entrées se rouvrent
                    CentrifugeProcess.next(StationKind.CENTRIFUGE, d, true, 10_000);
                    helper.assertTrue(!d.running(), "fini");
                    helper.assertTrue(m.getSlot(0).mayPlace(new ItemStack(Items.GOLD_INGOT)), "les entrées se rouvrent");
                    m.clicked(2, 0, ClickType.PICKUP, med.joueur());
                    helper.assertTrue(m.getCarried().is(Items.COPPER_INGOT) && CentrifugeuseGameTests.vide(d, 2),
                            "la sortie se reprend : " + m.getCarried());
                    m.setCarried(ItemStack.EMPTY);
                    med.joueur().closeContainer();
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Les cinq nombres du menu suivent la station : prêt, en marche, progression, courant. */
    @GameTest(template = "test/plancher", batch = LOT_DONNEES, timeoutTicks = 400)
    public static void leMenuSuitLaStation(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "DonMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> CentrifugeuseGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    StationMenu m = menu(med);
                    helper.assertTrue(m != null && !m.ready() && !m.running() && m.powered() && m.total() == 0,
                            "vide : ni prêt ni en marche, alimenté");
                    CentrifugeuseGameTests.chargerFonte(helper);
                    helper.assertTrue(m.ready() && !m.running(), "chargé : prêt");
                    helper.assertTrue(CentrifugeuseGameTests.lancer(helper, med), "lancé");
                })
                .thenExecuteAfter(30, () -> {
                    StationMenu m = menu(med);
                    helper.assertTrue(m.running() && !m.ready() && m.total() == 600 && m.progress() >= 25
                            && m.progress() <= 32, "en cours : " + m.progress() + " sur " + m.total());
                    coffret.drainEnergy(Integer.MAX_VALUE);
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure constatée"))
                .thenExecuteAfter(2, () -> {
                    StationMenu m = menu(med);
                    helper.assertTrue(m.running() && !m.powered(), "coupé : en marche mais sans courant");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Le paquet « Lancer » est revérifié par le serveur : portée, rôle, cases. */
    @GameTest(template = "test/plancher", batch = LOT_PAQUET, timeoutTicks = 300)
    public static void lePaquetLancerEstVerifie(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "PaqMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> CentrifugeuseGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    BlockPos abs = helper.absolutePos(S);
                    // cases vides : le paquet arrive, le serveur dit qu'il n'y a rien à traiter
                    med.clesRecues();
                    helper.assertTrue(HospitalPackets.handleAction(med.joueur(), abs, HospitalPackets.ACTION_START),
                            "le paquet est remis à la station");
                    helper.assertTrue(med.clesRecues().contains(CentrifugeuseGameTests.KEY + "nothing")
                            && !CentrifugeuseGameTests.etat(helper).running(), "cases vides : rien à traiter, rien ne tourne");
                    CentrifugeuseGameTests.chargerFonte(helper);
                    // un médecin trop loin : paquet forgé refusé
                    Vec3 loin = helper.absoluteVec(new Vec3(40.5, 1, 4.5));
                    med.joueur().teleportTo(loin.x, loin.y, loin.z);
                    helper.assertTrue(!HospitalPackets.handleAction(med.joueur(), abs, HospitalPackets.ACTION_START)
                            && !CentrifugeuseGameTests.etat(helper).running(), "trop loin : refusé");
                    Vec3 pres = helper.absoluteVec(CentrifugeuseGameTests.PRES);
                    med.joueur().teleportTo(pres.x, pres.y, pres.z);
                    // un geste inconnu
                    helper.assertTrue(!HospitalPackets.handleAction(med.joueur(), abs, 7), "geste inconnu : refusé");
                    helper.assertTrue(HospitalPackets.handleAction(med.joueur(), abs, HospitalPackets.ACTION_START)
                            && CentrifugeuseGameTests.etat(helper).running(), "à portée, chargé : ça part");
                    // un bloc qui n'est pas une station
                    helper.setBlock(S.east(), Blocks.GOLD_BLOCK);
                    helper.assertTrue(!HospitalPackets.handleAction(med.joueur(), helper.absolutePos(S.east()),
                            HospitalPackets.ACTION_START), "ce n'est pas une station");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** F8 : le menu reste ouvert tant que le bloc est là, et se ferme quand il disparaît. */
    @GameTest(template = "test/plancher", batch = LOT_FERME, timeoutTicks = 300)
    public static void leMenuSeFermeQuandLeBlocDisparait(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "FermeMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> CentrifugeuseGameTests.salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    StationsGameTests.clic(helper, med, S, ItemStack.EMPTY, false);
                    helper.assertTrue(menu(med) != null, "menu ouvert");
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(menu(med) != null, "toujours ouvert tant que le bloc est là");
                    helper.setBlock(S, Blocks.AIR);
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(med.joueur().containerMenu == med.joueur().inventoryMenu,
                            "le bloc a disparu : le menu est fermé");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Un purificateur ne fait pas le travail d'une centrifugeuse (et inversement) ; sorties pleines : rien à lancer. */
    @GameTest(template = "test/plancher", batch = LOT_GENRES, timeoutTicks = 300)
    public static void chaqueMachineSaTable(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = CentrifugeuseGameTests.salle(helper, true, CentrifugeuseGameTests.centrifugeuse());
        helper.setBlock(S.south(), CentrifugeuseGameTests.purificateur());
        JoueurDeTest med = CentrifugeuseGameTests.medecin(scene, "GenMed", CentrifugeuseGameTests.PRES);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && StationsGameTests.dansLaSalle(helper, coffret, S)
                        && StationsGameTests.dansLaSalle(helper, coffret, S.south()), "coffret avec les deux stations"))
                .thenExecute(() -> {
                    BlockPos centrifugeuse = helper.absolutePos(S);
                    BlockPos purificateur = helper.absolutePos(S.south());
                    StationData c = CentrifugeuseGameTests.etat(helper);
                    StationData p = dev.oneforallsurvival.hospital.power.PoweredRooms
                            .stationData(helper.getLevel(), purificateur).orElse(null);
                    helper.assertTrue(p != null, "l'état du purificateur existe");
                    // les entrées du purificateur dans la centrifugeuse, et inversement
                    c.set(0, new ItemStack(Items.EMERALD));
                    c.set(1, new ItemStack(Items.DIAMOND));
                    p.set(0, new ItemStack(Items.GOLD_INGOT));
                    p.set(1, new ItemStack(Items.IRON_INGOT, 2));
                    helper.assertTrue(CentrifugeService.start(med.joueur(), helper.getLevel(), centrifugeuse)
                            == Result.NOTHING_TO_DO, "la centrifugeuse ne purifie pas");
                    helper.assertTrue(CentrifugeService.start(med.joueur(), helper.getLevel(), purificateur)
                            == Result.NOTHING_TO_DO, "le purificateur ne centrifuge pas");
                    helper.assertTrue(!c.running() && !p.running(), "rien ne tourne");
                    // chacun avec ses entrées
                    c.set(0, new ItemStack(Items.GOLD_INGOT));
                    c.set(1, new ItemStack(Items.IRON_INGOT, 2));
                    p.set(0, new ItemStack(Items.EMERALD));
                    p.set(1, new ItemStack(Items.DIAMOND));
                    helper.assertTrue(CentrifugeService.start(med.joueur(), helper.getLevel(), centrifugeuse) == Result.STARTED
                            && CentrifugeService.start(med.joueur(), helper.getLevel(), purificateur) == Result.STARTED,
                            "chacun avec ses entrées : ça part");
                    // des sorties déjà pleines : la recette ne se relance pas
                    CentrifugeProcess.next(StationKind.CENTRIFUGE, c, true, 10_000);
                    c.set(0, new ItemStack(Items.GOLD_INGOT));
                    c.set(1, new ItemStack(Items.IRON_INGOT, 2));
                    helper.assertTrue(!c.get(2).isEmpty() && CentrifugeService.start(med.joueur(), helper.getLevel(),
                            centrifugeuse) == Result.NOTHING_TO_DO, "sorties pleines : on les vide d'abord");
                    // un traitement fini avec des cases qui ne vont plus : rien n'est consommé
                    p.set(2, ItemStack.EMPTY);
                    p.set(3, ItemStack.EMPTY);
                    p.set(0, new ItemStack(Items.STICK));
                    CentrifugeProcess.next(StationKind.PURIFIER, p, true, 10_000);
                    helper.assertTrue(!p.running() && p.get(0).is(Items.STICK) && p.get(1).is(Items.DIAMOND)
                            && CentrifugeuseGameTests.vide(p, 2, 3),
                            "entrées changées en route : rien n'est consommé, rien n'est produit : "
                                    + CentrifugeuseGameTests.contenu(p));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Avec le pack : les conversions sont celles d'Hospitals (poche et seringues par groupe ; purificateur). */
    @GameTest(template = "test/plancher", batch = LOT_HOSPITALS, timeoutTicks = 300)
    public static void lesConversionsSontCellesDHospitals(GameTestHelper helper) {
        Item vide = item("empty_syringe");
        if (vide == null) {
            // sans le pack : la table d'Hospitals n'a aucun objet à convertir, rien à prouver ici
            helper.succeed();
            return;
        }
        StationData d = new StationData(4);
        String[][] groupes = {{"o", "positive"}, {"o", "negative"}, {"a", "positive"}, {"a", "negative"},
                {"b", "positive"}, {"b", "negative"}, {"ab", "positive"}, {"ab", "negative"}};
        for (String[] g : groupes) {
            Item poche = item("bloodbag" + g[0] + g[1]);
            Item seringue = item("syringe_blood_" + g[0] + "_" + g[1]);
            helper.assertTrue(poche != null && seringue != null, "objets du groupe " + g[0] + g[1]);
            // poche pleine + 4 seringues vides : poche vide + 4 seringues pleines du même groupe
            vider(d);
            d.set(0, new ItemStack(poche));
            d.set(1, new ItemStack(vide, 4));
            d.setProgress(0, 1);
            d.setRunning(true);
            CentrifugeProcess.next(StationKind.CENTRIFUGE, d, true, 1);
            helper.assertTrue(!d.running() && d.get(2).is(item("bloodbagempty")) && d.get(2).getCount() == 1
                    && d.get(3).is(seringue) && d.get(3).getCount() == 4 && CentrifugeuseGameTests.vide(d, 0, 1),
                    "poche -> seringues, groupe " + g[0] + g[1] + " : " + CentrifugeuseGameTests.contenu(d));
            // et le retour : 4 seringues pleines + poche vide : 4 seringues vides + la poche du groupe
            vider(d);
            d.set(0, new ItemStack(seringue, 4));
            d.set(1, new ItemStack(item("bloodbagempty")));
            d.setProgress(0, 1);
            d.setRunning(true);
            CentrifugeProcess.next(StationKind.CENTRIFUGE, d, true, 1);
            helper.assertTrue(d.get(2).is(vide) && d.get(2).getCount() == 4 && d.get(3).is(poche)
                    && d.get(3).getCount() == 1 && CentrifugeuseGameTests.vide(d, 0, 1),
                    "seringues -> poche, groupe " + g[0] + g[1] + " : " + CentrifugeuseGameTests.contenu(d));
        }
        // moins de 4 seringues, ou le sang mêlé : la centrifugeuse ne fait rien
        vider(d);
        d.set(0, new ItemStack(item("bloodbagopositive")));
        d.set(1, new ItemStack(vide, 3));
        helper.assertTrue(!CentrifugeProcess.canStart(StationKind.CENTRIFUGE, d), "3 seringues ne suffisent pas");
        vider(d);
        d.set(0, new ItemStack(item("syringe_blood_mixed"), 4));
        d.set(1, new ItemStack(item("bloodbagempty")));
        helper.assertTrue(!CentrifugeProcess.canStart(StationKind.CENTRIFUGE, d), "le sang mêlé ne se centrifuge pas");
        // purificateur : deux seringues de sang mêlé, un objet du tag « syringes » en double
        vider(d);
        d.set(0, new ItemStack(item("syringe_blood_mixed")));
        d.set(1, new ItemStack(item("syringe_blood_mixed")));
        helper.assertTrue(CentrifugeProcess.canStart(StationKind.PURIFIER, d)
                && !CentrifugeProcess.canStart(StationKind.CENTRIFUGE, d), "le purificateur seul purifie");
        d.setProgress(0, 1);
        d.setRunning(true);
        CentrifugeProcess.next(StationKind.PURIFIER, d, true, 1);
        helper.assertTrue(estDuTag(d.get(2), "syringes") && ItemStack.isSameItem(d.get(2), d.get(3))
                && CentrifugeuseGameTests.vide(d, 0, 1), "deux seringues d'un même objet du tag : "
                + CentrifugeuseGameTests.contenu(d));
        // purificateur : seau de sang mêlé + poche vide : une poche pleine au hasard + le seau vide
        vider(d);
        d.set(0, new ItemStack(item("mixed_blood_bucket")));
        d.set(1, new ItemStack(item("bloodbagempty")));
        d.setProgress(0, 1);
        d.setRunning(true);
        CentrifugeProcess.next(StationKind.PURIFIER, d, true, 1);
        helper.assertTrue(estDuTag(d.get(2), "blood_bags") && d.get(3).is(Items.BUCKET)
                && CentrifugeuseGameTests.vide(d, 0, 1), "une poche pleine et le seau : " + CentrifugeuseGameTests.contenu(d));
        helper.succeed();
    }

    private static void vider(StationData d) {
        for (int i = 0; i < d.slots(); i++) {
            d.set(i, ItemStack.EMPTY);
        }
        d.setProgress(0, 0);
        d.setRunning(false);
    }

    private static Item item(String nom) {
        Item objet = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", nom));
        return objet == null || objet == Items.AIR ? null : objet;
    }

    private static boolean estDuTag(ItemStack pile, String tag) {
        return pile.is(TagKey.create(Registries.ITEM, new ResourceLocation("hospitals", tag)));
    }

}
