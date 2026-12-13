package dev.oneforallsurvival.police.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oneforallsurvival.police.poster.PosterCases;
import dev.oneforallsurvival.police.poster.WantedPosterBlock;
import dev.oneforallsurvival.police.poster.WantedPosterBlockEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** Le nom et la récompense écrits sur l'affiche, ou « Affaire close ». */
public final class PosterRenderer implements BlockEntityRenderer<WantedPosterBlockEntity> {

    /** Largeur utile de l'affiche, en points de police (un point vaut 1/96 de bloc). */
    private static final int WIDTH = 72;

    private final Font font;

    public PosterRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(WantedPosterBlockEntity poster, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        PosterCases.Case shown = poster.shown();
        if (shown == null) {
            return;
        }
        Direction facing = poster.getBlockState().getValue(WantedPosterBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        // Juste devant la face de l'affiche (épaisseur d'un pixel contre le mur).
        pose.translate(0, 0, -0.5 + 1.0 / 16 + 0.002);
        pose.scale(1F / 96, -1F / 96, 1F / 96);
        if (shown.closed()) {
            line(pose, buffers, Component.translatable(PosterScreen.KEY + "closed"), -4, 0xFF8A1C1C, light);
        } else {
            line(pose, buffers, Component.translatable(PosterScreen.KEY + "title"), -34, 0xFF5A1010, light);
            line(pose, buffers, Component.literal(shown.text().name()), 14, 0xFF101010, light);
            if (!shown.text().reward().isEmpty()) {
                line(pose, buffers, Component.literal(shown.text().reward()), 30, 0xFF3A2A10, light);
            }
        }
        pose.popPose();
    }

    /** Une ligne centrée, rétrécie pour tenir sur l'affiche. */
    private void line(PoseStack pose, MultiBufferSource buffers, Component text, int y, int color, int light) {
        int width = font.width(text);
        float fit = Math.min(1F, WIDTH / (float) Math.max(1, width));
        pose.pushPose();
        pose.translate(0, y, 0);
        pose.scale(fit, fit, 1F);
        font.drawInBatch(text, -width / 2F, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL,
                0, light);
        pose.popPose();
    }
}
