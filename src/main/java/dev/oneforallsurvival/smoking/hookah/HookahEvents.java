package dev.oneforallsurvival.smoking.hookah;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Ce qui garde le tuyau à sa place : il ne se jette pas, ne se pose nulle part et revient à la chicha. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class HookahEvents {

    private HookahEvents() {}

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            HookahHoses.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HookahHoses.clear();
    }

    /** Jeter le tuyau le rend : rien ne tombe au sol. */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (event.getEntity().getItem().is(HookahRegistry.HOSE.get())) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                HookahHoses.release(player);
            }
        }
    }

    /** Aucun chemin (mort, coffre vidé, commande) ne met un tuyau au sol. */
    @SubscribeEvent
    public static void onItemEntity(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof ItemEntity item
                && item.getItem().is(HookahRegistry.HOSE.get())) {
            event.setCanceled(true);
        }
    }

    /** Avant que le joueur ne lâche son inventaire. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            HookahHoses.release(player);
        }
    }

    /** Avant que le joueur ne soit enregistré. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            HookahHoses.release(player);
        }
    }

    /** Tuyau en main, les autres blocs ne s'ouvrent pas et ne prennent rien : le clic sert à aspirer. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.getMainHandItem().is(HookahRegistry.HOSE.get())
                && !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof HookahBlock)) {
            event.setUseBlock(Event.Result.DENY);
        }
    }

    /** Ni cadre, ni porte-armure, ni villageois ne prennent le tuyau. */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getItemStack().is(HookahRegistry.HOSE.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getItemStack().is(HookahRegistry.HOSE.get())) {
            event.setCanceled(true);
        }
    }
}
