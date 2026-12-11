package dev.oneforallsurvival.police.cell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Ce qu'un détenu ne peut pas faire pour sortir seul : casser une paroi de <b>sa</b> cellule, la souffler, partir à la
 * perle ou au chorus, monter sur un véhicule, poser un piston, mettre le feu ou verser de la lave. La protection ne vaut
 * que contre lui : un complice, un détenu d'ailleurs ou un citoyen enfermé là cassent comme partout.
 */
public final class CellProtection {

    private static final String MESSAGE = "message.oneforallsurvival.cell.";

    private CellProtection() {}

    /** Vrai si {@code pos} est la porte ou une paroi (voisine d'une case de la cellule, hors cellule). */
    static boolean isWall(Detention detention, BlockPos pos) {
        if (pos.equals(detention.door()) || pos.equals(detention.door().above())) {
            return true;
        }
        if (detention.inside().contains(pos)) {
            return false;
        }
        for (Direction side : Direction.values()) {
            if (detention.inside().contains(pos.relative(side))) {
                return true;
            }
        }
        return false;
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        Detention detention = Detention.read(player).orElse(null);
        if (detention != null && player.level().dimension().equals(detention.dimension())
                && isWall(detention, event.getPos())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable(MESSAGE + "wall"), true);
        }
    }

    /** Sa propre charge, ou une charge sans auteur née dans la cellule : les parois tiennent. */
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Explosion explosion = event.getExplosion();
        Entity author = explosion.getIndirectSourceEntity();
        BlockPos center = BlockPos.containing(explosion.getPosition());
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            Detention detention = Detention.read(player).orElse(null);
            if (detention == null || !level.dimension().equals(detention.dimension())) {
                continue;
            }
            boolean his = author == null ? detention.inside().contains(center)
                    : author.getUUID().equals(player.getUUID());
            if (his) {
                event.getAffectedBlocks().removeIf(pos -> isWall(detention, pos));
            }
        }
    }

    public static void onEnderPearl(EntityTeleportEvent.EnderPearl event) {
        refuseTeleport(event, event.getEntity());
    }

    public static void onChorusFruit(EntityTeleportEvent.ChorusFruit event) {
        refuseTeleport(event, event.getEntity());
    }

    private static void refuseTeleport(EntityTeleportEvent event, Entity entity) {
        if (entity instanceof Player player && Detention.isJailed(player)) {
            event.setCanceled(true);
        }
    }

    /** Un bateau ou un wagonnet collé à la paroi dépose son passager de l'autre côté. */
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof Player player && Detention.isJailed(player)) {
            event.setCanceled(true);
        }
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && Detention.isJailed(player)
                && event.getPlacedBlock().getBlock() instanceof PistonBaseBlock) {
            event.setCanceled(true);
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (burns(event.getEntity(), event.getItemStack())) {
            event.setUseItem(Event.Result.DENY);
        }
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (burns(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
        }
    }

    /** Le feu et la lave rongent une paroi de bois : un détenu ne les emploie pas. */
    private static boolean burns(Player player, ItemStack held) {
        return Detention.isJailed(player) && (held.getItem() instanceof FlintAndSteelItem
                || held.getItem() instanceof FireChargeItem || held.is(Items.LAVA_BUCKET));
    }
}
