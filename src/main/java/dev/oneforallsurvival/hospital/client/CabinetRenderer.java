package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.hospital.power.CabinetBlock;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationKind;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

/**
 * Les voyants du coffret : un petit voyant lumineux posé sur chaque bloc de sa salle, vert quand le coffret alimente,
 * rouge quand il manque de courant, rouge clignotant quand il est en panne (cahier : « s'éclaire »). Le coffret les
 * dessine lui-même, jusqu'au bout de son rayon ({@code getRenderBoundingBox}) : les blocs d'Hospitals ne sont pas à nous.
 */
public final class CabinetRenderer implements BlockEntityRenderer<CabinetBlockEntity> {

    /** Côté du voyant, en blocs (2 pixels). */
    private static final float SIZE = 2.0F / 16.0F;
    /** Place du voyant sur le dessus du bloc : près de l'angle arrière droit, de façon à ne pas masquer la face avant. */
    private static final float X0 = 14.0F / 16.0F;
    private static final float Z0 = 0.0F;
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
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
        BlockPos origin = cabinet.getBlockPos();
        int count = 0;
        List<BlockPos> beds = machine == MachineState.RUNNING ? LyingClient.occupiedBeds(level) : List.of();
        for (BlockPos pos : cabinet.room()) {
            BlockState target = level.getBlockState(pos);
            if (!target.is(PoweredRooms.POWERED_MEDICAL)) {
                continue;
            }
            VoxelShape shape = target.getShape(level, pos);
            float top = shape.isEmpty() ? 1.0F : (float) shape.max(Direction.Axis.Y);
            pose.pushPose();
            pose.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
            box(consumer, pose.last().pose(), X0, top, Z0, X0 + SIZE, top + SIZE, Z0 + SIZE, color);
            StationKind kind = StationCatalog.kindOf(target).orElse(null);
            if (!beds.isEmpty() && (kind == StationKind.HEART_MONITOR || kind == StationKind.HEAD_UNIT)
                    && beat(level.getGameTime()) && near(beds, pos)) {
                // Un moniteur en marche : un second voyant bat au rythme de son bip.
                box(consumer, pose.last().pose(), 0f, top, Z0, 2 * SIZE, top + SIZE, Z0 + SIZE, BEAT);
            } else if (kind == StationKind.IV_STAND && machine == MachineState.RUNNING && cabinet.knownStation(pos)
                    .map(d -> d.slots() > 0 && !d.get(0).isEmpty()).orElse(false)) {
                // Une perfusion posée : un voyant bleu.
                box(consumer, pose.last().pose(), 0f, top, Z0, SIZE, top + SIZE, Z0 + SIZE, DRIP);
            }
            pose.popPose();
            count++;
        }
        totalNanos += System.nanoTime() - start;
        calls++;
        drawn += count;
    }

    private static final float[] BEAT = {0.6F, 1.0F, 0.95F, 0.95F};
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
