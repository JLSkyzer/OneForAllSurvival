package dev.oneforallsurvival.smoking.hookah.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.smoking.hookah.HookahBlock;
import dev.oneforallsurvival.smoking.hookah.HookahBlockEntity;
import dev.oneforallsurvival.smoking.hookah.HookahColors;
import dev.oneforallsurvival.smoking.hookah.HookahHoses;
import dev.oneforallsurvival.smoking.hookah.HookahRegistry;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Le fil qui relie chaque tuyau pris à sa chicha, dessiné chez chaque joueur comme la ligne d'une canne à pêche : de la
 * prise à la main du fumeur, ou au bec qu'il porte à la bouche pendant qu'il aspire. Il pend un peu et prend la couleur du cuir.
 */
public final class HookahRenderer implements BlockEntityRenderer<HookahBlockEntity> {

    private static final int SEGMENTS = 24;
    private static final float WIDTH = 0.018F;

    public HookahRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(HookahBlockEntity hookah, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        Level level = hookah.getLevel();
        if (level == null || !(hookah.getBlockState().getBlock() instanceof HookahBlock)) {
            return;
        }
        BlockPos pos = hookah.getBlockPos();
        int turns = HookahHoses.turns(hookah.getBlockState().getValue(HookahBlock.FACING));
        int color = HookahColors.hose(hookah.color());
        for (int i = 0; i < hookah.hoses(); i++) {
            UUID holder = hookah.holder(i);
            Player player = holder == null ? null : level.getPlayerByUUID(holder);
            if (player == null) {
                continue;
            }
            Vec3 from = hookah.kind().outlet(i, turns);
            Vec3 to = hand(player, partialTick).subtract(pos.getX(), pos.getY(), pos.getZ());
            int endLight = LevelRenderer.getLightColor(level, player.blockPosition().above());
            VertexConsumer lines = buffers.getBuffer(RenderType.leash());
            ribbon(lines, pose.last().pose(), from, to, color, light, endLight);
        }
    }

    /** La main qui tient le tuyau (calcul de la ligne de canne à pêche), ou le bec à la bouche pendant l'aspiration. */
    private static Vec3 hand(Player player, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        // Vu depuis une autre caméra, son propre tuyau se dessine comme celui des autres.
        boolean own = player == mc.player && mc.getCameraEntity() == player && mc.options.getCameraType().isFirstPerson();
        double x = Mth.lerp(partialTick, player.xo, player.getX());
        double y = Mth.lerp(partialTick, player.yo, player.getY());
        double z = Mth.lerp(partialTick, player.zo, player.getZ());
        boolean drawing = player.isUsingItem() && player.getUseItem().is(HookahRegistry.HOSE.get());
        if (drawing && own) {
            Vec3 look = player.getViewVector(partialTick);
            return new Vec3(x, y + player.getEyeHeight(), z).add(look.scale(0.45D)).add(0.0D, -0.16D, 0.0D);
        }
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        if (drawing) {
            return mouthpiece(player, partialTick, new Vec3(x, y, z), side);
        }
        if (own) {
            double fov = 960.0D / mc.options.fov().get();
            Vec3 offset = mc.gameRenderer.getMainCamera().getNearPlane().getPointOnPlane(side * 0.525F, -0.45F).scale(fov);
            return new Vec3(x, y + player.getEyeHeight(), z).add(offset);
        }
        float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw);
        double cos = Mth.cos(yaw);
        double out = side * 0.36D;
        double crouch = player.isCrouching() ? -0.19D : 0.0D;
        return new Vec3(x - cos * out - sin * 0.42D, y + player.getEyeHeight() - 0.86D + crouch,
                z - sin * out + cos * 0.42D);
    }

    /** Le bas du bec porté à la bouche par le bras levé ({@link HookahMouth}), dans le monde. */
    private static Vec3 mouthpiece(Player player, float partialTick, Vec3 feet, int side) {
        if (player.getUsedItemHand() == InteractionHand.OFF_HAND) {
            side = -side;
        }
        float body = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float head = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        Vector3f end = HookahMouth.hoseEnd(player.getViewXRot(partialTick) * Mth.DEG_TO_RAD,
                Mth.wrapDegrees(head - body) * Mth.DEG_TO_RAD, side);
        double sin = Mth.sin(body * Mth.DEG_TO_RAD);
        double cos = Mth.cos(body * Mth.DEG_TO_RAD);
        // Le modèle du joueur est dessiné à 0,9375 : son cou est à 1,407 bloc des pieds.
        double pixel = 0.9375D / 16.0D;
        double right = -end.x() * pixel;
        double forward = -end.z() * pixel;
        double crouch = player.isCrouching() ? -0.19D : 0.0D;
        return new Vec3(feet.x - cos * right - sin * forward, feet.y + 1.407D - end.y() * pixel + crouch,
                feet.z - sin * right + cos * forward);
    }

    /** Deux passes croisées, comme une laisse, pour que le fil se voie sous tous les angles. */
    private static void ribbon(VertexConsumer out, Matrix4f matrix, Vec3 from, Vec3 to, int color, int startLight,
            int endLight) {
        float dx = (float) (to.x - from.x);
        float dz = (float) (to.z - from.z);
        float flat = Mth.sqrt(dx * dx + dz * dz);
        float sideX = flat < 1.0e-4F ? WIDTH : dz / flat * WIDTH;
        float sideZ = flat < 1.0e-4F ? 0.0F : dx / flat * WIDTH;
        double sag = 0.06D + 0.22D * Math.max(0.0D, 1.0D - from.distanceTo(to) / HookahHoses.REACH);
        for (int i = 0; i <= SEGMENTS; i++) {
            point(out, matrix, from, to, sag, i, color, startLight, endLight, sideX, sideZ, false);
        }
        for (int i = SEGMENTS; i >= 0; i--) {
            point(out, matrix, from, to, sag, i, color, startLight, endLight, sideX, sideZ, true);
        }
    }

    private static void point(VertexConsumer out, Matrix4f matrix, Vec3 from, Vec3 to, double sag, int i, int color,
            int startLight, int endLight, float sideX, float sideZ, boolean vertical) {
        float t = i / (float) SEGMENTS;
        float x = (float) Mth.lerp(t, from.x, to.x);
        // Le fil pend, sans passer sous le sol du bloc.
        float y = (float) Math.max(0.03D, Mth.lerp(t, from.y, to.y) - sag * 4.0D * t * (1.0D - t));
        float z = (float) Mth.lerp(t, from.z, to.z);
        int light = t < 0.5F ? startLight : endLight;
        float shade = i % 2 == 0 ? 1.0F : 0.78F;
        float r = (color >> 16 & 0xFF) / 255.0F * shade;
        float g = (color >> 8 & 0xFF) / 255.0F * shade;
        float b = (color & 0xFF) / 255.0F * shade;
        float lowY = vertical ? y - WIDTH : y - WIDTH * 0.5F;
        float highY = vertical ? y + WIDTH : y + WIDTH * 0.5F;
        float ox = vertical ? 0.0F : sideX;
        float oz = vertical ? 0.0F : sideZ;
        out.vertex(matrix, x - ox, lowY, z + oz).color(r, g, b, 1.0F).uv2(light).endVertex();
        out.vertex(matrix, x + ox, highY, z - oz).color(r, g, b, 1.0F).uv2(light).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(HookahBlockEntity hookah) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
