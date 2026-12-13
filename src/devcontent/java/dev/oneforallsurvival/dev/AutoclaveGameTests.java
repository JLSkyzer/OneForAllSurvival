package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.DesalinatorBlockEntity;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.FaultType;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.repair.RepairActions;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.repair.WelderEnergy;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'autoclave (lot M5, tâche 7) : un cycle rend stériles tous les instruments sales, rien ne bouge sans eau, une coupure
 * suspend le cycle et il reprend, le tuyau ne remplit que d'eau potable, une bouteille du dessalinisateur remplit la
 * cuve, casser rend les objets, un instrument neuf n'est pas touché, l'ingénieur répare la machine. Les chiffres viennent
 * de {@link HospitalConfig}. Les instruments sont ceux d'Hospitals quand le pack est là, l'objet d'essai sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AutoclaveGameTests {

    static final String LOT = "hopital_autoclave";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos JOUEUR = new BlockPos(1, 1, 3);

    private AutoclaveGameTests() {}

    /** Ce que les essais du lot laissent : le joueur d'essai et son rôle. */
    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- outils ---

    private static AutoclaveBlockEntity poser(GameTestHelper helper) {
        helper.setBlock(POS, HospitalRegistry.AUTOCLAVE.get());
        AutoclaveBlockEntity be = (AutoclaveBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(be != null, "pas de block entity de l'autoclave");
        return be;
    }

    /** Remplit la réserve d'énergie à ras bord. */
    private static void alimenter(AutoclaveBlockEntity be) {
        for (int i = 0; i < 100; i++) {
            be.energy().receiveEnergy(200, false);
        }
    }

    /** Un fil branché dès le départ de l'essai ; il ne débite que tant que {@code actif} est vrai. Rend le total reçu. */
    private static AtomicInteger fil(GameTestHelper helper, AutoclaveBlockEntity be, AtomicBoolean actif) {
        AtomicInteger recu = new AtomicInteger();
        helper.onEachTick(() -> {
            if (actif.get()) {
                recu.addAndGet(be.energy().receiveEnergy(200, false));
            }
        });
        return recu;
    }

    private static AtomicInteger fil(GameTestHelper helper, AutoclaveBlockEntity be) {
        return fil(helper, be, new AtomicBoolean(true));
    }

    private static void eau(AutoclaveBlockEntity be, int mb) {
        be.waterTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), mb));
    }

    private static ItemStack sale(ItemStack neuf) {
        ItemStack pile = neuf.copy();
        Sterility.markDirty(pile);
        return pile;
    }

    /** Un instrument sale dans la première case, de quoi lancer un cycle. */
    private static void unSale(AutoclaveBlockEntity be) {
        be.inventory().setStackInSlot(0, sale(SterilisationGameTests.instruments().get(0)));
    }

    private static IFluidHandler tuyau(AutoclaveBlockEntity be, Direction face) {
        return be.getCapability(ForgeCapabilities.FLUID_HANDLER, face).orElseThrow(
                () -> new GameTestAssertException("pas de capability de fluides sur la face " + face));
    }

    private static Direction[] faces() {
        Direction[] toutes = new Direction[7];
        System.arraycopy(Direction.values(), 0, toutes, 0, 6);
        return toutes;
    }

    private static int salesDans(AutoclaveBlockEntity be) {
        int n = 0;
        for (int i = 0; i < AutoclaveBlockEntity.INSTRUMENT_SLOTS; i++) {
            if (Sterility.isDirty(be.inventory().getStackInSlot(i))) {
                n++;
            }
        }
        return n;
    }

    // --- les essais ---

    /** Un cycle, au FE près : tous les instruments sales présents deviennent stériles, l'eau est payée. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 900)
    public static void unCycleSterilise(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        int cycle = HospitalConfig.autoclaveCycleTicks();
        List<ItemStack> neufs = SterilisationGameTests.instruments();
        int n = 0;
        for (ItemStack neuf : neufs) {
            be.inventory().setStackInSlot(n++, sale(neuf));
        }
        // Une pile de trois sales du même objet : tout le tas redevient stérile d'un coup.
        ItemStack tas = sale(neufs.get(0));
        tas.setCount(3);
        be.inventory().setStackInSlot(n, tas);
        int sales = n + 1;
        int caseDuTas = n;
        helper.assertTrue(salesDans(be) == sales, sales + " cases sales attendues au départ, vues " + salesDans(be));
        eau(be, 2000);
        alimenter(be);
        int depart = be.energy().getEnergyStored();
        AtomicInteger recu = fil(helper, be);
        helper.runAfterDelay(cycle / 2, () -> {
            helper.assertTrue(be.state() == MachineState.RUNNING, "RUNNING attendu à mi-cycle, vu " + be.state());
            helper.assertTrue(salesDans(be) == sales, "rien ne doit être stérile avant la fin du cycle");
            helper.assertTrue(be.progress() > 0 && be.progress() < cycle, "progression à mi-cycle : " + be.progress());
            helper.assertTrue(be.waterTank().getFluidAmount() == 2000, "l'eau se paie à la fin du cycle");
        });
        helper.runAfterDelay(cycle + 10, () -> {
            helper.assertTrue(salesDans(be) == 0, "plus aucun instrument sale attendu, vus " + salesDans(be));
            for (int i = 0; i < sales; i++) {
                ItemStack pile = be.inventory().getStackInSlot(i);
                helper.assertTrue(!pile.isEmpty() && Sterility.isInstrument(pile) && !Sterility.dirtyIn(pile.getTag()),
                        "case " + i + " : instrument stérile attendu, vu " + pile + " " + pile.getTag());
            }
            helper.assertTrue(be.inventory().getStackInSlot(caseDuTas).getCount() == 3, "la pile de trois doit rester de trois");
            helper.assertTrue(be.waterTank().getFluidAmount() == 2000 - HospitalConfig.autoclaveWater(),
                    "un cycle d'eau attendu en moins, vu " + be.waterTank().getFluidAmount());
            int consomme = depart + recu.get() - be.energy().getEnergyStored();
            helper.assertTrue(consomme == cycle * HospitalConfig.autoclaveEnergy(),
                    "le prix d'un cycle attendu (" + cycle * HospitalConfig.autoclaveEnergy() + " FE), vu " + consomme);
            helper.assertTrue(be.progress() == 0, "progression remise à zéro, vue " + be.progress());
            helper.assertTrue(be.state() == MachineState.STOPPED, "plus rien à faire : STOPPED attendu, vu " + be.state());
            helper.succeed();
        });
    }

    /** Sans eau (aucune ou moins qu'un cycle), rien ne bouge : ni courant consommé, ni progression, ni instrument lavé. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 200)
    public static void sansEauRienNeBouge(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        unSale(be);
        alimenter(be);
        int energie = be.energy().getEnergyStored();
        eau(be, HospitalConfig.autoclaveWater() - 1);
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.STOPPED, "STOPPED attendu sans assez d'eau, vu " + be.state());
                    helper.assertTrue(be.energy().getEnergyStored() == energie, "aucun FE ne doit partir sans eau");
                    helper.assertTrue(be.progress() == 0, "aucune progression sans eau, vue " + be.progress());
                    helper.assertTrue(salesDans(be) == 1, "l'instrument doit rester sale");
                    helper.assertTrue(be.waterTank().getFluidAmount() == HospitalConfig.autoclaveWater() - 1, "l'eau ne bouge pas");
                    // Le prix d'un cycle exactement : la machine démarre.
                    eau(be, HospitalConfig.autoclaveWater());
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(be.state() == MachineState.RUNNING && be.progress() > 0,
                        "avec le prix d'un cycle, RUNNING attendu, vu " + be.state() + " / " + be.progress()))
                .thenSucceed();
    }

    /** Une coupure suspend le cycle sans rien effacer ; le courant revenu, il reprend où il en était (et se recharge du disque). */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 1200)
    public static void sansCourantLaProgressionResteEtReprend(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        int cycle = HospitalConfig.autoclaveCycleTicks();
        int energie = HospitalConfig.autoclaveEnergy();
        int avance = Math.min(100, cycle - 50);
        unSale(be);
        eau(be, 2000);
        alimenter(be);
        be.drainEnergy(be.energy().getEnergyStored() - avance * energie);
        helper.assertTrue(be.energy().getEnergyStored() == avance * energie, "réserve de départ : " + be.energy().getEnergyStored());
        AtomicBoolean branche = new AtomicBoolean(false);
        fil(helper, be, branche);
        helper.startSequence()
                .thenIdle(avance + 30)
                .thenExecute(() -> {
                    helper.assertTrue(be.state() == MachineState.NO_POWER, "NO_POWER attendu à la coupure, vu " + be.state());
                    helper.assertTrue(be.progress() == avance, "la progression doit rester à " + avance + ", vue " + be.progress());
                    helper.assertTrue(salesDans(be) == 1, "l'instrument reste sale pendant la coupure");
                    helper.assertTrue(be.waterTank().getFluidAmount() == 2000, "l'eau n'est pas touchée pendant la coupure");
                    // Ce que la sauvegarde garde : la progression, l'eau et l'instrument.
                    AutoclaveBlockEntity relu = new AutoclaveBlockEntity(helper.absolutePos(POS), be.getBlockState());
                    relu.load(be.saveWithoutMetadata());
                    helper.assertTrue(relu.progress() == avance && relu.waterTank().getFluidAmount() == 2000 && relu.dirtyCount() == 1,
                            "rechargée : progression " + relu.progress() + ", eau " + relu.waterTank().getFluidAmount()
                                    + ", sales " + relu.dirtyCount());
                    branche.set(true);
                })
                .thenIdle(cycle - avance + 10)
                .thenExecute(() -> {
                    helper.assertTrue(salesDans(be) == 0, "le courant revenu, le cycle doit s'achever");
                    helper.assertTrue(be.progress() == 0, "progression remise à zéro, vue " + be.progress());
                })
                .thenSucceed();
    }

    /** Le tuyau (comme celui de Create : la capability de fluides) ne remplit que d'eau potable et ne vide rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTuyauDeCreateRemplit(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        IFluidHandler h = tuyau(be, null);
        helper.assertTrue(h.getTanks() == 1, "une seule cuve attendue, vue " + h.getTanks());
        helper.assertTrue(h.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0, "l'eau ordinaire doit être refusée");
        helper.assertTrue(h.fill(new FluidStack(Fluids.FLOWING_WATER, 1000), FluidAction.EXECUTE) == 0, "l'eau courante doit être refusée");
        helper.assertTrue(h.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 0, "la lave doit être refusée");
        helper.assertTrue(be.waterTank().isEmpty(), "rien ne devait être entré");
        helper.assertTrue(h.isFluidValid(0, new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1))
                && !h.isFluidValid(0, new FluidStack(Fluids.WATER, 1)), "isFluidValid : l'eau potable seule");
        for (Direction face : faces()) {
            helper.assertTrue(tuyau(be, face).fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 100), FluidAction.SIMULATE) == 100,
                    "la face " + face + " devait accepter l'eau potable");
        }
        helper.assertTrue(be.waterTank().isEmpty(), "une simulation ne remplit pas");
        // Un tuyau qui pompe d'une cuve d'eau potable : la machine se remplit.
        FluidTank source = new FluidTank(5000);
        source.setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1500));
        FluidStack passe = FluidUtil.tryFluidTransfer(h, source, 1200, true);
        helper.assertTrue(passe.getAmount() == 1200 && be.waterTank().getFluidAmount() == 1200 && source.getFluidAmount() == 300,
                "1200 mB attendus transférés, vus " + passe.getAmount() + " / cuve " + be.waterTank().getFluidAmount());
        // L'eau potable courante entre aussi, comme de l'eau potable (une seule sorte dans la cuve).
        helper.assertTrue(h.fill(new FluidStack(FoodRegistry.POTABLE_WATER_FLOWING.get(), 300), FluidAction.EXECUTE) == 300,
                "l'eau potable courante doit entrer");
        helper.assertTrue(h.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 10000), FluidAction.EXECUTE) == 500,
                "500 mB seulement tiennent encore dans la cuve de 2 000");
        helper.assertTrue(be.waterTank().getFluidAmount() == AutoclaveBlockEntity.TANK_CAPACITY, "cuve pleine attendue");
        // Rien ne sort, de quelque façon qu'on le demande.
        helper.assertTrue(h.drain(1000, FluidAction.EXECUTE).isEmpty(), "rien ne doit sortir (quantité)");
        helper.assertTrue(h.drain(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1000), FluidAction.EXECUTE).isEmpty(),
                "rien ne doit sortir (nommé)");
        helper.assertTrue(be.waterTank().getFluidAmount() == AutoclaveBlockEntity.TANK_CAPACITY, "la cuve doit rester pleine");
        helper.succeed();
    }

    /** Une bouteille qu'a remplie le dessalinisateur remplit la cuve de l'autoclave et rend la bouteille de verre. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 200)
    public static void uneBouteilleDuDessalinisateurLaRemplit(GameTestHelper helper) {
        // La vraie chaîne : le dessalinisateur remplit une bouteille de verre, la bouteille va à l'autoclave.
        helper.setBlock(POS.east(2), FoodRegistry.DESALINATOR.get());
        DesalinatorBlockEntity dessale = (DesalinatorBlockEntity) helper.getBlockEntity(POS.east(2));
        helper.assertTrue(dessale != null, "pas de dessalinisateur");
        dessale.potableTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1000));
        dessale.inventory().setStackInSlot(DesalinatorBlockEntity.SLOT_EMPTY, new ItemStack(Items.GLASS_BOTTLE, 2));
        AutoclaveBlockEntity be = poser(helper);
        int presquePleine = AutoclaveBlockEntity.TANK_CAPACITY - AutoclaveBlockEntity.BOTTLE_MB + 1;
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    ItemStack pleines = dessale.inventory().getStackInSlot(DesalinatorBlockEntity.SLOT_FILLED);
                    helper.assertTrue(pleines.is(FoodRegistry.POTABLE_WATER_BOTTLE.get()) && pleines.getCount() == 2,
                            "2 bouteilles pleines attendues du dessalinisateur, vues " + pleines);
                    helper.assertTrue(be.inventory().insertItem(AutoclaveBlockEntity.SLOT_BOTTLE_IN, pleines.copy(), false).isEmpty(),
                            "la case de bouteille doit accepter la bouteille du dessalinisateur");
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(be.waterTank().getFluidAmount() == 2 * AutoclaveBlockEntity.BOTTLE_MB,
                            "500 mB attendus dans la cuve, vus " + be.waterTank().getFluidAmount());
                    helper.assertTrue(be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).isEmpty(),
                            "les bouteilles pleines doivent être vidées");
                    ItemStack vides = be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_OUT);
                    helper.assertTrue(vides.is(Items.GLASS_BOTTLE) && vides.getCount() == 2, "2 bouteilles de verre rendues, vues " + vides);
                    // Cuve presque pleine : la bouteille ne se vide pas à moitié.
                    eau(be, presquePleine);
                    be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN, new ItemStack(FoodRegistry.POTABLE_WATER_BOTTLE.get()));
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).getCount() == 1
                                    && be.waterTank().getFluidAmount() == presquePleine,
                            "la bouteille ne doit pas se vider si elle ne tient pas en entier");
                    // Sortie bloquée par un autre objet : la bouteille reste.
                    eau(be, 0);
                    be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_OUT, new ItemStack(Items.STONE));
                })
                .thenIdle(10)
                .thenExecute(() -> helper.assertTrue(be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).getCount() == 1
                                && be.waterTank().isEmpty(),
                        "sans place pour la bouteille vide, rien ne doit se vider"))
                .thenSucceed();
    }

    private static int total(List<ItemEntity> objets, Item item) {
        return objets.stream().map(ItemEntity::getItem).filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** Casser la machine rend les instruments (sales ou stériles, tels quels) et les bouteilles, pas la cuve. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20)
    public static void casserRendLesInstruments(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        ItemStack neuf = SterilisationGameTests.instruments().get(0);
        ItemStack sale = sale(neuf);
        sale.setCount(2);
        be.inventory().setStackInSlot(0, sale);
        be.inventory().setStackInSlot(1, neuf.copy());
        be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN, new ItemStack(FoodRegistry.POTABLE_WATER_BOTTLE.get(), 3));
        be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_OUT, new ItemStack(Items.GLASS_BOTTLE, 4));
        eau(be, 1500);
        helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
        helper.runAfterDelay(2, () -> {
            List<ItemEntity> objets = helper.getEntities(EntityType.ITEM, POS, 3.0);
            List<ItemStack> instruments = new ArrayList<>();
            for (ItemEntity e : objets) {
                if (Sterility.isInstrument(e.getItem())) {
                    instruments.add(e.getItem());
                }
            }
            long sales = instruments.stream().filter(Sterility::isDirty).mapToInt(ItemStack::getCount).sum();
            long steriles = instruments.stream().filter(s -> !Sterility.isDirty(s)).mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(sales == 2 && steriles == 1, "2 sales et 1 stérile attendus au sol, vus " + sales + " / " + steriles);
            helper.assertTrue(total(objets, FoodRegistry.POTABLE_WATER_BOTTLE.get()) == 3, "3 bouteilles pleines attendues au sol");
            helper.assertTrue(total(objets, Items.GLASS_BOTTLE) == 4, "4 bouteilles vides attendues au sol");
            helper.assertTrue(total(objets, HospitalRegistry.AUTOCLAVE_ITEM.get()) == 1, "le bloc lui-même devait tomber");
            helper.succeed();
        });
    }

    /** Un instrument stérile reste identique ; un autre NBT d'un instrument sale reste ; seuls les instruments entrent. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 900)
    public static void unInstrumentNeufNEstPasTouche(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        int cycle = HospitalConfig.autoclaveCycleTicks();
        ItemStack neuf = SterilisationGameTests.instruments().get(0);
        ItemStack propre = neuf.copy();
        ItemStack autre = sale(neuf);
        autre.getOrCreateTag().putString("note_du_medecin", "a garder");
        be.inventory().setStackInSlot(0, sale(neuf));
        be.inventory().setStackInSlot(1, propre.copy());
        be.inventory().setStackInSlot(2, autre);
        // Ni un bâton ni une bouteille de verre ne se rangent dans les cases d'instruments, ni par les trémies.
        helper.assertTrue(!be.inventory().isItemValid(3, new ItemStack(Items.STICK)), "un bâton n'est pas un instrument");
        helper.assertTrue(!be.inventory().isItemValid(3, new ItemStack(Items.GLASS_BOTTLE)), "une bouteille de verre n'est pas un instrument");
        helper.assertTrue(be.inventory().insertItem(3, new ItemStack(Items.STICK), false).getCount() == 1, "la trémie refuse le bâton");
        helper.assertTrue(be.inventory().insertItem(AutoclaveBlockEntity.SLOT_BOTTLE_OUT, new ItemStack(Items.GLASS_BOTTLE), false).getCount() == 1,
                "la case de sortie ne reçoit rien");
        helper.assertTrue(be.inventory().isItemValid(3, neuf.copy()), "un instrument entre dans une case d'instruments");
        eau(be, 2000);
        alimenter(be);
        fil(helper, be);
        helper.runAfterDelay(cycle + 10, () -> {
            helper.assertTrue(salesDans(be) == 0, "plus rien de sale attendu, vu " + salesDans(be));
            ItemStack apres = be.inventory().getStackInSlot(1);
            helper.assertTrue(ItemStack.matches(apres, propre) && ItemStack.isSameItemSameTags(apres, propre),
                    "l'instrument neuf doit rester identique, vu " + apres + " " + apres.getTag());
            ItemStack gardee = be.inventory().getStackInSlot(2);
            CompoundTag tag = gardee.getTag();
            helper.assertTrue(tag != null && "a garder".equals(tag.getString("note_du_medecin")) && !Sterility.dirtyIn(tag),
                    "le NBT étranger doit rester sans la marque, vu " + tag);
            helper.succeed();
        });
    }

    /** L'ingénieur répare l'autoclave en panne avec la bonne pièce (pas la mauvaise) ; elle retravaille aussitôt. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 300)
    public static void lIngenieurRepareLAutoclave(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        AutoclaveBlockEntity be = poser(helper);
        unSale(be);
        eau(be, 2000);
        alimenter(be);
        be.breakDown(FaultType.BEARING);
        JoueurDeTest j = scene.joueur("Mecano7", RoleBook.ENGINEER_ROLE_ID, Vec3.atBottomCenterOf(JOUEUR));
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        ItemStack poste = new ItemStack(RepairRegistry.WELDER.get());
        WelderEnergy.store(poste, 1000);
        RepairActions.Result refus = RepairActions.repair(j.joueur(), be, poste,
                new ItemStack(RepairRegistry.partItem(FaultType.FUSE, false)));
        helper.assertTrue(refus == RepairActions.Result.WRONG_PART, "WRONG_PART attendu, vu " + refus);
        helper.assertTrue(be.fault() == FaultType.BEARING, "l'autoclave devait rester en panne");
        RepairActions.Result ok = RepairActions.repair(j.joueur(), be, poste,
                new ItemStack(RepairRegistry.partItem(FaultType.BEARING, false)));
        helper.assertTrue(ok == RepairActions.Result.REPAIRED, "REPAIRED attendu, vu " + ok);
        scene.ranger();
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(be.fault() == null && be.state() == MachineState.RUNNING && be.progress() > 0,
                    "réparée : RUNNING attendu avec progression, vu " + be.state() + " / " + be.progress());
            helper.assertTrue(helper.getBlockState(POS).getValue(ElectricMachineBlock.STATE) == MachineState.RUNNING,
                    "le bloc doit montrer la marche");
            helper.succeed();
        });
    }
}
