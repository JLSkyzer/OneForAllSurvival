package dev.oneforallsurvival.casino.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Les cartes posées sur la table de blackjack, dans le monde : tout joueur proche les voit se distribuer, glisser du sabot et se
 * retourner, comme la bille de la roulette. Seules les cartes retournées sont envoyées par le serveur ; la carte cachée de la banque
 * est donc un dos pour tout le monde jusqu'à son retournement.
 *
 * <p>Repère de la table : {@code u} de 0 à 32 (pixels de bloc) de la gauche à la droite du joueur assis à sa place, {@code v} de 0
 * (bord du joueur) à 16 (côté de la banque). Le bloc principal est à droite du joueur qui pose, la collision à sa gauche.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BlackjackWorldRenderer {

    private static final double RANGE = 40.0D;
    /** Taille d'une carte sur la table, en pixels de bloc. */
    private static final float CARD_W = 3.4F;
    private static final float CARD_H = 4.8F;
    private static final float SEAT_U0 = 3.2F;
    private static final float SEAT_STEP = 6.4F;
    private static final float HAND_V0 = 8.0F;
    private static final float HAND_V1 = 3.0F;
    private static final float DEALER_V = 13.0F;
    private static final float SHOE_U = 29.0F;
    private static final float SHOE_V = 13.0F;

    private BlackjackWorldRenderer() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || BlackjackClient.views().isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(BlackjackClient.CARDS);
        VertexConsumer consumer = buffers.getBuffer(type);
        PoseStack stack = event.getPoseStack();
        float partial = event.getPartialTick();
        List<BlockPos> gone = new ArrayList<>();
        for (BlackjackClient.View view : BlackjackClient.views()) {
            BlockPos pos = view.packet().pos();
            BlockState state = mc.level.getBlockState(pos);
            if (!mc.level.isLoaded(pos)) {
                continue;
            }
            if (!state.is(CasinoRegistry.BLACKJACK_TABLE.get())) {
                gone.add(pos);
                continue;
            }
            if (pos.distToCenterSqr(cam.x, cam.y, cam.z) > RANGE * RANGE) {
                continue;
            }
            int light = LevelRenderer.getLightColor(mc.level, pos.above());
            stack.pushPose();
            stack.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            draw(stack, consumer, view, state.getValue(HorizontalDirectionalBlock.FACING), partial, light);
            stack.popPose();
        }
        buffers.endBatch(type);
        for (BlockPos pos : gone) {
            BlackjackClient.forget(pos);
        }
    }

    private static void draw(PoseStack stack, VertexConsumer consumer, BlackjackClient.View view, Direction facing, float partial,
            int light) {
        BlackjackStatePacket p = view.packet();
        List<BlackjackStatePacket.CardView> dealer = p.dealer();
        float dealerStep = dealer.size() <= 1 ? 0F : Math.min(3.0F, 14F / (dealer.size() - 1));
        float dealerU0 = 16F - (dealer.size() - 1) * dealerStep / 2F;
        for (int i = 0; i < dealer.size(); i++) {
            BlackjackStatePacket.CardView card = dealer.get(i);
            float age = view.ageOf(card, partial);
            float widthFactor = 1F;
            int shown = card.card();
            if (i == 1 && p.holeAge() >= 0) {
                float f = (p.holeAge() + view.elapsed(partial)) / BlackjackClient.FLIP_TICKS;
                if (f < 1F) {
                    shown = f < 0.5F ? -1 : card.card();
                    widthFactor = Math.max(0.05F, Math.abs(1F - 2F * f));
                }
            }
            card(stack, consumer, facing, shown, dealerU0 + i * dealerStep, DEALER_V, age, widthFactor, light);
        }
        for (BlackjackStatePacket.SeatView seat : p.seats()) {
            float baseU = SEAT_U0 + seat.index() * SEAT_STEP;
            for (int h = 0; h < seat.hands().size(); h++) {
                List<BlackjackStatePacket.CardView> cards = seat.hands().get(h).cards();
                float step = cards.size() <= 1 ? 0F : Math.min(1.0F, 2.6F / (cards.size() - 1));
                float v = seat.hands().size() > 1 && h == 1 ? HAND_V1 : HAND_V0;
                for (int i = 0; i < cards.size(); i++) {
                    float age = view.ageOf(cards.get(i), partial);
                    card(stack, consumer, facing, cards.get(i).card(), baseU + i * step, v + i * 0.15F, age, 1F, light);
                }
            }
        }
    }

    /** Un point de la table : (u, v) en pixels de bloc, rendu dans le repère du bloc principal. */
    private static float[] point(Direction facing, float u, float v) {
        return switch (facing) {
            case SOUTH -> new float[] {-16F + u, 16F - v};
            case EAST -> new float[] {16F - v, 32F - u};
            case WEST -> new float[] {v, -16F + u};
            default -> new float[] {32F - u, v};
        };
    }

    private static void card(PoseStack stack, VertexConsumer consumer, Direction facing, int card, float u, float v, float age,
            float widthFactor, int light) {
        if (age < 0F) {
            return;
        }
        float t = Math.min(1F, age / BlackjackClient.SLIDE_TICKS);
        t = 1F - (1F - t) * (1F - t);
        float cu = SHOE_U + (u - SHOE_U) * t;
        float cv = SHOE_V + (v - SHOE_V) * t;
        float lift = (1F - t) * 3F;
        float y = (float) (BlackjackTableBlock.TOP / 16.0D) + 0.004F + lift / 16F + (age < BlackjackClient.SLIDE_TICKS ? 0F : 0F);
        float hw = CARD_W * widthFactor / 2F;
        float hh = CARD_H / 2F;
        float[] a = point(facing, cu - hw, cv - hh);
        float[] b = point(facing, cu + hw, cv - hh);
        float[] c = point(facing, cu + hw, cv + hh);
        float[] d = point(facing, cu - hw, cv + hh);
        int col = card < 0 ? 0 : card % 13;
        int row = card < 0 ? 4 : card / 13;
        float u0 = (float) (col * BlackjackClient.CARD_W) / BlackjackClient.ATLAS_W;
        float u1 = (float) ((col + 1) * BlackjackClient.CARD_W) / BlackjackClient.ATLAS_W;
        float v0 = (float) (row * BlackjackClient.CARD_H) / BlackjackClient.ATLAS_H;
        float v1 = (float) ((row + 1) * BlackjackClient.CARD_H) / BlackjackClient.ATLAS_H;
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        vertex(consumer, m, n, a, y, u0, v1, light);
        vertex(consumer, m, n, d, y, u0, v0, light);
        vertex(consumer, m, n, c, y, u1, v0, light);
        vertex(consumer, m, n, b, y, u1, v1, light);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n, float[] xz, float y, float u, float v, int light) {
        consumer.vertex(m, xz[0] / 16F, y, xz[1] / 16F).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0F, 1F, 0F).endVertex();
    }
}
