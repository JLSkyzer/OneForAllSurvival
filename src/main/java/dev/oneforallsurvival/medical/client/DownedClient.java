package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.phone.PhoneItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Côté client, le joueur à terre (lot M2, tâche 3). Le client ne sait qu'une chose : l'effet {@code downed} que le
 * serveur lui a posé ({@link dev.oneforallsurvival.medical.DownedService} fait foi). D'après lui : pose couchée forcée
 * (le mouvement du joueur local est piloté par le client, la pose du serveur ne lui suffit pas, fait E4/F3), saut et
 * accroupi coupés, clics refusés avant même de lancer l'animation (le serveur les refuse aussi), sauf le téléphone du mod
 * (Q4). Le sprint est coupé par {@link WoundedClient}, entre la décision du jeu et le déplacement.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class DownedClient {

    /** Vrai tant que la pose forcée en cours vient de nous (pour ne rendre que celle-là). */
    private static boolean posed;

    private DownedClient() {}

    /** Le joueur du client est-il à terre, d'après l'effet reçu du serveur. */
    public static boolean isDowned(LocalPlayer player) {
        return player != null && player.hasEffect(MedicalRegistry.DOWNED.get());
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
        if (isDowned(player)) {
            if (player.getForcedPose() != Pose.SWIMMING) {
                player.setForcedPose(Pose.SWIMMING);
            }
            posed = true;
        } else if (posed) {
            player.setForcedPose(null);
            posed = false;
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        posed = false;
    }

    /** Ni saut ni accroupi : la décision du joueur est coupée avant qu'elle ne serve. */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && isDowned(player)) {
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        }
    }

    /** Un clic (casser, poser, utiliser, choisir un bloc) ne lance rien ni n'anime la main, sauf le téléphone en main. */
    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!isDowned(player)) {
            return;
        }
        if (event.isUseItem() && player.getItemInHand(event.getHand()).getItem() instanceof PhoneItem) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** Un coup qu'on garde enfoncé sur un bloc : pas d'attaque, pas de progression de minage. */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof LocalPlayer player && isDowned(player)) {
            event.setCanceled(true);
        }
    }
}
