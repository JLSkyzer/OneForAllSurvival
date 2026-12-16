package dev.oneforallsurvival.casino.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.slots.SlotReels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Les rouleaux et le jackpot de la machine à sous, dans le monde : tout joueur proche voit les trois rouleaux tourner et
 * s'arrêter l'un après l'autre sur les cases tirées par le serveur, et la cagnotte affichée au-dessus. Le dessin se fait dans le
 * repère du bloc principal tourné vers le nord (la face avant est la face nord), puis le bloc est tourné selon son orientation.
 * Les fenêtres sont dessinées à pleine lumière (l'écran de la machine est allumé).
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SlotWorldRenderer {

    private static final double RANGE = 32.0D;
    /** Fenêtres des rouleaux sur la face avant, en pixels de bloc (le bloc principal fait 16 de large et la machine 32 de haut). */
    private static final float WIN_W = 3.6F;
    private static final float WIN_H = 5.4F;
    private static final float WIN_Y = 17.4F;
    private static final float WIN_X0 = 2.0F;
    private static final float WIN_STEP = 4.2F;
    /** Profondeur de la face des fenêtres (la face avant de la machine est en z = 2). */
    private static final float FRONT_Z = 1.8F;
    /** Profondeur du texte de l'enseigne : devant la face avant de la tête de la machine (z = 1), sinon il est caché dedans. */
    private static final float SIGN_Z = 0.85F;

    /** Une machine dont l'enseigne reste à écrire, avec sa matrice déjà placée devant la machine. */
    private record Sign(PoseStack.Pose pose, SlotClient.View view) {}

    private SlotWorldRenderer() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || SlotClient.views().isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(SlotClient.SYMBOLS);
        VertexConsumer consumer = buffers.getBuffer(type);
        PoseStack stack = event.getPoseStack();
        float partial = event.getPartialTick();
        List<BlockPos> gone = new ArrayList<>();
        List<Sign> signs = new ArrayList<>();
        for (SlotClient.View view : SlotClient.views()) {
            BlockPos pos = view.packet().pos();
            if (!mc.level.isLoaded(pos)) {
                continue;
            }
            BlockState state = mc.level.getBlockState(pos);
            if (!state.is(CasinoRegistry.SLOT_MACHINE.get())) {
                gone.add(pos);
                continue;
            }
            if (pos.distToCenterSqr(cam.x, cam.y, cam.z) > RANGE * RANGE) {
                continue;
            }
            Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
            stack.pushPose();
            stack.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            stack.translate(0.5D, 0.0D, 0.5D);
            stack.mulPose(Axis.YP.rotationDegrees(-((facing.get2DDataValue() + 2) % 4) * 90.0F));
            stack.translate(-0.5D, 0.0D, -0.5D);
            for (int reel = 0; reel < SlotReels.REELS; reel++) {
                drawReel(stack, consumer, view.reelPosition(reel, partial), WIN_X0 + reel * WIN_STEP);
            }
            signs.add(new Sign(copy(stack), view));
            stack.popPose();
        }
        buffers.endBatch(type);
        for (Sign sign : signs) {
            drawJackpot(mc, buffers, sign.pose(), sign.view());
        }
        buffers.endBatch();
        for (BlockPos pos : gone) {
            SlotClient.forget(pos);
        }
    }

    private static PoseStack.Pose copy(PoseStack stack) {
        PoseStack holder = new PoseStack();
        holder.last().pose().set(stack.last().pose());
        holder.last().normal().set(stack.last().normal());
        return holder.last();
    }

    /** Un rouleau : les cases visibles de la bande, rognées à la fenêtre, centrées sur la position. */
    private static void drawReel(PoseStack stack, VertexConsumer consumer, float position, float x0) {
        float cell = WIN_W;
        float centerY = WIN_Y + WIN_H / 2F;
        int first = (int) Math.floor(position - (WIN_H / 2F) / cell) - 1;
        int last = (int) Math.ceil(position + (WIN_H / 2F) / cell) + 1;
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        for (int k = first; k <= last; k++) {
            float bottom = centerY + (k - position) * cell - cell / 2F;
            float top = bottom + cell;
            float y0 = Math.max(bottom, WIN_Y);
            float y1 = Math.min(top, WIN_Y + WIN_H);
            if (y1 <= y0) {
                continue;
            }
            int id = SlotReels.symbolAt(k).id();
            float vTop = (id + (top - y1) / cell) / 7F;
            float vBottom = (id + (top - y0) / cell) / 7F;
            // Vu de face, la gauche du spectateur est du côté des x croissants.
            vertex(consumer, m, n, x0 + WIN_W, y0, 0F, vBottom);
            vertex(consumer, m, n, x0 + WIN_W, y1, 0F, vTop);
            vertex(consumer, m, n, x0, y1, 1F, vTop);
            vertex(consumer, m, n, x0, y0, 1F, vBottom);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n, float x, float y, float u, float v) {
        consumer.vertex(m, x / 16F, y / 16F, FRONT_Z / 16F).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n, 0F, 0F, -1F).endVertex();
    }

    /** Le jackpot sur l'enseigne en haut de la machine, du côté des fenêtres. */
    private static void drawJackpot(Minecraft mc, MultiBufferSource buffers, PoseStack.Pose base, SlotClient.View view) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(base.pose());
        stack.last().normal().set(base.normal());
        Font font = mc.font;
        Component title = Component.translatable("gui.oneforallsurvival.casino.slots.sign");
        Component amount = Component.literal(String.valueOf(view.packet().pool()));
        drawCentered(font, stack, buffers, title, 8F, 30.8F, 0.22F, 0xFFE9C06E);
        drawCentered(font, stack, buffers, amount, 8F, 28.5F, 0.26F, 0xFFFFFFFF);
    }

    private static void drawCentered(Font font, PoseStack stack, MultiBufferSource buffers, Component text, float xCenter, float y,
            float scale, int color) {
        stack.pushPose();
        // Vu de face la gauche du spectateur est du côté des x croissants : on retourne x ; le haut de la police est le bas du bloc.
        stack.translate(xCenter / 16.0D, y / 16.0D, SIGN_Z / 16.0D);
        stack.scale(-scale / 16F, -scale / 16F, scale / 16F);
        float width = font.width(text);
        font.drawInBatch(text, -width / 2F, 0F, color, false, stack.last().pose(), buffers, Font.DisplayMode.NORMAL, 0,
                LightTexture.FULL_BRIGHT);
        stack.popPose();
    }
}
