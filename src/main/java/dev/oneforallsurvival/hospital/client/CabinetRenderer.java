package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.hospital.power.CabinetBlock;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.station.StationLights;
import dev.oneforallsurvival.hospital.ward.MonitorBeep;
import java.util.List;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.MachineState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

/**
 * Les voyants du coffret : une LED sur la face avant de chaque appareil de sa salle, verte quand le coffret alimente,
 * rouge quand il manque de courant, rouge clignotante quand il est en panne (cahier : « s'éclaire ») ; les places sont
 * dans {@link StationLights}. Le coffret les
 * dessine lui-même, jusqu'au bout de son rayon ({@code getRenderBoundingBox}) : les blocs d'Hospitals ne sont pas à nous.
 */
public final class CabinetRenderer implements BlockEntityRenderer<CabinetBlockEntity> {

    /** Demi-épaisseur du trait du pouls, et son avance sur la face de l'écran (en blocs). */
    private static final float TRACE_HALF = 0.2F / 16.0F;
    private static final float TRACE_LIFT = 0.04F / 16.0F;
    /** Le battement dessiné à l'écran : {largeur, hauteur} de chaque point, de gauche à droite vu de face. */
    private static final float[][] PULSE = {{0.00F, 0.45F}, {0.26F, 0.45F}, {0.34F, 0.60F}, {0.40F, 0.45F},
            {0.47F, 0.28F}, {0.54F, 0.95F}, {0.62F, 0.08F}, {0.68F, 0.45F}, {0.79F, 0.62F}, {0.87F, 0.45F},
            {1.00F, 0.45F}};
    private static final int BLINK_TICKS = 10;

    /** Temps cumulé et nombre de rendus du coffret, relevés par les essais (F6 : le coût des voyants). */
    private static volatile long totalNanos;
    private static volatile long calls;
    private static volatile long drawn;

    public CabinetRenderer(BlockEntityRendererProvider.Context context) {}

    /** Nanosecondes cumulées dans {@code render}, nombre d'appels, nombre de voyants dessinés : pour un essai. */
    public static long[] stats() {
        return new long[] {totalNanos, calls, drawn};
    }

    public static void resetStats() {
        totalNanos = 0;
        calls = 0;
        drawn = 0;
    }

    @Override
    public void render(CabinetBlockEntity cabinet, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        long start = System.nanoTime();
        Level level = cabinet.getLevel();
        BlockState state = cabinet.getBlockState();
        if (level == null || !(state.getBlock() instanceof CabinetBlock) || cabinet.room().isEmpty()) {
            return;
        }
        MachineState machine = state.getValue(ElectricMachineBlock.STATE);
        float[] color = colorOf(machine, level.getGameTime());
        if (color == null) {
            return;
        }
        // Des quadrilatères pleins, sans éclairage ni face cachée : une LED et un trait d'écran brillent par eux-mêmes.
        VertexConsumer consumer = buffers.getBuffer(RenderType.debugQuads());
        BlockPos origin = cabinet.getBlockPos();
        int count = 0;
        List<BlockPos> beds = machine == MachineState.RUNNING ? LyingClient.occupiedBeds(level) : List.of();
        for (BlockPos pos : cabinet.room()) {
            BlockState target = level.getBlockState(pos);
            if (!target.is(PoweredRooms.POWERED_MEDICAL)) {
                continue;
            }
            StationLights.Spot spot = StationLights.spot(String.valueOf(ForgeRegistries.BLOCKS.getKey(target.getBlock())));
            Direction facing = facingOf(target);
            pose.pushPose();
            pose.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
            Matrix4f matrix = pose.last().pose();
            box(consumer, matrix, StationLights.box(spot.power(), facing), color);
            StationKind kind = StationCatalog.kindOf(target).orElse(null);
            if (spot.screen() != null && !beds.isEmpty() && near(beds, pos)) {
                // Un moniteur en marche près d'un patient : son écran trace le pouls, plus vif au moment du bip.
                trace(consumer, matrix, spot.screen(), facing, beat(level.getGameTime()) ? BEAT : PULSE_IDLE);
            } else if (kind == StationKind.IV_STAND && spot.drip() != null && machine == MachineState.RUNNING
                    && cabinet.knownStation(pos).map(d -> d.slots() > 0 && !d.get(0).isEmpty()).orElse(false)) {
                // Une perfusion posée : une LED bleue à côté de la verte.
                box(consumer, matrix, StationLights.box(spot.drip(), facing), DRIP);
            }
            pose.popPose();
            count++;
        }
        totalNanos += System.nanoTime() - start;
        calls++;
        drawn += count;
    }

