package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.pharmacy.FamilyItem;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyData;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyService;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Les outils des essais de la pharmacie (lot M6). */
final class PharmacieEssais {

    static final BlockPos C = new BlockPos(2, 1, 2);
    static final BlockPos S = new BlockPos(4, 1, 2);
    static final Vec3 PRES = new Vec3(4.5, 1, 3.5);

    private static PharmacyData.Table donnees;

    private PharmacieEssais() {}

    /** La machine d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon. */
    static Block machine(StationKind kind) {
        String nom = switch (kind) {
            case BALANCE -> "analytical_balance";
            case ISOLATOR -> "compounding_isolator";
            case CAPSULE_MACHINE -> "capsule_filling_machine";
            default -> "bottle_filling_machine";
        };
        Block vraie = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
        if (vraie != null && vraie != Blocks.AIR) {
            return vraie;
        }
        return switch (kind) {
            case BALANCE -> Blocks.WAXED_WEATHERED_CUT_COPPER;
            case ISOLATOR -> Blocks.WAXED_OXIDIZED_CUT_COPPER;
            case CAPSULE_MACHINE -> Blocks.WAXED_EXPOSED_CUT_COPPER;
            default -> Blocks.WAXED_CUT_COPPER;
        };
    }

    static CabinetBlockEntity salle(GameTestHelper helper, StationKind kind, boolean alimente) {
        PharmacyService.bind();
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, alimente);
        helper.setBlock(S, machine(kind));
        return coffret;
    }

    static void enMarche(GameTestHelper helper, CabinetBlockEntity coffret, BlockPos... stations) {
        helper.assertTrue(coffret.state() == MachineState.RUNNING, "coffret en marche : " + coffret.state());
        for (BlockPos s : stations.length == 0 ? new BlockPos[] {S} : stations) {
            helper.assertTrue(StationsGameTests.dansLaSalle(helper, coffret, s), "station dans la salle : " + s);
        }
    }

    static JoueurDeTest medecin(SoinsGameTests.Scene scene, String nom) {
        return StationsGameTests.joueur(scene, nom, RoleBook.DOCTOR_ROLE_ID, PRES);
    }

    static StationData etat(GameTestHelper helper, BlockPos pos) {
        StationData d = PoweredRooms.stationData(helper.getLevel(), helper.absolutePos(pos)).orElse(null);
        if (d == null) {
            helper.fail("la machine n'a pas d'état (aucun coffret ne la possède)");
        }
        return d;
    }

    static StationData etat(GameTestHelper helper) {
        return etat(helper, S);
    }

    static boolean lancer(GameTestHelper helper, JoueurDeTest j, BlockPos pos) {
        return HospitalPackets.handleAction(j.joueur(), helper.absolutePos(pos), HospitalPackets.ACTION_START);
    }

    static boolean lancer(GameTestHelper helper, JoueurDeTest j) {
        return lancer(helper, j, S);
    }

    /** Le choix de la pilule par le paquet du bouton, par son index dans la famille de la substance posée. */
    static boolean choisir(GameTestHelper helper, JoueurDeTest j, BlockPos pos, int index) {
        return HospitalPackets.handleAction(j.joueur(), helper.absolutePos(pos), PharmacyService.ACTION_CHOOSE + index);
    }

    static int indexDe(GameTestHelper helper, String famille, ResourceLocation pilule) {
        List<ResourceLocation> offertes = PharmacyStations.pillsOf(famille);
        helper.assertTrue(offertes.contains(pilule), pilule + " offerte pour " + famille + " : " + offertes);
        return offertes.indexOf(pilule);
    }

    static ResourceLocation id(ItemStack stack) {
        return ForgeRegistries.ITEMS.getKey(stack.getItem());
    }

    static ItemStack preparation(String famille, int n) {
        return FamilyItem.of(PharmacyRegistry.PREPARATION.get(), famille, n);
    }

    static ItemStack substance(String famille, int n) {
        return FamilyItem.of(PharmacyRegistry.SUBSTANCE.get(), famille, n);
    }

    static boolean est(ItemStack stack, ItemStack attendu) {
        return ItemStack.isSameItemSameTags(stack, attendu) && stack.getCount() == attendu.getCount();
    }

    /** Les ingrédients d'une pesée d'antalgiques, avec du surplus de sel. */
    static void antalgiques(StationData d) {
        d.set(0, new ItemStack(Items.DANDELION, 2));
        d.set(1, new ItemStack(Items.HONEY_BOTTLE, 1));
        d.set(2, new ItemStack(FoodRegistry.SALT.get(), 5));
    }

    static String contenu(StationData d) {
        return d == null ? "absent" : d.toTag().toString();
    }

    /** Des durées d'une seconde le temps d'un essai (les quantités restent) ; {@link #ranger} les rend. */
    static void raccourcir() {
        if (donnees == null) {
            donnees = PharmacyData.table();
        }
        PharmacyData.Amounts a = donnees.amounts();
        PharmacyData.set(new PharmacyData.Table(donnees.families(), donnees.pills(), new PharmacyData.Amounts(
                a.flaskPills(), a.substancePerPreparation(), a.pillsPerSubstance(), 1, 1, 1, 1)));
    }

    static void ranger(ServerLevel level) {
        if (donnees != null) {
            PharmacyData.set(donnees);
            donnees = null;
        }
        StationsGameTests.ranger(level);
    }
}
