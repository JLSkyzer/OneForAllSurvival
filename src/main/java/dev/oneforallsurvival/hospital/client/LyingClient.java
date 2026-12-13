package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.LyingRules;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.client.camera.CameraClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import java.lang.reflect.Field;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.client.event.ScreenEvent;
import dev.oneforallsurvival.phone.PhoneItem;
import net.minecraft.client.Minecraft;
import dev.oneforallsurvival.hospital.lying.LyingService;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Côté client, le joueur allongé (lot M5, tâche 3). Le client ne sait qu'une chose : l'effet {@code lying} que le
 * serveur lui a posé ({@link dev.oneforallsurvival.hospital.lying.LyingService} fait foi). D'après lui : pose couchée
 * forcée (le mouvement du joueur local est piloté par le client, la pose du serveur ne lui suffit pas, fait E4/F3 du
 * lot M2), marche et saut coupés (l'accroupi reste : c'est lui qui relève), clics refusés avant même de lancer
 * l'animation, sauf le téléphone du mod quand le joueur n'est pas anesthésié. Les autres joueurs, eux, voient la pose
 * que le serveur synchronise (un joueur distant n'a pas de calcul de pose propre : {@code RemotePlayer.updatePlayerPose}
 * est vide) ; le paquet {@link HospitalPackets.LyingMark} ne leur donne que le cap du corps, pour le dessiner couché
 * sur son bloc comme un lit le fait (sans lit, le jeu ne centre ni n'oriente le corps couché).
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class LyingClient {

    /** Vrai tant que la pose forcée en cours vient de nous (pour ne rendre que celle-là). */
    private static boolean posed;
    /** Les joueurs que le serveur dit allongés (autres joueurs, et soi-même), avec le cap de leur corps. */
    private static final Map<UUID, Float> MARKS = new HashMap<>();
    /** Les joueurs dont la pile de dessin a été décalée avant rendu (à rétablir après). */
    private static final Set<UUID> SHIFTED = new HashSet<>();
    /** La tête des joueurs couchés avant leur dessin, à rendre ensuite. */
    private static final Map<UUID, float[]> HEADS = new HashMap<>();
    /** Distance dont on recule le corps couché : le milieu du modèle (1,8 de haut, pivot aux pieds) revient sur le joueur. */
    private static final double CENTER_SHIFT = 0.9;
    /**
     * Sur le lit d'hôpital (lot M6), le joueur reste au-dessus du bloc (la collision d'Hospitals est un cube plein) mais
     * son corps se dessine sur le matelas : descendu jusqu'à lui, et glissé vers la tête du lit, qui dépasse d'une case.
     */
    private static final double BED_DROP = 0.35;
    private static final double BED_SHIFT = 0.45;
    /** {@code EntityRenderer.shadowRadius}, et la valeur d'origine des rendus dont l'ombre est coupée. */
    private static final Field SHADOW = ObfuscationReflectionHelper.findField(EntityRenderer.class, "f_114477_");
    private static final Map<EntityRenderer<?>, Float> SHADOWS = new HashMap<>();
    /** Cap (degrés) vers lequel pointe la tête d'un modèle couché dessiné sans lit (mesuré en jeu : l'ouest). */
    private static final float BASE_HEAD_YAW = 90f;

    private LyingClient() {}

    public static boolean isLying(LocalPlayer player) {
        return player != null && player.hasEffect(HospitalRegistry.LYING.get());
    }

    private static boolean anaesthetised(LocalPlayer player) {
        return player.hasEffect(HospitalRegistry.ANAESTHETISED.get());
    }

    /** Pose couchée tant que l'effet dure, rendue (pose libre) dès qu'il disparaît. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            posed = false;
            return;
        }
        if (anaesthetised(player)) {
            closeHands(player);
        }
        if (isLying(player)) {
            if (player.getForcedPose() != Pose.SLEEPING) {
                player.setForcedPose(Pose.SLEEPING);
            }
            posed = true;
        } else if (posed) {
            player.setForcedPose(null);
            posed = false;
        }
    }

    /**
     * Sous anesthésie : les touches d'inventaire, de jet et d'échange de mains sont avalées avant que le jeu ne les lise,
     * un écran déjà ouvert se referme (et le viseur de l'appareil photo avec la session du téléphone).
     */
    private static void closeHands(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        for (KeyMapping key : new KeyMapping[] {mc.options.keyInventory, mc.options.keyDrop, mc.options.keySwapOffhand}) {
            while (key.consumeClick()) {
                // avalée
            }
        }
        if (CameraClient.active()) {
            int session = CameraClient.session();
            CameraClient.exit(false);
            PhoneClient.sendClose(session);
        }
        if (mc.screen != null && hides(mc.screen)) {
            if (mc.screen instanceof AbstractContainerScreen<?>) {
                player.closeContainer();
            } else {
                mc.setScreen(null);
            }
        }
    }

    private static boolean hides(Screen screen) {
        return LyingRules.hidesScreen(true, screen instanceof AbstractContainerScreen<?>, screen.getClass().getName());
    }

    /** Sous anesthésie, ni l'inventaire ni un conteneur ne s'ouvre. */
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && anaesthetised(player) && event.getNewScreen() != null && hides(event.getNewScreen())) {
            event.setCanceled(true);
        }
    }

    /** Le serveur dit qu'un joueur s'allonge ou se relève (paquet {@link HospitalPackets.LyingMark}). */
    public static void receive(HospitalPackets.LyingMark mark) {
        if (mark.lying()) {
            MARKS.put(mark.player(), mark.yaw());
        } else {
            MARKS.remove(mark.player());
        }
    }

    /**
     * Dessine un joueur couché sur son bloc : le jeu, sans lit, couche le corps toujours du même côté ({@code
     * getBedOrientation} vaut {@code up} et fige le cap). On tourne donc la pile de dessin pour mettre la tête du côté
     * opposé au cap du serveur, et on recule le corps de la moitié de sa longueur pour qu'il soit centré sur le bloc.
     * Rétabli après le dessin.
     */
    @SubscribeEvent
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        Float yaw = MARKS.get(player.getUUID());
        boolean lying = yaw != null && player.getPose() == Pose.SLEEPING;
        boolean bed = lying && isOnBed(player);
        // Sur le lit d'hôpital, l'ombre ronde se poserait sur le dessus du bloc, au-dessus du corps : elle est coupée.
        shadow(event.getRenderer(), bed);
        if (!lying) {
            return;
        }
        float headYaw = yaw + 180f;
        double radians = Math.toRadians(headYaw);
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        double back = CENTER_SHIFT - (bed ? BED_SHIFT : 0.0);
        stack.translate(Math.sin(radians) * back, bed ? -BED_DROP : 0.0, -Math.cos(radians) * back);
        stack.mulPose(Axis.YP.rotationDegrees(BASE_HEAD_YAW - headYaw));
        SHIFTED.add(player.getUUID());
        // Un corps couché ne tourne pas la tête avec la vue de son joueur (endormi, sa souris bouge encore).
        HEADS.put(player.getUUID(), new float[] {player.yHeadRot, player.yHeadRotO, player.getXRot(), player.xRotO});
        player.yHeadRot = player.yBodyRot;
        player.yHeadRotO = player.yBodyRotO;
        player.setXRot(0f);
        player.xRotO = 0f;
    }

    /**
     * L'ombre du joueur dessiné : le rendu la lit après le corps, on la règle donc avant chaque dessin, et on rend la
     * valeur d'origine au premier joueur qui n'est pas sur un lit (les joueurs d'une même silhouette partagent le rendu).
     */
    private static void shadow(EntityRenderer<?> renderer, boolean hidden) {
        try {
            if (hidden) {
                SHADOWS.putIfAbsent(renderer, SHADOW.getFloat(renderer));
                SHADOW.setFloat(renderer, 0f);
            } else {
                Float before = SHADOWS.remove(renderer);
                if (before != null) {
                    SHADOW.setFloat(renderer, before);
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * La vue à la première personne d'un patient alité part de l'oreiller, là où son corps est dessiné ({@code
     * mixin.client.CameraLyingMixin}). Elle s'arrête devant ce qui masque : un mur à la tête du lit n'est pas traversé.
     */
    public static Vec3 pillowEye(Entity viewer, Vec3 eye) {
        if (!(viewer instanceof LocalPlayer player) || !isLying(player) || !isOnBed(player)) {
            return eye;
        }
        Float yaw = MARKS.get(player.getUUID());
        if (yaw == null) {
            return eye;
        }
        double[] offset = LyingRules.pillowOffset(yaw);
        Vec3 wanted = eye.add(offset[0], offset[1], offset[2]);
        BlockHitResult hit = player.level().clip(new ClipContext(eye, wanted, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return wanted;
        }
        return hit.getLocation().subtract(wanted.subtract(eye).normalize().scale(0.1));
    }

    /** Le bloc sous un joueur couché est-il un lit d'hôpital ? Le client connaît les stations par leur liste. */
    public static boolean isOnBed(Player player) {
        return StationCatalog.kindOf(player.level().getBlockState(bedOf(player))).orElse(null) == StationKind.BED;
    }

    /** Le bloc qui porte un joueur couché (il est posé sur son dessus). */
    public static BlockPos bedOf(Player player) {
        return BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
    }

    /** Les lits occupés que ce client voit (le sien compris), pour les voyants des moniteurs. */
    public static List<BlockPos> occupiedBeds(Level level) {
        List<BlockPos> beds = new ArrayList<>();
        LocalPlayer self = Minecraft.getInstance().player;
        for (Player player : level.players()) {
            boolean lying = player == self ? isLying(self) : MARKS.containsKey(player.getUUID());
            if (lying && isOnBed(player)) {
                beds.add(bedOf(player));
            }
        }
        return beds;
    }

    /**
     * Le nom se dessine après le corps mais avant {@code Post} : la pile est rendue ici, sinon l'étiquette tourne avec
     * le corps couché (grande bannière de travers).
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (SHIFTED.remove(event.getEntity().getUUID())) {
            event.getPoseStack().popPose();
        }
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        if (SHIFTED.remove(event.getEntity().getUUID())) {
            event.getPoseStack().popPose();
        }
        float[] head = HEADS.remove(event.getEntity().getUUID());
        if (head != null) {
            Player player = event.getEntity();
            player.yHeadRot = head[0];
            player.yHeadRotO = head[1];
            player.setXRot(head[2]);
            player.xRotO = head[3];
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        posed = false;
        MARKS.clear();
        SHIFTED.clear();
        HEADS.clear();
    }

    /** Ni marche ni saut : la décision du joueur est coupée avant qu'elle ne serve ; l'accroupi passe. */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && isLying(player)) {
            var input = event.getInput();
            input.jumping = false;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.forwardImpulse = 0f;
            input.leftImpulse = 0f;
        }
    }

    /**
     * Un clic (casser, poser, utiliser, choisir un bloc) ne lance rien ni n'anime la main, sauf le téléphone, la
     * nourriture, la boisson et les médicaments en main : le serveur décide (au lit oui, sur la table non).
     */
    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!isLying(player)) {
            return;
        }
        ItemStack held = player.getItemInHand(event.getHand());
        if (event.isUseItem() && (held.getItem() instanceof PhoneItem || LyingService.consumable(held))
                && !anaesthetised(player)) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** Un coup qu'on garde enfoncé sur un bloc : pas d'attaque, pas de progression de minage. */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof LocalPlayer player && isLying(player)) {
            event.setCanceled(true);
        }
    }
}
