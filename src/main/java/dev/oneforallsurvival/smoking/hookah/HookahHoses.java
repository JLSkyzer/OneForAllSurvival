package dev.oneforallsurvival.smoking.hookah;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Qui tient quel tuyau (feature 126). Le serveur décide seul : un tuyau n'existe que dans la main principale de celui qui
 * fume, et revient à sa chicha dès que ce n'est plus vrai (rangé, jeté, échangé), qu'il s'éloigne à plus de 4 blocs, qu'un
 * autre écran s'ouvre, à la mort, à la déconnexion ou à la casse du bloc. Tout tuyau qui ne correspond à aucune prise en
 * cours est effacé : il ne peut ni se dupliquer ni rester.
 */
public final class HookahHoses {

    public static final double REACH = 4.0D;

    private record Session(ResourceKey<Level> dimension, BlockPos pos, int outlet, UUID token) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private HookahHoses() {}

    /** Donne au joueur, main vide, le tuyau libre le plus proche de lui. */
    static boolean take(ServerPlayer player, HookahBlockEntity hookah) {
        release(player);
        if (!player.getMainHandItem().isEmpty()) {
            return false;
        }
        int outlet = freeOutlet(player, hookah);
        if (outlet < 0) {
            HookahUse.say(player, hookah.hoses() == 1 ? "taken" : "all_taken");
            return false;
        }
        Session session = new Session(player.level().dimension(), hookah.getBlockPos().immutable(), outlet,
                UUID.randomUUID());
        SESSIONS.put(player.getUUID(), session);
        player.setItemInHand(InteractionHand.MAIN_HAND, HookahHoseItem.create(session.token(), hookah.color()));
        hookah.setHolder(outlet, player.getUUID());
        player.level().playSound(null, hookah.getBlockPos(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
        if (hookah.charge().lit()) {
            HookahUse.say(player, "puffs", hookah.charge().puffs());
        } else {
            HookahUse.say(player, "cold");
        }
        return true;
    }

    private static int freeOutlet(ServerPlayer player, HookahBlockEntity hookah) {
        BlockPos pos = hookah.getBlockPos();
        int turns = turns(hookah.getBlockState().getValue(HookahBlock.FACING));
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < hookah.hoses(); i++) {
            if (hookah.holder(i) != null) {
                continue;
            }
            Vec3 at = hookah.kind().outlet(i, turns).add(pos.getX(), pos.getY(), pos.getZ());
            double distance = at.distanceToSqr(player.getEyePosition());
            if (distance < bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Quarts de tour, sens horaire depuis le nord. */
    public static int turns(Direction facing) {
        return (facing.get2DDataValue() + 2) % 4;
    }

    /** La chicha dont ce joueur tient un tuyau, si elle est chargée en jeu. */
    @Nullable
    static HookahBlockEntity hookahOf(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null ? null : find(player.server, session);
    }

    static int outletOf(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null ? -1 : session.outlet();
    }

    /** Ce joueur tient-il un tuyau ? */
    public static boolean holding(ServerPlayer player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** La pile est-elle le tuyau de la prise en cours de ce joueur ? */
    static boolean owns(ServerPlayer player, ItemStack stack) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.token().equals(HookahHoseItem.token(stack));
    }

    /** Rend le tuyau : la prise redevient libre et plus aucun tuyau ne reste sur le joueur. */
    public static void release(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        // Avant d'ôter la prise : l'aspiration en cours s'arrête.
        if (player.getUseItem().is(HookahRegistry.HOSE.get())) {
            player.stopUsingItem();
        }
        SESSIONS.remove(player.getUUID());
        removeHoses(player);
        HookahBlockEntity hookah = find(player.server, session);
        if (hookah != null && player.getUUID().equals(hookah.holder(session.outlet()))) {
            hookah.setHolder(session.outlet(), null);
            player.level().playSound(null, session.pos(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.BLOCKS, 0.8F, 1.2F);
        }
    }

    static void releaseAll(HookahBlockEntity hookah) {
        if (!(hookah.getLevel() instanceof ServerLevel level)) {
            return;
        }
        for (Map.Entry<UUID, Session> entry : List.copyOf(SESSIONS.entrySet())) {
            Session session = entry.getValue();
            if (session.dimension().equals(level.dimension()) && session.pos().equals(hookah.getBlockPos())) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    release(player);
                } else {
                    SESSIONS.remove(entry.getKey());
                }
            }
        }
    }

    private static void removeHoses(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(HookahRegistry.HOSE.get())) {
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        if (player.containerMenu.getCarried().is(HookahRegistry.HOSE.get())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        for (int i = 0; i < player.inventoryMenu.getCraftSlots().getContainerSize(); i++) {
            if (player.inventoryMenu.getCraftSlots().getItem(i).is(HookahRegistry.HOSE.get())) {
                player.inventoryMenu.getCraftSlots().setItem(i, ItemStack.EMPTY);
            }
        }
    }

    /** À chaque tick du serveur : chaque tuyau sorti est-il toujours tenu, assez près, par un joueur vivant ? */
    static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Session> entry : List.copyOf(SESSIONS.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null) {
                SESSIONS.remove(entry.getKey());
                HookahBlockEntity hookah = find(server, session);
                if (hookah != null && entry.getKey().equals(hookah.holder(session.outlet()))) {
                    hookah.setHolder(session.outlet(), null);
                }
            } else if (!stillHeld(player, session)) {
                release(player);
            }
        }
    }

    private static boolean stillHeld(ServerPlayer player, Session session) {
        HookahBlockEntity hookah = find(player.server, session);
        return hookah != null
                && player.getUUID().equals(hookah.holder(session.outlet()))
                && player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && player.level().dimension().equals(session.dimension())
                && player.position().distanceToSqr(Vec3.atBottomCenterOf(session.pos())) <= REACH * REACH
                && player.containerMenu == player.inventoryMenu
                && session.token().equals(HookahHoseItem.token(player.getMainHandItem()));
    }

    @Nullable
    private static HookahBlockEntity find(MinecraftServer server, Session session) {
        ServerLevel level = server.getLevel(session.dimension());
        if (level == null || !level.isLoaded(session.pos())) {
            return null;
        }
        return level.getBlockEntity(session.pos()) instanceof HookahBlockEntity hookah ? hookah : null;
    }

    static void clear() {
        SESSIONS.clear();
    }
}
