package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import java.util.Optional;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Le cliché sur son négatoscope (lot M5, tâche 5) : l'image de {@link dev.oneforallsurvival.hospital.xray.ClicheImage}
 * collée sur le verre du négatoscope vide d'Hospitals. Alimenté, elle est dessinée à pleine lumière (rétroéclairée, quelle
 * que soit la lumière de la pièce) ; sans courant, c'est l'aplat sombre de la plaque éteinte, à la lumière de la pièce.
 *
 * <p>Mesures relevées sur le modèle du négatoscope vide d'Hospitals ({@code hr_004_light_box_model}, bloc de 16) : verre de
 * 0,25 à 15,75 en largeur, de 1,125 à 15,375 en hauteur, sa face avant à 14,125 de profondeur, le rebord avant à 13,875 ;
 * l'image est posée à 14, entre les deux. Le cadre est centré sur le bloc, à 1/32 de bloc du fond.
 */
public final class ClicheRenderer extends EntityRenderer<ClicheFrameEntity> {

    private static final float HALF_WIDTH = 7.75f / 16f;
    private static final float HALF_HEIGHT = 7.125f / 16f;
    private static final float CENTER_Y = 0.25f / 16f;
    /** Devant le verre (14,125), derrière le rebord (13,875), compté depuis le centre du cadre. */
    private static final float FRONT_Z = -(2f / 16f - 1f / 32f);

    public ClicheRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ClicheFrameEntity frame, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light) {
        Optional<ClicheData> data = frame.data();
        if (data.isEmpty()) {
            return;
        }
        boolean powered = frame.isPowered();
        int lit = powered ? LightTexture.FULL_BRIGHT
                : LevelRenderer.getLightColor(frame.level(), frame.getPos().relative(frame.getDirection()));
        ResourceLocation texture = ClicheTextures.of(data.get(), powered);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        // Vue de face (de -Z vers +Z local), la droite du spectateur est -X : la gauche de l'image est en +X.
        vertex(consumer, matrix, normal, HALF_WIDTH, CENTER_Y + HALF_HEIGHT, 0f, 0f, lit);
        vertex(consumer, matrix, normal, -HALF_WIDTH, CENTER_Y + HALF_HEIGHT, 1f, 0f, lit);
        vertex(consumer, matrix, normal, -HALF_WIDTH, CENTER_Y - HALF_HEIGHT, 1f, 1f, lit);
        vertex(consumer, matrix, normal, HALF_WIDTH, CENTER_Y - HALF_HEIGHT, 0f, 1f, lit);
        pose.popPose();
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal, float x, float y, float u,
            float v, int light) {
        consumer.vertex(matrix, x, y, FRONT_Z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0f, 0f, -1f).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(ClicheFrameEntity frame) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