    private static final float[] BEAT = {0.75F, 1.0F, 0.9F, 1.0F};
    private static final float[] PULSE_IDLE = {0.15F, 0.75F, 0.35F, 1.0F};
    private static final float[] DRIP = {0.3F, 0.65F, 1.0F, 0.95F};

    private static boolean beat(long gameTime) {
        return gameTime % MonitorBeep.PERIOD < 5;
    }

    /** Un lit occupé (lui ou sa tête, à une case) à portée du moniteur ? Comme le serveur, d'après les réglages reçus. */
    private static boolean near(List<BlockPos> beds, BlockPos monitor) {
        double range = HospitalConfig.bonusRange() + 1.0;
        for (BlockPos bed : beds) {
            if (bed.distSqr(monitor) <= range * range) {
                return true;
            }
        }
        return false;
    }

    /** La couleur du voyant selon l'état du coffret, ou {@code null} quand il est éteint (clignotant, phase éteinte). */
    static float[] colorOf(MachineState machine, long gameTime) {
        return switch (machine) {
            case RUNNING -> new float[] {0.25F, 1.0F, 0.45F, 0.95F};
            case NO_POWER -> new float[] {1.0F, 0.18F, 0.12F, 0.95F};
            case FAULT -> (gameTime / BLINK_TICKS) % 2 == 0 ? new float[] {1.0F, 0.18F, 0.12F, 0.95F} : null;
            case STOPPED -> null;
        };
    }

    @Override
    public boolean shouldRenderOffScreen(CabinetBlockEntity cabinet) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    /** Le bloc regarde-t-il quelque part ? Sinon il est dessiné comme tourné au nord. */
    private static Direction facingOf(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty direction && "facing".equals(property.getName())) {
                return state.getValue(direction);
            }
        }
        return Direction.NORTH;
    }

    /** Le trait du pouls, segment par segment, à fleur de l'écran (le bloc « au nord » a son écran face au nord). */
    private static void trace(VertexConsumer c, Matrix4f m, StationLights.Screen screen, Direction facing, float[] k) {
        float width = (screen.x1() - screen.x0()) / 16.0F;
        float height = (screen.y1() - screen.y0()) / 16.0F;
        float z = screen.z() / 16.0F - TRACE_LIFT;
        for (int i = 1; i < PULSE.length; i++) {
            // Vu de face (depuis le nord), la gauche de l'écran est du côté des x croissants.
            float ax = screen.x1() / 16.0F - PULSE[i - 1][0] * width;
            float ay = screen.y0() / 16.0F + PULSE[i - 1][1] * height;
            float bx = screen.x1() / 16.0F - PULSE[i][0] * width;
            float by = screen.y0() / 16.0F + PULSE[i][1] * height;
            float length = Mth.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay));
            float nx = -(by - ay) / length * TRACE_HALF;
            float ny = (bx - ax) / length * TRACE_HALF;
            vertex(c, m, ax + nx, ay + ny, z, facing, k);
            vertex(c, m, ax - nx, ay - ny, z, facing, k);
            vertex(c, m, bx - nx, by - ny, z, facing, k);
            vertex(c, m, bx + nx, by + ny, z, facing, k);
        }
    }

    private static void vertex(VertexConsumer c, Matrix4f m, float x, float y, float z, Direction facing, float[] k) {
        float[] p = StationLights.point(x, z, facing);
        c.vertex(m, p[0], y, p[1]).color(k[0], k[1], k[2], k[3]).endVertex();
    }

    private static void box(VertexConsumer c, Matrix4f m, float[] b, float[] k) {
        box(c, m, b[0], b[1], b[2], b[3], b[4], b[5], k);
    }

    private static void box(VertexConsumer c, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1,
            float[] k) {
        float r = k[0];
        float g = k[1];
        float b = k[2];
        float a = k[3];
        // Dessus et dessous un peu plus clairs, les côtés un peu plus sombres : la forme se lit sans éclairage.
        quad(c, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        quad(c, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.6F, g * 0.6F, b * 0.6F, a);
        quad(c, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r * 0.8F, g * 0.8F, b * 0.8F, a);
        quad(c, m, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, r * 0.8F, g * 0.8F, b * 0.8F, a);
        quad(c, m, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, r * 0.7F, g * 0.7F, b * 0.7F, a);
        quad(c, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r * 0.7F, g * 0.7F, b * 0.7F, a);
    }

    private static void quad(VertexConsumer c, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz, float r, float g, float b, float a) {
        c.vertex(m, ax, ay, az).color(r, g, b, a).endVertex();
        c.vertex(m, bx, by, bz).color(r, g, b, a).endVertex();
        c.vertex(m, cx, cy, cz).color(r, g, b, a).endVertex();
        c.vertex(m, dx, dy, dz).color(r, g, b, a).endVertex();
    }
}
