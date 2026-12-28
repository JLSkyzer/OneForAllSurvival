package dev.oneforallsurvival.companion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oneforallsurvival.companion.CompanionEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Dessine un compagnon : son maillage simplifié est habillé sur le processeur à chaque image (six os, deux par sommet),
 * puis envoyé comme des quadrilatères dégénérés. Marche et balancement des bras suivent le pas de l'entité ; la tête regarde.
 */
public final class CompanionRenderer extends EntityRenderer<CompanionEntity> {

    private static final float MAX_HEAD_YAW = 55.0F;
    private static final float MAX_HEAD_PITCH = 35.0F;

    private final float[] bones = new float[CompanionModelData.BONES * CompanionPose.SIZE];
    private float[] scratchPos = new float[0];
    private float[] scratchNor = new float[0];

    public CompanionRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.35F;
    }

    @Override
    public ResourceLocation getTextureLocation(CompanionEntity entity) {
        return CompanionModels.texture(entity.kind().id() + "_0");
    }

    @Override
    public void render(CompanionEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight) {
        CompanionModelData model = CompanionModels.get(entity.kind());
        if (model != null) {
            draw(entity, model, partialTick, poseStack, buffers, packedLight);
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    private void draw(CompanionEntity entity, CompanionModelData model, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight) {
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float netHeadYaw = Mth.clamp(Mth.wrapDegrees(headYaw - bodyYaw), -MAX_HEAD_YAW, MAX_HEAD_YAW);
        float limbSwing = entity.walkAnimation.position(partialTick);
        float limbAmount = Math.min(1.0F, entity.walkAnimation.speed(partialTick));
        float age = entity.tickCount + partialTick;

        float legAngle = Mth.cos(limbSwing * 0.6662F) * 0.9F * limbAmount;
        float armSway = Mth.sin(age * 0.067F) * 0.035F;
        float bob = Math.abs(Mth.cos(limbSwing * 0.6662F)) * 0.03F * limbAmount + Mth.sin(age * 0.09F) * 0.004F;
        CompanionPose.compute(model, legAngle, armSway, (float) Math.toRadians(-netHeadYaw),
                (float) Math.toRadians(Mth.clamp(pitch, -MAX_HEAD_PITCH, MAX_HEAD_PITCH)), bones);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.translate(0.0F, bob, 0.0F);
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normalMatrix = pose.normal();
        for (CompanionModelData.Part part : model.parts) {
            int n = part.vertexCount() * 3;
            if (scratchPos.length < n) {
                scratchPos = new float[n];
                scratchNor = new float[n];
            }
            CompanionPose.skin(part, bones, scratchPos, scratchNor);
            VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(CompanionModels.texture(part.texture)));
            int[] idx = part.indices;
            for (int t = 0; t < idx.length; t += 3) {
                emit(consumer, matrix, normalMatrix, part, idx[t], packedLight);
                emit(consumer, matrix, normalMatrix, part, idx[t + 1], packedLight);
                emit(consumer, matrix, normalMatrix, part, idx[t + 2], packedLight);
                emit(consumer, matrix, normalMatrix, part, idx[t + 2], packedLight);   // un quadrilatère dont le dernier sommet se répète
            }
        }
        poseStack.popPose();
    }

    private void emit(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix, CompanionModelData.Part part, int v,
            int packedLight) {
        int i = v * 3;
        consumer.vertex(matrix, scratchPos[i], scratchPos[i + 1], scratchPos[i + 2])
                .color(255, 255, 255, 255)
                .uv(part.uv[v * 2], part.uv[v * 2 + 1])
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normalMatrix, scratchNor[i], scratchNor[i + 1], scratchNor[i + 2])
                .endVertex();
    }
}
