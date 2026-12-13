package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La chambre et la pharmacie des essais réels du lot M6 (tâche 11) : un lit d'Hospitals avec son moniteur et sa perche,
 * les quatre machines de la pharmacie, et un coffret alimenté par un vrai fil de Create Crafts &amp; Additions depuis une
 * source posée à l'écart. Positions relatives à l'origine {@code o} (le niveau des blocs ; le sol est à {@code o.y - 1}).
 * Sur le fil du serveur seulement. Développement seulement.
 */
public final class SejourScene {

    public static final BlockPos COFFRET = new BlockPos(0, 0, 7);
    public static final BlockPos SOURCE = new BlockPos(3, 0, 7);
    /** Le lit, pieds au nord : la tête dépasse vers le sud, sur la case libre {@code (0, 0, 4)}. */
    public static final BlockPos LIT = new BlockPos(0, 0, 3);
    public static final BlockPos MONITEUR = new BlockPos(-1, 0, 4);
    public static final BlockPos PERCHE = new BlockPos(1, 0, 4);
    public static final BlockPos BALANCE = new BlockPos(-6, 0, 4);
    public static final BlockPos ISOLATEUR = new BlockPos(-4, 0, 4);
    public static final BlockPos GELULES = new BlockPos(4, 0, 4);
    public static final BlockPos EMBOUTEILLEUSE = new BlockPos(6, 0, 4);

    private SejourScene() {}

    private static void poser(ServerLevel monde, BlockPos pos, String id, String... proprietes) {
        BlockState etat = HopitalScene.bloc(id).defaultBlockState();
        for (int i = 0; i + 1 < proprietes.length; i += 2) {
            etat = ReseauxDev.avec(etat, proprietes[i], proprietes[i + 1]);
        }
        monde.setBlock(pos, etat, Block.UPDATE_ALL);
    }

    /** Dalle, air et tous les blocs, sans fil : le coffret est vide de courant. */
    public static void construire(ServerLevel monde, BlockPos o) {
        for (int x = -10; x <= 10; x++) {
            for (int z = -4; z <= 10; z++) {
                monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
                for (int y = 0; y < 5; y++) {
                    monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), Block.UPDATE_ALL);
        poser(monde, o.offset(SOURCE), "createaddition:creative_energy");
        poser(monde, o.offset(LIT), "hospitals:hospital_bed", "facing", "north");
        poser(monde, o.offset(MONITEUR), "hospitals:heart_rate_monitor", "facing", "north");
        poser(monde, o.offset(PERCHE), "hospitals:iv_stand", "facing", "north");
        poser(monde, o.offset(BALANCE), "hospitals:analytical_balance", "facing", "north");
        poser(monde, o.offset(ISOLATEUR), "hospitals:compounding_isolator", "facing", "north");
        poser(monde, o.offset(GELULES), "hospitals:capsule_filling_machine", "facing", "north");
        poser(monde, o.offset(EMBOUTEILLEUSE), "hospitals:bottle_filling_machine", "facing", "north");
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
}
