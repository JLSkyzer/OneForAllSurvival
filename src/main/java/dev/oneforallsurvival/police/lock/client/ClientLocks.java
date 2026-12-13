package dev.oneforallsurvival.police.lock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.lock.LockSyncPacket;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Les serrures vues par le client : un cadenas dessiné sur le battant d'une porte ou d'une trappe, sur les poteaux d'un
 * portillon, sur la face d'un coffre et les côtés d'un tonneau ; arraché quand la serrure est forcée.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class ClientLocks {

    private static final Map<ChunkPos, List<LockSyncPacket.Mark>> CHUNKS = new HashMap<>();
    private static final ResourceLocation SHUT =
            new ResourceLocation(OneForAllSurvival.MODID, "textures/misc/padlock.png");
    private static final ResourceLocation FORCED =
            new ResourceLocation(OneForAllSurvival.MODID, "textures/misc/padlock_forced.png");
    private static final double RANGE_SQR = 40 * 40;
    private static final double HALF_WIDTH = 2.5 / 16;
    private static final double HALF_HEIGHT = 3.125 / 16;

    private ClientLocks() {}

    public static void receive(LockSyncPacket packet) {
        if (packet.marks().isEmpty()) {
            CHUNKS.remove(packet.chunkPos());
        } else {
            CHUNKS.put(packet.chunkPos(), packet.marks());
        }
    }

    /** Vrai si le client sait une serrure fermée sur cette case. */
    public static boolean shut(BlockPos pos) {
        LockSyncPacket.Mark mark = at(pos);
        return mark != null && !mark.forced();
    }

    /** Pour les essais : la marque connue de cette case, ou {@code null}. */
    public static LockSyncPacket.Mark at(BlockPos pos) {
        return CHUNKS.getOrDefault(new ChunkPos(pos), List.of()).stream()
                .filter(mark -> mark.pos().equals(pos)).findFirst().orElse(null);
    }

    /** Un morceau oublié : le serveur ne renvoie rien au retour quand sa dernière serrure a été reprise entre-temps. */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            CHUNKS.remove(event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CHUNKS.clear();
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            CHUNKS.clear();
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || CHUNKS.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        for (List<LockSyncPacket.Mark> marks : CHUNKS.values()) {
            for (LockSyncPacket.Mark mark : marks) {
                if (mark.pos().distToCenterSqr(eye) <= RANGE_SQR) {
                    draw(level, pose, buffers, mark);
                }
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityCutoutNoCull(SHUT));
        buffers.endBatch(RenderType.entityCutoutNoCull(FORCED));
    }

    private static void draw(ClientLevel level, PoseStack pose, MultiBufferSource buffers, LockSyncPacket.Mark mark) {
        BlockPos pos = mark.pos();
        BlockState state = level.getBlockState(pos);
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(mark.forced() ? FORCED : SHUT));
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return;
        }
        AABB box = shape.bounds();
        Vec3 origin = Vec3.atLowerCornerOf(pos);
        if (state.getBlock() instanceof ChestBlock) {
            Direction front = state.getValue(ChestBlock.FACING);
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type == ChestType.RIGHT) {
                return; // Un seul cadenas par double coffre, à la jointure, porté par la moitié gauche.
            }
            Vec3 center = origin.add(0.5, 0.45, 0.5);
            if (type == ChestType.LEFT) {
                Direction toOther = ChestBlock.getConnectedDirection(state);
                center = center.add(toOther.getStepX() * 0.5, 0, toOther.getStepZ() * 0.5);
            }
            face(level, pose, buffer, pos, center, front, 7.0 / 16);
        } else if (state.getBlock() instanceof BarrelBlock) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                face(level, pose, buffer, pos, origin.add(0.5, 0.5, 0.5), side, 0.5);
            }
        } else if (state.getBlock() instanceof DoorBlock) {
            if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                return;
            }
            Direction.Axis thin = box.getXsize() < box.getZsize() ? Direction.Axis.X : Direction.Axis.Z;
            slab(level, pose, buffer, pos, origin.add(box.getCenter().x, 0.9, box.getCenter().z), box, thin);
        } else if (state.getBlock() instanceof FenceGateBlock) {
            Direction facing = state.getValue(FenceGateBlock.FACING);
            double wide = state.getValue(FenceGateBlock.OPEN) ? 0.42 : 0.0;
            Direction across = facing.getClockWise();
            Vec3 center = origin.add(0.5 + across.getStepX() * wide, 0.55, 0.5 + across.getStepZ() * wide);
            double half = state.getValue(FenceGateBlock.OPEN) ? 2.0 / 16 : 1.5 / 16;
            face(level, pose, buffer, pos, center, facing, half);
            face(level, pose, buffer, pos, center, facing.getOpposite(), half);
        } else {
            Direction.Axis thin = box.getYsize() < Math.min(box.getXsize(), box.getZsize()) ? Direction.Axis.Y
                    : box.getXsize() < box.getZsize() ? Direction.Axis.X : Direction.Axis.Z;
            slab(level, pose, buffer, pos, origin.add(box.getCenter()), box, thin);
        }
    }

    /** Les deux grandes faces d'un battant d'épaisseur {@code axis}. */
    private static void slab(ClientLevel level, PoseStack pose, VertexConsumer buffer, BlockPos pos, Vec3 center,
            AABB box, Direction.Axis axis) {
        double half = (box.max(axis) - box.min(axis)) / 2;
        face(level, pose, buffer, pos, center, Direction.get(Direction.AxisDirection.POSITIVE, axis), half);
        face(level, pose, buffer, pos, center, Direction.get(Direction.AxisDirection.NEGATIVE, axis), half);
    }

    /** Un cadenas à {@code depth} du centre, tourné vers {@code side}. */
    private static void face(ClientLevel level, PoseStack pose, VertexConsumer buffer, BlockPos pos, Vec3 center,
            Direction side, double depth) {
        Vec3 normal = Vec3.atLowerCornerOf(side.getNormal());
        Vec3 up = side.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, -1) : new Vec3(0, 1, 0);
        Vec3 right = up.cross(normal);
        Vec3 middle = center.add(normal.scale(depth + 0.004));
        Vec3 x = right.scale(HALF_WIDTH);
        Vec3 y = up.scale(HALF_HEIGHT);
        int light = LevelRenderer.getLightColor(level, pos.relative(side));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normals = pose.last().normal();
        vertex(buffer, matrix, normals, middle.subtract(x).subtract(y), 0F, 0.625F, light, normal);
        vertex(buffer, matrix, normals, middle.add(x).subtract(y), 0.5F, 0.625F, light, normal);
        vertex(buffer, matrix, normals, middle.add(x).add(y), 0.5F, 0F, light, normal);
        vertex(buffer, matrix, normals, middle.subtract(x).add(y), 0F, 0F, light, normal);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, Matrix3f normals, Vec3 at, float u, float v,
            int light, Vec3 normal) {
        buffer.vertex(matrix, (float) at.x, (float) at.y, (float) at.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normals, (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }
}
