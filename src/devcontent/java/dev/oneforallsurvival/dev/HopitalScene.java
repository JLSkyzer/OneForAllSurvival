package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.hospital.xray.ClicheService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La salle d'hôpital des essais réels du lot M5 (tâche 11), construite avec les vrais blocs d'Hospitals, un coffret
 * alimenté par un vrai fil de Create Crafts & Additions depuis une source posée à l'écart, et un autoclave rempli par un
 * vrai tuyau de Create (réservoir, pompe, moteur). Toutes les positions sont relatives à l'origine {@code o} : le niveau
 * des blocs, devant le coffret (le sol est à {@code o.y - 1}). Sur le fil du serveur seulement. Développement seulement.
 */
public final class HopitalScene {

    public static final BlockPos COFFRET = new BlockPos(0, 0, 7);
    public static final BlockPos SOURCE = new BlockPos(4, 0, 7);
    public static final BlockPos SUPPORT = new BlockPos(-3, 0, 4);
    public static final BlockPos RADIO = new BlockPos(-1, 0, 4);
    public static final BlockPos NEGATOSCOPE = new BlockPos(0, 1, 4);
    public static final BlockPos TABLE = new BlockPos(2, 0, 4);
    public static final BlockPos ANESTHESIE = new BlockPos(4, 0, 4);
    public static final BlockPos CENTRIFUGEUSE = new BlockPos(-5, 0, 4);
    public static final BlockPos PURIFICATEUR = new BlockPos(-6, 0, 4);
    public static final BlockPos AUTOCLAVE = new BlockPos(6, 0, 4);
    public static final BlockPos SOURCE_AUTOCLAVE = new BlockPos(6, 0, 5);
    public static final BlockPos POMPE = new BlockPos(8, 0, 4);
    public static final BlockPos RESERVOIR = new BlockPos(10, 0, 4);
    private static final BlockPos ENGRENAGE = new BlockPos(8, 1, 4);
    private static final BlockPos MOTEUR = new BlockPos(9, 1, 4);

    private HopitalScene() {}

