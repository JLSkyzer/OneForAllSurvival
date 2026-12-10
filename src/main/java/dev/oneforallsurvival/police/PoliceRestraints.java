package dev.oneforallsurvival.police;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.police.RestraintRules.Gesture;
import dev.oneforallsurvival.police.RestraintRules.Level;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingSwapItemsEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * La règle commune des contraintes (lot P1) : les écouteurs du serveur qui appliquent {@link RestraintRules} au joueur
 * étourdi ou menotté, et la règle du joueur à terre (la police n'a aucun geste sur lui ; un menotté mis à terre est
 * libéré). Les menottes elles-mêmes sont celles de {@link RestraintService} ({@link #useCuffs} branche une source d'essai à
 * leur place).
 *
 * <p>Un jet refusé rend la pile au joueur (annuler {@code ItemTossEvent} la perdrait : fait E1/F6 du lot P1). Les gestes
 * refusés se disent à la barre d'action, au plus une fois par seconde.
 */
public final class PoliceRestraints {

    /** Ce que la tâche des menottes branche : qui est menotté, et comment l'ouvrir sans clé ni policier. */
    public interface Cuffs {
        boolean isCuffed(Player player);

        /** Ouvre les menottes (elles tombent aux pieds du joueur) ; vrai si elles étaient posées. Sans journal. */
        boolean release(ServerPlayer player);
    }

    static final String KEY = "message.oneforallsurvival.police.";
    private static final int MESSAGE_GAP_TICKS = 20;

    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();
    private static Cuffs cuffs = RestraintService.CUFFS;
    private static BooleanSupplier localCuffs = () -> false;
    private static boolean legitimate;

    private PoliceRestraints() {}

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Branche une autre source de menottes (essais) ; {@code null} rend celle du mod ({@link RestraintService}). */
    public static void useCuffs(Cuffs source) {
        cuffs = source == null ? RestraintService.CUFFS : source;
    }

    /**
     * Côté client : le joueur local est-il menotté, d'après le serveur ({@code client.RestraintClient}). Sans cela le
     * client jouerait d'avance un geste que le serveur refuse (casque enfilé, perle ou seau partis chez lui seul).
     */
    public static void useLocalCuffs(BooleanSupplier source) {
        localCuffs = source;
    }

    /** Le degré de contrainte du joueur : menotté avant étourdi, des deux côtés. */
    public static Level level(Player player) {
        boolean cuffed = player instanceof ServerPlayer ? cuffs.isCuffed(player)
                : player.isLocalPlayer() && localCuffs.getAsBoolean();
        return RestraintRules.levelOf(cuffed, StunEffect.isStunned(player));
    }

    public static boolean may(Player player, Gesture gesture) {
        return RestraintRules.may(level(player), gesture);
    }

    /**
     * La police peut-elle agir sur cette personne ? Non si elle est à terre : le geste est refusé avec un message au
     * policier, rien n'est écrit au journal. Non plus si le policier est lui-même à terre (sans message : son écran est
     * celui du blessé). Les gestes des tâches 3 (matraque), 4 (menottes), 6 (escorte) et 8 (fouille) passent tous par là.
     */
    public static boolean mayAct(ServerPlayer police, Player target) {
        if (DownedService.isDowned(police)) {
            return false;
        }
        if (RestraintRules.policeMayAct(DownedService.isDowned(target))) {
            return true;
        }
        police.displayClientMessage(Component.translatable(KEY + "target_downed"), true);
        return false;
    }

    // --- Effet : la garde et la porte du mod ------------------------------------------------------------------------

    static boolean removeStun(LivingEntity entity) {
        boolean before = legitimate;
        legitimate = true;
        try {
            return entity.removeEffect(PoliceRegistry.STUNNED.get());
        } finally {
            legitimate = before;
        }
    }

    /** Ni le lait, ni {@code /effect clear}, ni un autre mod ne retirent l'étourdissement : seul le mod le fait. */
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        MobEffect effect = event.getEffect();
        if (!legitimate && effect != null && effect == PoliceRegistry.STUNNED.get()) {
            event.setCanceled(true);
        }
    }

    // --- Tic : libération du menotté à terre, écran, usage en cours, sprint -----------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Level level = level(player);
            if (level == Level.FREE) {
                continue;
            }
            if (RestraintRules.releasesWhenDowned(level, DownedService.isDowned(player))) {
                releaseDowned(player);
                level = level(player);
            }
            if (!RestraintRules.may(level, Gesture.OPEN_SCREEN) && player.containerMenu != player.inventoryMenu) {
                player.closeContainer();
                tell(player, level);
            }
            if (!RestraintRules.may(level, Gesture.USE_ITEM) && player.isUsingItem()) {
                player.stopUsingItem();
            }
            if (!RestraintRules.may(level, Gesture.SPRINT) && player.isSprinting()) {
                player.setSprinting(false);
            }
        }
    }

    /** Un menotté tombé à terre : menottes ouvertes, une ligne au journal (auteur et cible : lui-même). */
    private static void releaseDowned(ServerPlayer player) {
        if (cuffs.release(player)) {
            PoliceLog.gesture(player, player, PoliceAction.UNCUFF_DOWNED, "menottes ouvertes : à terre");
            player.displayClientMessage(Component.translatable(KEY + "released_downed"), false);
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_MESSAGE.remove(event.getEntity().getUUID());
    }

    // --- Les gestes refusés ----------------------------------------------------------------------------------------

    private static void tell(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        long now = sp.serverLevel().getGameTime();
        Long last = LAST_MESSAGE.get(sp.getUUID());
        if (last != null && now - last >= 0 && now - last < MESSAGE_GAP_TICKS) {
            return;
        }
        LAST_MESSAGE.put(sp.getUUID(), now);
        sp.displayClientMessage(Component.translatable(KEY + (level == Level.CUFFED ? "cuffed_no_action"
                : "stunned_no_action")), true);
    }

    /** Refuse le geste si le joueur n'y a pas droit ; vrai si refusé. */
    private static boolean refuses(Player player, Gesture gesture) {
        Level level = level(player);
        if (RestraintRules.may(level, gesture)) {
            return false;
        }
        tell(player, level);
        return true;
    }

    private static void refuse(PlayerInteractEvent event) {
        event.setCanceled(true);
        if (event instanceof PlayerInteractEvent.RightClickItem e) {
            e.setCancellationResult(InteractionResult.FAIL);
        } else if (event instanceof PlayerInteractEvent.EntityInteract e) {
            e.setCancellationResult(InteractionResult.FAIL);
        } else if (event instanceof PlayerInteractEvent.EntityInteractSpecific e) {
            e.setCancellationResult(InteractionResult.FAIL);
        } else if (event instanceof PlayerInteractEvent.RightClickBlock e) {
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().isEmpty() && refuses(event.getEntity(), Gesture.USE_ITEM)) {
            refuse(event);
        }
    }

    /** Étourdi : le bloc répond (porte, coffre), l'objet en main ne sert pas. Menotté : rien (poser, ouvrir, casser). */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!may(player, Gesture.PLACE) || !may(player, Gesture.OPEN_SCREEN)) {
            refuses(player, Gesture.PLACE);
            refuse(event);
        } else if (!event.getItemStack().isEmpty() && refuses(player, Gesture.USE_ITEM)) {
            event.setUseItem(Event.Result.DENY);
        }
    }

    /** Un objet en main ne sert pas à l'étourdi ; le menotté n'interagit avec rien (villageois, cheval, coffre-wagon). */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (refusesEntity(event.getEntity(), event.getItemStack())) {
            refuse(event);
        } else if (escorts(event)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    /**
     * Le clic droit main vide, debout, sur un menotté commence ou termine l'escorte ({@link EscortService}). Accroupi, le
     * clic est laissé à la fouille ; une clé dans l'autre main garde la sienne (ouvrir les menottes).
     */
    private static boolean escorts(PlayerInteractEvent.EntityInteract event) {
        return event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().isEmpty()
                && event.getEntity() instanceof ServerPlayer police && event.getTarget() instanceof ServerPlayer target
                && !police.isShiftKeyDown() && !police.getOffhandItem().is(PoliceRegistry.HANDCUFFS_KEY.get())
                && EscortService.click(police, target);
    }

    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (refusesEntity(event.getEntity(), event.getItemStack())) {
            refuse(event);
        }
    }

    private static boolean refusesEntity(Player player, ItemStack held) {
        if (!may(player, Gesture.OPEN_SCREEN)) {
            return refuses(player, Gesture.OPEN_SCREEN);
        }
        return !held.isEmpty() && refuses(player, Gesture.USE_ITEM);
    }

    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (refuses(event.getEntity(), Gesture.BREAK)) {
            event.setCanceled(true);
        }
    }

    public static void onAttackEntity(AttackEntityEvent event) {
        if (refuses(event.getEntity(), Gesture.ATTACK)) {
            event.setCanceled(true);
        }
    }

    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (refuses(event.getPlayer(), Gesture.BREAK)) {
            event.setCanceled(true);
        }
    }

    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && refuses(player, Gesture.PLACE)) {
            event.setCanceled(true);
        }
    }

    /** Un usage qui commencerait quand même (arc, nourriture, bouclier) est refusé. */
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && refuses(player, Gesture.USE_ITEM)) {
            event.setCanceled(true);
        }
    }

    public static void onSwapHands(LivingSwapItemsEvent.Hands event) {
        if (event.getEntity() instanceof Player player && refuses(player, Gesture.SWAP_HANDS)) {
            event.setCanceled(true);
        }
    }

    /**
     * Un jet refusé rend la pile : elle est déjà sortie de l'inventaire quand l'événement part, l'annuler seul la ferait
     * disparaître (E1). Ce qui ne tient pas dans l'inventaire plein tombe quand même, plutôt que de se perdre.
     */
    public static void onItemToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !refuses(player, Gesture.DROP)) {
            return;
        }
        ItemEntity dropped = event.getEntity();
        ItemStack stack = dropped.getItem().copy();
        player.getInventory().add(stack);
        if (stack.isEmpty()) {
            event.setCanceled(true);
        } else {
            dropped.setItem(stack);
        }
    }
}
