package dev.oneforallsurvival.police.tape.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.tape.TapeActionPacket;
import dev.oneforallsurvival.police.tape.TapeRules;
import dev.oneforallsurvival.police.tape.TapeSyncPacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Les bandes vues par le client : le ruban tendu (ou ses deux bouts qui pendent) et le clic qui le vise. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class ClientTapes {

    private static final ResourceLocation BAND =
            new ResourceLocation(OneForAllSurvival.MODID, "textures/misc/crime_tape_band.png");
    private static final double RANGE_SQR = 64 * 64;
    private static final double HALF = 2.0 / 16;
    private static final double STUB = 0.6;

    private static List<TapeSyncPacket.Line> tapes = List.of();

    private ClientTapes() {}

    public static void receive(TapeSyncPacket packet) {
        tapes = packet.lines();
    }

    /** Pour les essais : les bandes connues. */
    public static List<TapeSyncPacket.Line> known() {
        return tapes;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        tapes = List.of();
    }

    /** La bande que le regard touche avant tout bloc, ou {@code null}. */
    public static TapeSyncPacket.Line aimed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || tapes.isEmpty()) {
            return null;
        }
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        double reach = 5.0;
        HitResult hit = mc.hitResult;
        if (hit != null && hit.getType() != HitResult.Type.MISS) {
            reach = Math.min(reach, hit.getLocation().distanceTo(eye) + 0.05);
        }
        TapeSyncPacket.Line best = null;
        double nearest = Double.MAX_VALUE;
        for (TapeSyncPacket.Line tape : tapes) {
            double along = TapeRules.aim(new double[] {eye.x, eye.y, eye.z}, new double[] {look.x, look.y, look.z},
                    reach, tape.a(), tape.b(), 0.2);
            if (along >= 0 && along < nearest) {
                nearest = along;
                best = tape;
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() && !event.isUseItem()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Le rouleau en main s'attache au bloc visé : le clic droit lui reste.
        if (mc.player == null || event.isUseItem()
                && mc.player.getMainHandItem().getItem() instanceof dev.oneforallsurvival.police.tape.TapeItem) {
            return;
        }
        TapeSyncPacket.Line tape = aimed();
        if (tape == null) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            mc.player.swing(InteractionHand.MAIN_HAND);
            BenchNetwork.CHANNEL.sendToServer(new TapeActionPacket(tape.id(), event.isAttack()));
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || tapes.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(BAND));
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (TapeSyncPacket.Line tape : tapes) {
            Vec3 a = new Vec3(tape.a()[0], tape.a()[1], tape.a()[2]);
            Vec3 b = new Vec3(tape.b()[0], tape.b()[1], tape.b()[2]);
            if (a.distanceToSqr(camera) > RANGE_SQR) {
                continue;
            }
            if (tape.cut()) {
                Vec3 along = b.subtract(a).normalize().scale(0.15);
                // Un bout pend : sa largeur est à l'horizontale, sinon il se voit par la tranche.
                Vec3 across = along.normalize().scale(HALF);
                ribbon(pose, buffer, a, a.add(along).add(0, -STUB, 0), across);
                ribbon(pose, buffer, b, b.subtract(along).add(0, -STUB, 0), across);
            } else {
                ribbon(pose, buffer, a, b, new Vec3(0, HALF, 0));
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityCutoutNoCull(BAND));
    }

    /** Le ruban, découpé par bloc : chaque morceau a sa lumière, et le motif se répète sans s'étirer. */
    private static void ribbon(PoseStack pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 width) {
        Matrix4f at = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        double length = b.subtract(a).length();
        int pieces = Math.max(1, (int) Math.ceil(length));
        for (int i = 0; i < pieces; i++) {
            Vec3 p = a.lerp(b, (double) i / pieces);
            Vec3 q = a.lerp(b, (double) (i + 1) / pieces);
            BlockPos middle = BlockPos.containing(p.lerp(q, 0.5));
            int light = Minecraft.getInstance().level.hasChunkAt(middle)
                    ? LevelRenderer.getLightColor(Minecraft.getInstance().level, middle) : LightTexture.FULL_BRIGHT;
            float u = (float) (length / pieces);
            vertex(buffer, at, normal, p.add(width), 0, 0, light);
            vertex(buffer, at, normal, q.add(width), u, 0, light);
            vertex(buffer, at, normal, q.subtract(width), u, 1, light);
            vertex(buffer, at, normal, p.subtract(width), 0, 1, light);
        }
    }

    private static void vertex(VertexConsumer buffer, Matrix4f at, Matrix3f normal, Vec3 v, float u, float tv,
            int light) {
        buffer.vertex(at, (float) v.x, (float) v.y, (float) v.z).color(255, 255, 255, 255).uv(u, tv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
    }
}
