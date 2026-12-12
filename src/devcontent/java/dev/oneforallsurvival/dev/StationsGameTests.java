package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleBook;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les blocs d'Hospitals devenus des stations du coffret (lot M5, tâche 2) : le clic droit écarte le menu d'Hospitals,
 * refuse sans courant, sans rôle ou à terre, l'état d'une station vit dans le coffret (sauvegarde, casse, explosion).
 * Chaque essai a son lot (le rayon du coffret dépasse l'espace d'un gabarit) et ses joueurs de {@link SoinsGameTests.Scene}.
 * La centrifugeuse est celle d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon ;
 * un geste de station est une sonde branchée à la place de celle des tâches suivantes.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class StationsGameTests {

    static final String LOT_CLIC = "hopital_stations_clic";
    static final String LOT_COURANT = "hopital_stations_courant";
    static final String LOT_ROLE = "hopital_stations_role";
    static final String LOT_TERRE = "hopital_stations_terre";
    static final String LOT_ETAT = "hopital_stations_etat";
    static final String LOT_CASSE = "hopital_stations_casse";
    static final String LOT_EXPLOSION = "hopital_stations_explosion";

    private static final BlockPos C = new BlockPos(2, 1, 2);
    private static final BlockPos S = new BlockPos(4, 1, 2);
    private static final String NO_POWER = "message.oneforallsurvival.hospital.no_power";
    private static final String DOCTOR_ONLY = "message.oneforallsurvival.hospital.doctor_only";

    private StationsGameTests() {}

    // --- outils (partagés avec StationsReseauGameTests) ---

    /** Une sonde de geste : compte les clics et les paquets qui atteignent la station. */
    static final class Sonde implements StationEvents.Handler {
        final AtomicInteger usages = new AtomicInteger();
        final AtomicInteger actions = new AtomicInteger();

        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            usages.incrementAndGet();
        }

        @Override
        public boolean action(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind, int action) {
            actions.incrementAndGet();
            return true;
        }
    }

    static Sonde brancher(StationKind... genres) {
        Sonde sonde = new Sonde();
        for (StationKind genre : genres) {
            StationEvents.register(genre, sonde);
        }
        return sonde;
    }

    static void debrancher() {
        for (StationKind genre : StationKind.values()) {
            StationEvents.unregister(genre);
        }
    }

    /** La centrifugeuse d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon. */
    static Block centrifugeuse() {
        Block vraie = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "centrifuge"));
        return vraie != null && vraie != Blocks.AIR ? vraie : Blocks.WARPED_WART_BLOCK;
    }

    static CabinetBlockEntity poserCoffret(GameTestHelper helper, BlockPos pos, boolean alimente) {
        helper.setBlock(pos, HospitalRegistry.CABINET.get());
        BlockEntity be = helper.getBlockEntity(pos);
        helper.assertTrue(be instanceof CabinetBlockEntity, "pas de block entity du coffret");
        CabinetBlockEntity cabinet = (CabinetBlockEntity) be;
        if (alimente) {
            for (int i = 0; i < 40; i++) {
                cabinet.energy().receiveEnergy(200, false);
            }
        }
        return cabinet;
    }

    static boolean dansLaSalle(GameTestHelper helper, CabinetBlockEntity cabinet, BlockPos relatif) {
        return cabinet.room().contains(helper.absolutePos(relatif));
    }

    static JoueurDeTest joueur(SoinsGameTests.Scene scene, String nom, String role, Vec3 place) {
        JoueurDeTest j = scene.joueur(nom, role, place);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return j;
    }

    /** Un clic droit comme le serveur le traite (Forge compris), la main principale tenant {@code main}. */
    static InteractionResult clic(GameTestHelper helper, JoueurDeTest j, BlockPos relatif, ItemStack main,
            boolean accroupi) {
        ServerPlayer p = j.joueur();
        p.closeContainer();
        p.setShiftKeyDown(accroupi);
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        BlockPos abs = helper.absolutePos(relatif);
        return p.gameMode.useItemOn(p, p.serverLevel(), p.getItemInHand(InteractionHand.MAIN_HAND),
                InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false));
    }

    static int compter(GameTestHelper helper, BlockPos relatif, Item objet) {
        int total = 0;
        for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(relatif)).inflate(3))) {
            if (e.getItem().is(objet)) {
                total += e.getItem().getCount();
            }
        }
        return total;
    }

    static void ranger(ServerLevel level) {
        debrancher();
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_CLIC)
    public static void apresClic(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_COURANT)
    public static void apresCourant(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_ROLE)
    public static void apresRole(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_TERRE)
    public static void apresTerre(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_ETAT)
    public static void apresEtat(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CASSE)
    public static void apresCasse(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_EXPLOSION)
    public static void apresExplosion(ServerLevel level) {
        ranger(level);
    }

    // --- les essais ---

    /** F1 du plan : le clic sur la centrifugeuse n'ouvre jamais le menu d'Hospitals, et le geste du mod passe. */
    @GameTest(template = "test/plancher", batch = LOT_CLIC, timeoutTicks = 200)
    public static void unClicSurLaCentrifugeuseNOuvrePasCelleDHospitals(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        Sonde sonde = brancher(StationKind.CENTRIFUGE);
        CabinetBlockEntity coffret = poserCoffret(helper, C, true);
        helper.setBlock(S, centrifugeuse());
        JoueurDeTest medecin = joueur(scene, "StatMed", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && dansLaSalle(helper, coffret, S), "coffret en marche avec la station : " + coffret.state()))
                .thenExecute(() -> {
                    ServerPlayer p = medecin.joueur();
                    // main vide, objet en main : le geste du mod, jamais le menu d'Hospitals
                    InteractionResult vide = clic(helper, medecin, S, ItemStack.EMPTY, false);
                    helper.assertTrue(vide.consumesAction() && sonde.usages.get() == 1
                            && p.containerMenu == p.inventoryMenu, "main vide : un geste, aucun menu, vu "
                            + sonde.usages.get() + " " + p.containerMenu.getClass().getSimpleName());
                    clic(helper, medecin, S, new ItemStack(Items.STICK), false);
                    helper.assertTrue(sonde.usages.get() == 2 && p.containerMenu == p.inventoryMenu,
                            "objet en main : un geste de plus, aucun menu : " + sonde.usages.get());
                    // accroupi main vide : le geste ; accroupi avec un objet : le clic garde son sens ordinaire (poser un bloc)
                    clic(helper, medecin, S, ItemStack.EMPTY, true);
                    helper.assertTrue(sonde.usages.get() == 3 && p.containerMenu == p.inventoryMenu,
                            "accroupi main vide : un geste de plus : " + sonde.usages.get());
                    clic(helper, medecin, S, new ItemStack(Items.STICK), true);
                    helper.assertTrue(sonde.usages.get() == 3 && p.containerMenu == p.inventoryMenu,
                            "accroupi avec un objet : ni geste ni menu : " + sonde.usages.get());
                    p.setShiftKeyDown(false);
                    // un bloc d'essai qui n'est pas une station n'est jamais intercepté
                    helper.setBlock(S.east(), Blocks.GOLD_BLOCK);
                    clic(helper, medecin, S.east(), ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 3, "un bloc hors des données n'est pas une station");
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_COURANT, timeoutTicks = 200)
    public static void sansCourantUnMessageEtRien(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        Sonde sonde = brancher(StationKind.CENTRIFUGE);
        CabinetBlockEntity coffret = poserCoffret(helper, C, false);
        helper.setBlock(S, centrifugeuse());
        JoueurDeTest medecin = joueur(scene, "StatMed", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER
                        && dansLaSalle(helper, coffret, S), "coffret sans courant avec la station : " + coffret.state()))
                .thenExecute(() -> {
                    medecin.clesRecues();
                    InteractionResult r = clic(helper, medecin, S, ItemStack.EMPTY, false);
                    List<String> cles = medecin.clesRecues();
                    helper.assertTrue(r.consumesAction() && sonde.usages.get() == 0
                            && medecin.joueur().containerMenu == medecin.joueur().inventoryMenu,
                            "sans courant : rien ne s'ouvre, aucun geste : " + sonde.usages.get());
                    helper.assertTrue(Collections.frequency(cles, NO_POWER) == 1,
                            "un seul message « sans courant » attendu, vu " + cles);
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING, "courant rendu"))
                .thenExecute(() -> {
                    medecin.clesRecues();
                    clic(helper, medecin, S, ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 1 && !medecin.clesRecues().contains(NO_POWER),
                            "avec le courant : le geste, aucun refus (témoin) : " + sonde.usages.get());
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_ROLE, timeoutTicks = 200)
    public static void unCitoyenEstRefuseSurUneStationDeMedecin(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        Sonde sonde = brancher(StationKind.CENTRIFUGE, StationKind.PURIFIER, StationKind.OPERATING_TABLE);
        CabinetBlockEntity coffret = poserCoffret(helper, C, true);
        helper.setBlock(S, centrifugeuse());
        helper.setBlock(S.south(), Blocks.SHROOMLIGHT);
        helper.setBlock(S.north(), Blocks.BONE_BLOCK);
        JoueurDeTest citoyen = joueur(scene, "StatCit", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 4.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && dansLaSalle(helper, coffret, S) && dansLaSalle(helper, coffret, S.south()),
                        "coffret en marche avec les stations : " + coffret.state()))
                .thenExecute(() -> {
                    citoyen.clesRecues();
                    clic(helper, citoyen, S, ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 0
                            && Collections.frequency(citoyen.clesRecues(), DOCTOR_ONLY) == 1,
                            "centrifugeuse : un citoyen est refusé, une fois : " + sonde.usages.get());
                    // le purificateur est réservé comme la centrifugeuse (Q3) ; la table d'opération reste libre
                    clic(helper, citoyen, S.south(), ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 0
                            && Collections.frequency(citoyen.clesRecues(), DOCTOR_ONLY) == 1,
                            "purificateur : un citoyen est refusé : " + sonde.usages.get());
                    clic(helper, citoyen, S.north(), ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 1 && !citoyen.clesRecues().contains(DOCTOR_ONLY),
                            "la table d'opération n'est pas réservée : " + sonde.usages.get());
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_TERRE, timeoutTicks = 200)
    public static void unJoueurATerreNeFaitRien(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        Sonde sonde = brancher(StationKind.CENTRIFUGE);
        CabinetBlockEntity coffret = poserCoffret(helper, C, true);
        helper.setBlock(S, centrifugeuse());
        JoueurDeTest medecin = joueur(scene, "StatTerre", RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.RUNNING
                        && dansLaSalle(helper, coffret, S), "coffret en marche avec la station"))
                .thenExecute(() -> {
                    DownedService.knockDown(medecin.joueur(), null, medecin.joueur().damageSources().generic());
                    helper.assertTrue(DownedService.isDowned(medecin.joueur()), "départ : le médecin est à terre");
                    medecin.clesRecues();
                    clic(helper, medecin, S, ItemStack.EMPTY, false);
                    helper.assertTrue(sonde.usages.get() == 0
                            && medecin.joueur().containerMenu == medecin.joueur().inventoryMenu,
                            "à terre : aucun geste, aucun menu : " + sonde.usages.get());
                    List<String> cles = medecin.clesRecues();
                    helper.assertTrue(!cles.contains(NO_POWER) && !cles.contains(DOCTOR_ONLY),
                            "à terre : aucun message de station, vu " + cles);
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Tout ce que le coffret garde d'une station revient tel quel de la sauvegarde. */
    @GameTest(template = "test/plancher", batch = LOT_ETAT, timeoutTicks = 200)
    public static void lEtatDUneStationSurvitAuRechargement(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = poserCoffret(helper, C, true);
        helper.setBlock(S, centrifugeuse());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, coffret, S), "la station est dans la salle"))
                .thenExecute(() -> {
                    BlockPos abs = helper.absolutePos(S);
                    StationData etat = PoweredRooms.stationData(helper.getLevel(), abs).orElse(null);
                    helper.assertTrue(etat != null && etat.slots() == StationKind.CENTRIFUGE.slots(),
                            "le coffret tient l'état de la centrifugeuse, 4 cases");
                    etat.set(0, new ItemStack(Items.GOLD_INGOT, 3));
                    etat.set(3, new ItemStack(Items.IRON_INGOT, 1));
                    etat.setProgress(120, 600);
                    etat.setRunning(true);
                    coffret.stationChanged();
                    CompoundTag sauvegarde = coffret.saveWithFullMetadata();
                    BlockEntity relu = BlockEntity.loadStatic(helper.absolutePos(C), coffret.getBlockState(), sauvegarde);
                    helper.assertTrue(relu instanceof CabinetBlockEntity, "le coffret se relit");
                    StationData apres = ((CabinetBlockEntity) relu).stationData(abs).orElse(null);
                    helper.assertTrue(apres != null && apres.slots() == 4 && apres.get(0).is(Items.GOLD_INGOT)
                            && apres.get(0).getCount() == 3 && apres.get(3).is(Items.IRON_INGOT)
                            && apres.get(1).isEmpty() && apres.progress() == 120 && apres.total() == 600 && apres.running(),
                            "l'état relu doit être identique : " + (apres == null ? "absent" : apres.toTag()));
                    // une station vide ne s'écrit pas : la sauvegarde ne grossit pas pour rien
                    helper.setBlock(S.south(), centrifugeuse());
                    PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(S.south()));
                    int ecrites = coffret.saveWithFullMetadata().getList("stations", 10).size();
                    helper.assertTrue(ecrites == 1, "seule la station pleine est écrite, vu " + ecrites);
                    scene.ranger();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CASSE, timeoutTicks = 300)
    public static void casserUnBlocFaitTomberSonContenu(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = poserCoffret(helper, C, true);
        BlockPos a = S;
        BlockPos b = S.south();
        helper.setBlock(a, centrifugeuse());
        helper.setBlock(b, centrifugeuse());
        // le casseur est loin des gouttes, il ne les ramasse pas
        JoueurDeTest casseur = joueur(scene, "StatCasse", RoleBook.DEFAULT_ROLE_ID, new Vec3(6.5, 1, 6.5));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, coffret, a) && dansLaSalle(helper, coffret, b),
                        "les deux stations sont dans la salle : " + coffret.room()))
                .thenExecute(() -> {
                    remplir(helper, a, 3, 1);
                    remplir(helper, b, 2, 2);
                    // un bloc remplacé sans événement : le relevé de la salle le voit
                    helper.setBlock(a, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(compter(helper, a, Items.GOLD_INGOT) == 3
                        && compter(helper, a, Items.IRON_INGOT) == 1,
                        "le contenu du bloc remplacé tombe : or " + compter(helper, a, Items.GOLD_INGOT)
                                + ", fer " + compter(helper, a, Items.IRON_INGOT)))
                .thenExecute(() -> {
                    helper.assertTrue(!coffret.holdsStation(helper.absolutePos(a)), "l'état de la station cassée est oublié");
                    // un bloc cassé par un joueur : le coffret est prévenu, le contenu tombe dans les ticks qui suivent
                    casseur.joueur().gameMode.destroyBlock(helper.absolutePos(b));
                })
                .thenWaitUntil(() -> helper.assertTrue(compter(helper, b, Items.GOLD_INGOT) == 5
                        && compter(helper, b, Items.IRON_INGOT) == 3,
                        "le contenu du bloc cassé tombe aussi (or " + compter(helper, b, Items.GOLD_INGOT)
                                + ", fer " + compter(helper, b, Items.IRON_INGOT) + ")"))
                .thenExecute(() -> {
                    helper.assertTrue(!coffret.holdsStation(helper.absolutePos(b)), "l'état est oublié");
                    helper.assertTrue(coffret.room().stream().noneMatch(p -> p.equals(helper.absolutePos(b))),
                            "le bloc cassé sort de la salle");
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Une explosion qui emporte le bloc : rien n'est perdu, le contenu tombe. */
    @GameTest(template = "test/plancher", batch = LOT_EXPLOSION, timeoutTicks = 300)
    public static void uneExplosionNePerdRien(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        BlockPos coffretPos = new BlockPos(1, 1, 1);
        BlockPos station = new BlockPos(6, 1, 6);
        CabinetBlockEntity coffret = poserCoffret(helper, coffretPos, true);
        helper.setBlock(station, centrifugeuse());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dansLaSalle(helper, coffret, station),
                        "la station (à 7 blocs) est dans la salle : " + coffret.room()))
                .thenExecute(() -> {
                    remplir(helper, station, 4, 2);
                    Vec3 centre = helper.absoluteVec(Vec3.atCenterOf(station));
                    helper.getLevel().explode(null, centre.x, centre.y, centre.z, 2.5f, Level.ExplosionInteraction.TNT);
                    helper.assertTrue(helper.getBlockState(station).isAir(), "l'explosion a emporté la station");
                    helper.assertTrue(!helper.getBlockState(coffretPos).isAir(), "le coffret, à 7 blocs, tient");
                })
                .thenWaitUntil(() -> helper.assertTrue(compter(helper, station, Items.GOLD_INGOT) == 4
                        && compter(helper, station, Items.IRON_INGOT) == 2,
                        "le contenu de la station emportée tombe : or " + compter(helper, station, Items.GOLD_INGOT)
                                + ", fer " + compter(helper, station, Items.IRON_INGOT)))
                .thenExecute(() -> {
                    helper.assertTrue(!coffret.holdsStation(helper.absolutePos(station)), "l'état est oublié");
                    scene.ranger();
                    ranger(helper.getLevel());
                })
                .thenSucceed();
    }

    static void remplir(GameTestHelper helper, BlockPos station, int or, int fer) {
        StationData etat = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(station)).orElse(null);
        helper.assertTrue(etat != null, "l'état de la station doit exister en " + station);
        etat.set(0, new ItemStack(Items.GOLD_INGOT, or));
        etat.set(1, new ItemStack(Items.IRON_INGOT, fer));
        PoweredRooms.owner(helper.getLevel(), helper.absolutePos(station)).ifPresent(CabinetBlockEntity::stationChanged);
    }
}
