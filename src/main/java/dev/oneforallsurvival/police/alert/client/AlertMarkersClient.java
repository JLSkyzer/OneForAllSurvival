package dev.oneforallsurvival.police.alert.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.client.DownedMarkersClient;
import dev.oneforallsurvival.police.alert.AlertKind;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket.Marker;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4fc;

/**
 * Le repère des alertes, côté client (lot P5, tâche 1). Le client garde la dernière liste reçue ({@link
 * AlertMarkersPacket}) et ne montre que ça : une colonne de lumière dans le monde, d'une couleur par type (bleu : sifflet,
 * ambre : alarme, violet : urgence), et l'icône à l'écran ({@link AlertMarkersOverlay}). La liste est remplacée à chaque
 * envoi et efface seule ce qui n'arrive plus ({@link #STALE_TICKS}). La position à l'écran vient des matrices du dernier
 * rendu du monde, gardées par {@link DownedMarkersClient} (le repère du médecin).
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class AlertMarkersClient {

    /** Sans nouvelle liste depuis ce nombre de tics (3 s), les repères s'effacent : le serveur écrit au moins chaque seconde. */
    public static final int STALE_TICKS = 60;

    private static volatile List<Marker> markers = List.of();
    private static int clientTicks;
    private static int receivedAt;

    private AlertMarkersClient() {}

    /** Appelé à la réception d'une liste (fil du client). */
    public static void receive(AlertMarkersPacket packet) {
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

    /** Couleur (rouge, vert, bleu) de la colonne et de l'icône d'un type, entre 0 et 1. */
    static float[] color(AlertKind kind) {
        return switch (kind) {
            case WHISTLE -> new float[] {0.20f, 0.55f, 1.00f};
            case ALARM -> new float[] {1.00f, 0.72f, 0.10f};
            case EMERGENCY -> new float[] {0.72f, 0.32f, 0.95f};
        };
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
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        List<Marker> list = markers;
        if (list.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        PoseStack pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        float pulse = 0.85f + 0.15f * (float) Math.sin((clientTicks + event.getPartialTick()) * 0.2);
        for (Marker m : list) {
            float[] c = color(m.kind());
            pose.pushPose();
            pose.translate(m.x() - camera.x, m.y() - camera.y, m.z() - camera.z);
            Matrix4fc matrix = pose.last().pose();
            DownedMarkersClient.column(out, matrix, 0.10f, 0.85f * pulse, c[0], c[1], c[2]);
            DownedMarkersClient.column(out, matrix, 0.34f, 0.28f * pulse, c[0] * 0.9f, c[1] * 0.9f, c[2] * 0.9f);
            pose.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());
    }
}
