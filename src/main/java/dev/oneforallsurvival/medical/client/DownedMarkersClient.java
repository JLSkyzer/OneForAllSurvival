package dev.oneforallsurvival.medical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.DownedMarkersPacket;
import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/**
 * Le repère des médecins, côté client (lot M2, tâche 4). Le client garde la dernière liste reçue ({@link
 * DownedMarkersPacket}) et ne montre que ça : une colonne de lumière rouge dans le monde, posée sur chaque joueur à terre
 * (rendue au dernier étage du monde translucide : cachée par les blocs, comme tout ce qui est derrière un mur ; voir
 * {@link #onRenderLevel}), et l'icône à l'écran ({@link DownedMarkersOverlay}). La liste est remplacée à chaque envoi et
 * efface seule ce qui n'arrive plus ({@link #STALE_TICKS}) : le serveur envoie sur-le-champ chaque changement et à chaque
 * seconde sinon ; un médecin qui perd son rôle ne reçoit plus rien et voit tout s'effacer.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class DownedMarkersClient {

    /** Sans nouvelle liste depuis ce nombre de tics (3 s), les repères s'effacent : le serveur écrit au moins chaque seconde. */
    public static final int STALE_TICKS = 60;

    /** Hauteur de la colonne de lumière, en blocs, et part de cette hauteur où elle s'éteint. */
    static final float COLUMN_HEIGHT = 96f;
    /** Demi-largeurs de la colonne : le halo, puis le cœur plus clair. */
    static final float HALO = 0.34f;
    static final float CORE = 0.10f;

    private static volatile List<Marker> markers = List.of();
    private static int clientTicks;
    private static int receivedAt;

    /** Matrices du dernier rendu du monde (vue puis projection) et position de la caméra : servent à placer l'icône. */
    private static Matrix4f view;
    private static Matrix4f projection;
    private static Vec3 camera = Vec3.ZERO;

    private DownedMarkersClient() {}

    /** Appelé à la réception d'une liste (fil du client). */
    public static void receive(DownedMarkersPacket packet) {
        markers = packet.markers();
        receivedAt = clientTicks;
    }

    public static List<Marker> markers() {
        return markers;
    }

    /** Pour les essais : remplace la liste comme le ferait un paquet. */
    public static void set(List<Marker> list) {
        markers = List.copyOf(list);
        receivedAt = clientTicks;
    }

    public static void clear() {
        markers = List.of();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        clientTicks++;
        if (!markers.isEmpty() && clientTicks - receivedAt > STALE_TICKS) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        view = null;
        projection = null;
    }

    // --- Le monde --------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        camera = event.getCamera().getPosition();
        view = new Matrix4f(event.getPoseStack().last().pose());
        projection = new Matrix4f(event.getProjectionMatrix());
        List<Marker> list = markers;
        if (list.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        PoseStack pose = event.getPoseStack();
        float pulse = 0.85f + 0.15f * (float) Math.sin((clientTicks + event.getPartialTick()) * 0.2);
        for (Marker m : list) {
            pose.pushPose();
            pose.translate(m.x() - camera.x, m.y() - camera.y, m.z() - camera.z);
            Matrix4fc matrix = pose.last().pose();
            // Le cœur d'abord : le halo, dessiné ensuite, se mélange par-dessus (mélange normal : le rouge reste rouge sur le ciel).
            column(out, matrix, CORE, 0.85f * pulse, 0.92f, 0.04f, 0.04f);
            column(out, matrix, HALO, 0.28f * pulse, 0.95f, 0.10f, 0.08f);
            pose.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    /**
     * Un prisme carré de demi-largeur {@code half}, du sol à {@link #COLUMN_HEIGHT} : opaque en bas ({@code alpha}),
     * transparent en haut. Les deux faces de chaque côté (le rendu élimine les faces de dos).
     */
    public static void column(VertexConsumer out, Matrix4fc m, float half, float alpha, float r, float g, float b) {
        float y0 = -0.5f;
        float y1 = COLUMN_HEIGHT;
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i];
            float[] c = corners[(i + 1) % 4];
            side(out, m, a[0], a[1], c[0], c[1], y0, y1, alpha, r, g, b);
            side(out, m, c[0], c[1], a[0], a[1], y0, y1, alpha, r, g, b);
        }
    }

    private static void side(VertexConsumer out, Matrix4fc m, float x0, float z0, float x1, float z1, float y0,
            float y1, float alpha, float r, float g, float b) {
        vertex(out, m, x0, y0, z0, r, g, b, alpha);
        vertex(out, m, x1, y0, z1, r, g, b, alpha);
        vertex(out, m, x1, y1, z1, r, g, b, 0f);
        vertex(out, m, x0, y1, z0, r, g, b, 0f);
    }

    private static void vertex(VertexConsumer out, Matrix4fc m, float x, float y, float z, float r, float g, float b,
            float a) {
        Vector4f v = new Vector4f(x, y, z, 1f).mul(m);
        out.vertex(v.x(), v.y(), v.z()).color(r, g, b, a).endVertex();
    }

    // --- L'écran ---------------------------------------------------------------------------------------------------

    /**
     * Où tombe ce point du monde à l'écran, d'après les matrices du dernier rendu : coordonnées de découpage (x, y,
     * profondeur), ou {@code null} si le monde n'a pas encore été rendu.
     */
    @Nullable
    public static Vector4f clip(double x, double y, double z) {
        if (view == null || projection == null) {
            return null;
        }
        Vector4f v = new Vector4f((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z), 1f);
        v.mul(view);
        v.mul(projection);
        return v;
    }
}
