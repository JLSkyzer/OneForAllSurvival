package dev.oneforallsurvival.casino.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Les piles de jetons posées sur les tables de casino, dans le monde. Une pile a la couleur de son joueur ; sa hauteur
 * suit la mise (1 à 5 jetons dessinés). La planche {@code casino_chip.png} (tools/casino/jetons.py) est en niveaux de gris :
 * le dessus à gauche, la tranche à droite, teintés ici.
 */
public final class ChipRenderer {

    public static final ResourceLocation TEXTURE = new ResourceLocation(OneForAllSurvival.MODID,
            "textures/gui/casino_chip.png");
    /** Une couleur par joueur, lisibles sur le vert, le rouge et le noir du tapis. */
    private static final int[] COLORS = {0xFFD21F, 0x29C4FF, 0xFF4FD8, 0xF4F4F4, 0xFF8A1E, 0x74F23C, 0xA98BFF, 0x35F0C0};
    private static final float LAYER = 0.24F;
    private static final int SIDES = 12;

    private ChipRenderer() {}

    public static int color(int index) {
        return COLORS[Math.floorMod(index, COLORS.length)];
    }

    /** Le nombre de jetons dessinés pour une mise. */
    public static int layers(long units) {
        return units >= 500L ? 5 : units >= 100L ? 4 : units >= 25L ? 3 : units >= 5L ? 2 : 1;
    }

    public static RenderType renderType() {
        return RenderType.entityCutoutNoCull(TEXTURE);
    }

    /** Une pile centrée en (x, z), posée à la hauteur y ; tout en pixels de bloc dans le repère de la pile de poses. */
    public static void stack(PoseStack pose, VertexConsumer consumer, float x, float y, float z, float radius, long units,
            int colorIndex, int light) {
        int rgb = color(colorIndex);
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int layers = layers(units);
        for (int layer = 0; layer < layers; layer++) {
            float low = y + layer * LAYER;
            float high = low + LAYER;
            for (int i = 0; i < SIDES; i++) {
                double a0 = Math.PI * 2 * i / SIDES;
                double a1 = Math.PI * 2 * (i + 1) / SIDES;
                float x0 = x + (float) Math.cos(a0) * radius;
                float z0 = z + (float) Math.sin(a0) * radius;
                float x1 = x + (float) Math.cos(a1) * radius;
                float z1 = z + (float) Math.sin(a1) * radius;
                float u0 = 0.5F + 0.5F * i / SIDES;
                float u1 = 0.5F + 0.5F * (i + 1) / SIDES;
                float nx = (float) Math.cos((a0 + a1) / 2);
                float nz = (float) Math.sin((a0 + a1) / 2);
                vertex(consumer, m, n, x0, low, z0, u0, 1F, rgb, light, nx, 0F, nz);
                vertex(consumer, m, n, x1, low, z1, u1, 1F, rgb, light, nx, 0F, nz);
                vertex(consumer, m, n, x1, high, z1, u1, 0F, rgb, light, nx, 0F, nz);
                vertex(consumer, m, n, x0, high, z0, u0, 0F, rgb, light, nx, 0F, nz);
            }
        }
        float top = y + layers * LAYER;
        vertex(consumer, m, n, x - radius, top, z - radius, 0F, 0F, rgb, light, 0F, 1F, 0F);
        vertex(consumer, m, n, x - radius, top, z + radius, 0F, 1F, rgb, light, 0F, 1F, 0F);
        vertex(consumer, m, n, x + radius, top, z + radius, 0.5F, 1F, rgb, light, 0F, 1F, 0F);
        vertex(consumer, m, n, x + radius, top, z - radius, 0.5F, 0F, rgb, light, 0F, 1F, 0F);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v,
            int rgb, int light, float nx, float ny, float nz) {
        consumer.vertex(m, x / 16F, y / 16F, z / 16F).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** Une ligne de texte face au joueur, sur fond sombre, centrée en (x, y, z), en blocs dans la pile de poses. */
    public static void label(PoseStack pose, MultiBufferSource buffers, Component text, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.0125F, -0.0125F, 0.0125F); // moitié d'un nom de joueur : de près, plus grand, il cachait la table
        font.drawInBatch(text, -font.width(text) / 2.0F, 0.0F, 0xFFFFFFFF, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0xC0101014, 0xF000F0);
        pose.popPose();
    }
}