    public static Block bloc(String id) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
        if (b == null || b == Blocks.AIR) {
            throw new IllegalStateException("bloc absent : " + id + " (lancer avec -PwithPack)");
        }
        return b;
    }

    private static void poser(ServerLevel monde, BlockPos pos, String id, String... proprietes) {
        BlockState etat = bloc(id).defaultBlockState();
        for (int i = 0; i + 1 < proprietes.length; i += 2) {
            etat = ReseauxDev.avec(etat, proprietes[i], proprietes[i + 1]);
        }
        monde.setBlock(pos, etat, Block.UPDATE_ALL);
    }

    /** Dalle, air, et tous les blocs, sans fil ni moteur : le coffret est vide de courant, l'autoclave vide d'eau. */
    public static void construire(ServerLevel monde, BlockPos o) {
        for (int x = -10; x <= 14; x++) {
            for (int z = -3; z <= 10; z++) {
                monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
                for (int y = 0; y < 5; y++) {
                    monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (ClicheFrameEntity cadre : monde.getEntitiesOfClass(ClicheFrameEntity.class,
                new net.minecraft.world.phys.AABB(o).inflate(16))) {
            cadre.discard();
        }
        monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), Block.UPDATE_ALL);
        poser(monde, o.offset(SOURCE), "createaddition:creative_energy");
        poser(monde, o.offset(SUPPORT), "hospitals:xray_bucky_stand", "facing", "north");
        poser(monde, o.offset(RADIO), "hospitals:x_ray_machine", "facing", "north");
        monde.setBlock(o.offset(NEGATOSCOPE).south(), Blocks.WHITE_CONCRETE.defaultBlockState(), Block.UPDATE_ALL);
        poser(monde, o.offset(NEGATOSCOPE), "hospitals:xray_light_box_blank", "facing", "north");
        poser(monde, o.offset(TABLE), "hospitals:operating_table");
        poser(monde, o.offset(ANESTHESIE), "hospitals:anaesthetic_machine", "facing", "north");
        poser(monde, o.offset(CENTRIFUGEUSE), "hospitals:centrifuge", "facing", "north");
        poser(monde, o.offset(PURIFICATEUR), "hospitals:purifier", "facing", "north");
        monde.setBlock(o.offset(AUTOCLAVE), HospitalRegistry.AUTOCLAVE.get().defaultBlockState(), Block.UPDATE_ALL);
        poser(monde, o.offset(SOURCE_AUTOCLAVE), "createaddition:creative_energy");
        // La chaîne d'eau : réservoir, tuyau, pompe vers l'ouest, tuyau, autoclave.
        poser(monde, o.offset(RESERVOIR), "create:fluid_tank");
        poser(monde, o.offset(RESERVOIR).west(), "create:fluid_pipe");
        poser(monde, o.offset(POMPE), "create:mechanical_pump", "facing", "west");
        poser(monde, o.offset(POMPE).west(), "create:fluid_pipe");
    }

    /** Les connecteurs et le fil, par leurs objets (deux clics de bobine), comme le ferait un joueur. */
    public static List<String> cabler(ServerLevel monde, BlockPos o) {
        List<String> journal = new ArrayList<>();
        BlockPos source = o.offset(SOURCE);
        BlockPos coffret = o.offset(COFFRET);
        ReseauxDev.cliquer(monde, "createaddition:connector", source, Direction.UP, Direction.DOWN, 1, journal);
        ReseauxDev.cliquer(monde, "createaddition:connector", coffret, Direction.UP, Direction.DOWN, 1, journal);
        ReseauxDev.tirerFil(monde, "createaddition:copper_spool", source.above(), coffret.above(), journal);
        return journal;
    }

    /** Le moteur et son engrenage : la pompe tourne. */
    public static void moteur(ServerLevel monde, BlockPos o) {
        poser(monde, o.offset(ENGRENAGE), "create:cogwheel", "axis", "x");
        poser(monde, o.offset(MOTEUR), "create:creative_motor", "facing", "west");
    }

    /** Remplit le réservoir d'eau potable (l'eau que la ville met dans un tonneau). */
    public static int remplirReservoir(ServerLevel monde, BlockPos o) {
        var be = monde.getBlockEntity(o.offset(RESERVOIR));
        if (be == null) {
            return 0;
        }
        return be.getCapability(ForgeCapabilities.FLUID_HANDLER)
                .map(h -> h.fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 8000), IFluidHandler.FluidAction.EXECUTE))
                .orElse(0);
    }

    /** Coupe le courant du coffret : la source devient une pierre (le connecteur reste) et la réserve se vide. */
    public static void couper(ServerLevel monde, BlockPos o) {
        monde.setBlock(o.offset(SOURCE), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        CabinetBlockEntity be = coffret(monde, o);
        if (be != null) {
            be.drainEnergy(Integer.MAX_VALUE);
        }
    }

    public static void retablir(ServerLevel monde, BlockPos o) {
        poser(monde, o.offset(SOURCE), "createaddition:creative_energy");
    }

    public static CabinetBlockEntity coffret(ServerLevel monde, BlockPos o) {
        return monde.getBlockEntity(o.offset(COFFRET)) instanceof CabinetBlockEntity be ? be : null;
    }

    public static AutoclaveBlockEntity autoclave(ServerLevel monde, BlockPos o) {
        return monde.getBlockEntity(o.offset(AUTOCLAVE)) instanceof AutoclaveBlockEntity be ? be : null;
    }

    public static StationData station(ServerLevel monde, BlockPos o, BlockPos relatif) {
        return PoweredRooms.stationData(monde, o.offset(relatif)).orElse(null);
    }

    /** L'état de la salle en une ligne « clé=valeur », lue par la console dans les bancs et l'E2E. */
    public static String etat(ServerLevel monde, BlockPos o) {
        CabinetBlockEntity c = coffret(monde, o);
        AutoclaveBlockEntity a = autoclave(monde, o);
        StationData centri = c == null ? null : station(monde, o, CENTRIFUGEUSE);
        var cliche = ClicheService.frameAt(monde, o.offset(NEGATOSCOPE));
        StringBuilder s = new StringBuilder("HOPITAL");
        if (c == null) {
            s.append(" coffret=absent");
        } else {
            s.append(" energie=").append(c.energy().getEnergyStored()).append(" alim=").append(c.isSupplying())
                    .append(" salle=").append(c.room().size()).append(" etatCoffret=").append(c.state());
        }
        s.append(" cliche=").append(cliche.isPresent()).append(" allume=")
                .append(cliche.map(f -> f.isPowered()).orElse(false));
        if (centri != null) {
            s.append(" centri=").append(centri.progress()).append('/').append(centri.total()).append(" tourne=")
                    .append(centri.running()).append(" sorties=").append(!centri.get(2).isEmpty()
                            || !centri.get(3).isEmpty());
        }
        if (a != null) {
            s.append(" eau=").append(a.waterTank().getFluidAmount()).append(" sales=").append(a.dirtyCount())
                    .append(" autoclave=").append(a.state());
        }
        return s.toString();
    }
}
