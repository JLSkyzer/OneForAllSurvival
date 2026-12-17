package dev.oneforallsurvival.casino.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.dice.DiceRules;
import dev.oneforallsurvival.casino.dice.DiceStatePacket;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Les dés posés sur la table de dés, dans le monde : de vrais cubes qui roulent depuis le bord de chaque joueur, rebondissent et
 * s'immobilisent sur les faces tirées par le serveur. Le serveur envoie les faces d'emblée et l'âge du lancer : tout se déduit de
 * cet âge (le mouvement ralentit, l'orientation finale est exacte dès que l'âge atteint {@link DiceRules#ROLL_TICKS}), donc un
 * joueur qui arrive en plein roulé voit les dés au bon moment de leur course, et deux joueurs voient la même chose.
 *
 * <p>Repère de la table : {@code u} de 0 à 32 (pixels de bloc) de la gauche à la droite du joueur assis à sa place, {@code v} de 0
 * (bord du joueur) à 16 (côté opposé), comme la table de blackjack.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DiceWorldRenderer {

    private static final double RANGE = 30.0D;
    /** Arête d'un dé sur la table, en pixels de bloc. */
    private static final float SIZE = 3.0F;
    /** Place de repos (u) du premier dé de chaque joueur ; le second est à {@link #DIE_GAP}. */
    private static final float[] SEAT_U = {6.0F, 20.0F};
    private static final float DIE_GAP = 4.5F;
    private static final float REST_V = 8.0F;
    /** Le pot, au milieu de la table et un peu vers le fond (cercles peints par tools/casino/tables.py). */
    private static final float[] POT_U = {14.0F, 18.0F};
    private static final float POT_V = 11.2F;
    /** Le départ du lancer, assez loin du bourrelet du joueur pour que le dé ne le traverse pas. */
    private static final float START_V = 3.2F;
    /** Hauteur maximale du rebond, en pixels de bloc. */
    private static final float BOUNCE = 4.0F;

    private DiceWorldRenderer() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || DiceClient.views().isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(DiceClient.FACES);
        VertexConsumer consumer = buffers.getBuffer(type);
        PoseStack stack = event.getPoseStack();
        float partial = event.getPartialTick();
        List<BlockPos> gone = new ArrayList<>();
        for (DiceClient.View view : DiceClient.views()) {
            BlockPos pos = view.packet().pos();
            if (!mc.level.isLoaded(pos)) {
                continue;
            }
            BlockState state = mc.level.getBlockState(pos);
            if (!state.is(CasinoRegistry.DICE_TABLE.get())) {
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
        // Les mises des deux places, au milieu de la table.
        VertexConsumer chips = buffers.getBuffer(ChipRenderer.renderType());
        for (DiceClient.View view : DiceClient.views()) {
            BlockPos pos = view.packet().pos();
            if (!mc.level.isLoaded(pos) || pos.distToCenterSqr(cam.x, cam.y, cam.z) > RANGE * RANGE) {
                continue;
            }
            BlockState state = mc.level.getBlockState(pos);
            if (!state.is(CasinoRegistry.DICE_TABLE.get())) {
                continue;
            }
            int light = LevelRenderer.getLightColor(mc.level, pos.above());
            stack.pushPose();
            stack.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            for (DiceStatePacket.SeatView seat : view.packet().seats()) {
                if (seat.index() >= 0 && seat.index() < POT_U.length && seat.staked() > 0L) {
                    float[] xz = point(state.getValue(HorizontalDirectionalBlock.FACING), POT_U[seat.index()], POT_V);
                    ChipRenderer.stack(stack, chips, xz[0], (float) DiceTableBlock.TOP + 0.12F, xz[1], 1.1F, seat.staked(),
                            seat.index(), light);
                }
            }
            stack.popPose();
        }
        buffers.endBatch(ChipRenderer.renderType());
        for (BlockPos pos : gone) {
            DiceClient.forget(pos);
        }
    }

    private static void draw(PoseStack stack, VertexConsumer consumer, DiceClient.View view, Direction facing, float partial,
            int light) {
        for (DiceStatePacket.SeatView seat : view.packet().seats()) {
            float age = view.ageOf(seat, partial);
            if (age < 0F || seat.index() < 0 || seat.index() >= SEAT_U.length) {
                continue;
            }
            for (int d = 0; d < 2; d++) {
                die(stack, consumer, facing, d == 0 ? seat.first() : seat.second(), seat.index(), d, age, light);
            }
        }
    }

    /** Un point de la table : (u, v) en pixels de bloc, rendu dans le repère du bloc principal. */
    static float[] point(Direction facing, float u, float v) {
        return switch (facing) {
            case SOUTH -> new float[] {-16F + u, 16F - v};
            case EAST -> new float[] {16F - v, 32F - u};
            case WEST -> new float[] {v, -16F + u};
            default -> new float[] {32F - u, v};
        };
    }

    /** La rotation qui amène la face {@code face} (de 1 à 6) sur le dessus du cube (dé « neuf » : 1 dessus, 2 nord, 3 est). */
    static Quaternionf orientation(int face) {
        Quaternionf q = new Quaternionf();
        switch (face) {
            case 2 -> q.rotateX((float) (Math.PI / 2));
            case 5 -> q.rotateX((float) (-Math.PI / 2));
            case 3 -> q.rotateZ((float) (Math.PI / 2));
            case 4 -> q.rotateZ((float) (-Math.PI / 2));
            case 6 -> q.rotateX((float) Math.PI);
            default -> { }
        }
        return q;
    }

    private static void die(PoseStack stack, VertexConsumer consumer, Direction facing, int face, int seat, int die, float age,
            int light) {
        float t = Math.min(1F, age / DiceRules.ROLL_TICKS);
        float slow = 1F - (1F - t) * (1F - t);
        float restU = SEAT_U[seat] + die * DIE_GAP;
        float restV = REST_V + (die == 0 ? -0.8F : 0.8F);
        float u = restU - (1F - slow) * 3F * (die == 0 ? 1F : -1F);
        float v = START_V + (restV - START_V) * slow;
        float bounce = (float) Math.abs(Math.sin(t * Math.PI * 3.0)) * (1F - t) * (1F - t) * BOUNCE;
        float[] xz = point(facing, u, v);
        float seed = face * 31F + seat * 7F + die * 13F;
        Vector3f axis = new Vector3f((float) Math.sin(seed), (float) Math.cos(seed * 1.3F), (float) Math.sin(seed * 0.7F) + 0.4F)
                .normalize();
        float spin = (1F - t) * (1F - t) * (float) (Math.PI * 2.0) * 3F;
        Quaternionf turn = new Quaternionf();
        if (spin > 0F) {
            turn.rotateAxis(spin, axis);
        }
        // Orientation de repos : le dessus montre la face tirée, tournée d'un petit angle propre au dé.
        turn.rotateY((float) Math.toRadians((seed * 37F) % 50F - 25F)).mul(orientation(face));
        // Le dé, penché en roulant, repose sur son coin le plus bas : il ne s'enfonce pas dans le feutre.
        float y = (float) (DiceTableBlock.TOP / 16.0D) + (support(turn, SIZE / 2F) + bounce) / 16F;
        stack.pushPose();
        stack.translate(xz[0] / 16F, y, xz[1] / 16F);
        stack.mulPose(turn);
        cube(stack, consumer, SIZE / 32F, light);
        stack.popPose();
    }

    /** La demi-hauteur d'un cube de demi-arête {@code half} une fois tourné : la distance de son centre à son point le plus bas. */
    static float support(Quaternionf turn, float half) {
        Matrix3f m = turn.get(new Matrix3f());
        return half * (Math.abs(m.m01) + Math.abs(m.m11) + Math.abs(m.m21));
    }

    /** Le cube centré sur l'origine, demi-arête {@code h} (en blocs) : 1 dessus, 6 dessous, 2 nord, 5 sud, 3 est, 4 ouest. */
    private static void cube(PoseStack stack, VertexConsumer consumer, float h, int light) {
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        quad(consumer, m, n, light, 1, 0F, 1F, 0F, -h, h, -h, h, h, -h, h, h, h, -h, h, h);
        quad(consumer, m, n, light, 6, 0F, -1F, 0F, -h, -h, h, h, -h, h, h, -h, -h, -h, -h, -h);
        quad(consumer, m, n, light, 2, 0F, 0F, -1F, h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h);
        quad(consumer, m, n, light, 5, 0F, 0F, 1F, -h, -h, h, h, -h, h, h, h, h, -h, h, h);
        quad(consumer, m, n, light, 3, 1F, 0F, 0F, h, -h, h, h, -h, -h, h, h, -h, h, h, h);
        quad(consumer, m, n, light, 4, -1F, 0F, 0F, -h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h);
    }

    private static void quad(VertexConsumer consumer, Matrix4f m, Matrix3f n, int light, int slot, float nx, float ny, float nz,
            float... p) {
        float u0 = (slot - 1) / 6F;
        float u1 = slot / 6F;
        float[][] uv = {{u0, 1F}, {u1, 1F}, {u1, 0F}, {u0, 0F}};
        for (int i = 0; i < 4; i++) {
            consumer.vertex(m, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(255, 255, 255, 255).uv(uv[i][0], uv[i][1])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        }
    }
}
