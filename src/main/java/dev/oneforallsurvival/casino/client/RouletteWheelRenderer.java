package dev.oneforallsurvival.casino.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteBoardPacket;
import dev.oneforallsurvival.casino.roulette.RouletteCloth;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlockEntity;
import dev.oneforallsurvival.casino.roulette.RouletteWheel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/**
 * La roue et la bille d'une table de roulette, dans le monde (features 115 et 116). La table (bois, tapis, cuve et
 * déflecteurs) est le modèle fixe du bloc ; ici se dessinent les deux pièces qui bougent, chargées des modèles OBJ de
 * Blender : la roue, qui tourne et ralentit, et la bille, dans le sens contraire, qui descend et finit dans la case tirée.
 * Une fois la bille posée, le numéro s'affiche au-dessus de la roue jusqu'au paiement.
 */
public final class RouletteWheelRenderer implements BlockEntityRenderer<RouletteTableBlockEntity> {

    public static final ResourceLocation WHEEL = new ResourceLocation(OneForAllSurvival.MODID, "block/roulette_wheel");
    public static final ResourceLocation BALL = new ResourceLocation(OneForAllSurvival.MODID, "block/roulette_ball");

    /** Le tapis en 32 texels par pixel de bloc, hors de l'atlas des blocs (tools/casino/roulette_texture.py). */
    private static final ResourceLocation MAT = new ResourceLocation(OneForAllSurvival.MODID,
            "textures/gui/roulette_mat.png");
    /** Juste au-dessus du dessus de la table (14), en pixels de bloc : assez pour ne pas scintiller de loin. */
    private static final float MAT_Y = 14.03F;

    private final Font font;

    public RouletteWheelRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(RouletteTableBlockEntity entity) {
        return true;
    }

    /** La rotation (degrés, sens des aiguilles d'une montre vu d'en haut) du modèle pour ce côté, comme l'état du bloc. */
    static int degrees(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    @Override
    public void render(RouletteTableBlockEntity entity, float partialTick, PoseStack stack, MultiBufferSource buffers,
            int light, int overlay) {
        BlockState state = entity.getBlockState();
        if (!state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return;
        }
        int degrees = degrees(state.getValue(HorizontalDirectionalBlock.FACING));
        RouletteSpins.View view = RouletteSpins.view(entity.getBlockPos());
        double age = view == null ? 0D : view.age(partialTick);
        RouletteWheel.Pose pose = view == null ? null : view.spin().at(age);
        double wheel = pose == null ? RouletteWheel.IDLE_WHEEL : pose.wheel();

        mat(stack, buffers, degrees, light);

        stack.pushPose();
        stack.translate(0.5D, 0.0D, 0.5D);
        stack.mulPose(Axis.YP.rotationDegrees(-degrees));
        stack.translate(-0.5D, 0.0D, -0.5D);
        stack.translate(RouletteWheel.CENTER_X / 16.0D, 0.0D, RouletteWheel.CENTER_Z / 16.0D);

        stack.pushPose();
        stack.mulPose(Axis.YP.rotation((float) -wheel));
        draw(stack, buffers, WHEEL, light, overlay);
        stack.popPose();

        if (pose != null) {
            stack.pushPose();
            stack.translate(Math.sin(pose.ball()) * pose.radius() / 16.0D, pose.height() / 16.0D,
                    -Math.cos(pose.ball()) * pose.radius() / 16.0D);
            stack.mulPose(Axis.YP.rotation((float) -pose.ball()));
            draw(stack, buffers, BALL, light, overlay);
            stack.popPose();
        }
        stack.popPose();

        RouletteBoards.View board = RouletteBoards.view(entity.getBlockPos());
        if (board != null && !board.packet().chips().isEmpty()) {
            stakes(stack, buffers, degrees, board, light);
        }
        if (view != null && age >= view.packet().spinTicks()
                && age <= view.packet().spinTicks() + view.packet().holdTicks()) {
            label(stack, buffers, degrees, view.packet().winning(), light);
        }
    }

    /** Le dessus de la table (x de -16 à 32, z de 0 à 32) avec la texture fine, posé sur celui du modèle. */
    private void mat(PoseStack stack, MultiBufferSource buffers, int degrees, int light) {
        stack.pushPose();
        stack.translate(0.5D, 0.0D, 0.5D);
        stack.mulPose(Axis.YP.rotationDegrees(-degrees));
        stack.translate(-0.5D, 0.0D, -0.5D);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entitySolid(MAT));
        var last = stack.last();
        // Mêmes coins et mêmes UV que le modèle : u croît vers -x, v croît vers -z.
        float[][] corners = {{32F, 32F, 0F, 0F}, {32F, 0F, 0F, 1F}, {-16F, 0F, 1F, 1F}, {-16F, 32F, 1F, 0F}};
        for (float[] c : corners) {
            consumer.vertex(last.pose(), c[0] / 16F, MAT_Y / 16F, c[1] / 16F).color(255, 255, 255, 255).uv(c[2], c[3])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(last.normal(), 0F, 1F, 0F).endVertex();
        }
        stack.popPose();
    }

    /** Les jetons sur le tapis, à leur case, à la couleur de leur joueur, et le temps avant le lancer au-dessus. */
    private void stakes(PoseStack stack, MultiBufferSource buffers, int degrees, RouletteBoards.View board, int light) {
        stack.pushPose();
        stack.translate(0.5D, 0.0D, 0.5D);
        stack.mulPose(Axis.YP.rotationDegrees(-degrees));
        stack.translate(-0.5D, 0.0D, -0.5D);
        VertexConsumer chips = buffers.getBuffer(ChipRenderer.renderType());
        for (RouletteBoardPacket.Chip chip : board.packet().chips()) {
            RouletteBet.fromWire(chip.kind(), chip.p0(), chip.p1()).ifPresent(bet -> {
                double[] at = RouletteCloth.center(bet);
                double[] off = RouletteCloth.offset(bet, chip.color());
                // Au-delà de quatre joueurs, les piles se posent les unes sur les autres.
                float lift = Math.floorDiv(chip.color(), 4) * 1.25F;
                ChipRenderer.stack(stack, chips, (float) (at[0] + off[0]), 14.05F + lift, (float) (at[1] + off[1]), 0.52F,
                        chip.units(), chip.color(), light);
            });
        }
        stack.popPose();
        int remaining = board.remaining();
        if (remaining > 0) {
            double[] centre = aboveWheel(degrees);
            ChipRenderer.label(stack, buffers,
                    Component.translatable("gui.oneforallsurvival.casino.roulette.world_countdown", (remaining + 19) / 20),
                    centre[0], 1.75D, centre[1]);
        }
    }

    /** L'axe de la roue, en blocs depuis le coin du bloc principal, pour l'orientation de la table. */
    private static double[] aboveWheel(int degrees) {
        double dx = RouletteWheel.CENTER_X - 8.0D;
        double dz = RouletteWheel.CENTER_Z - 8.0D;
        for (int turn = 0; turn < degrees; turn += 90) {
            double x = -dz;
            dz = dx;
            dx = x;
        }
        return new double[] {(8.0D + dx) / 16.0D, (8.0D + dz) / 16.0D};
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ResourceLocation id, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        mc.getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()),
                null, model, 1.0F, 1.0F, 1.0F, light, overlay, ModelData.EMPTY, null);
    }

    /** Le numéro sorti, au-dessus de la roue, face au joueur, sur un fond de sa couleur. */
    private void label(PoseStack stack, MultiBufferSource buffers, int degrees, int number, int light) {
        String color = number == 0 ? "green" : RouletteBet.isRed(number) ? "red" : "black";
        Component text = Component.literal(number + " ")
                .append(Component.translatable("gui.oneforallsurvival.casino.roulette.color." + color));
        double[] centre = aboveWheel(degrees);
        int background = number == 0 ? 0xE0106030 : RouletteBet.isRed(number) ? 0xE0A01820 : 0xE0101014;
        stack.pushPose();
        stack.translate(centre[0], 1.75D, centre[1]);
        stack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        stack.scale(-0.025F, -0.025F, 0.025F);
        float x = -font.width(text) / 2.0F;
        font.drawInBatch(text, x, 0.0F, 0xFFFFFFFF, false, stack.last().pose(), buffers, Font.DisplayMode.NORMAL,
                background, 0xF000F0);
        stack.popPose();
    }
}
