package dev.oneforallsurvival.hospital.lying;

import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.phone.PhoneItem;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingSwapItemsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.network.PacketDistributor;

/**
 * S'allonger (lot M5, tâche 3 ; le lit d'hôpital viendra au lot M6). Un joueur couché sur la table d'opération est
 * « allongé » : l'état fait foi dans ses données persistantes ({@link LyingState}) ; l'effet infini {@code lying} en
 * est la vue, réposé au besoin ; la pose couchée est forcée des deux côtés (le serveur ici, le client d'après l'effet :
 * {@link dev.oneforallsurvival.hospital.client.LyingClient}). Il n'a plus ni geste, ni coup, ni marche ; le téléphone du
 * mod lui reste permis tant qu'il n'est pas anesthésié. Sous anesthésie, son inventaire est fermé : ni rangement, ni
 * conteneur, ni jet, ni échange de mains. Il se relève en s'accroupissant, sauf sous anesthésie
 * ({@link LyingRules#mayLeave}) ; un bloc d'appui cassé, un joueur emporté trop loin ou mis à terre le libèrent. Le
 * vide et {@code /kill} tuent toujours, et la mort efface l'état.
 */
public final class LyingService {

    /** Ce qui a couché le joueur : la table d'opération ou, au lot M6, le lit d'hôpital. */
    public enum Cause { TABLE, BED }

    /** Pourquoi le joueur n'est plus allongé. */
    public enum Reason { LEFT, TOO_FAR, ANCHOR_LOST, DOWNED, ENDED }

    static final String KEY = "message.oneforallsurvival.lying.";
    /** Un refus de geste, redit au plus toutes les ce nombre de tics. */
    private static final long MESSAGE_GAP_TICKS = 20;

    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();

    private LyingService() {}

    /** Branche le geste de la table d'opération (clic droit main vide : s'allonger). Idempotent. */
    public static void bindTable() {
        StationEvents.register(StationKind.OPERATING_TABLE, new TableHandler());
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Ce joueur est-il allongé ? Le serveur lit l'état, le client l'effet reçu. */
    public static boolean isLying(Player player) {
        if (player.level().isClientSide()) {
            return player.hasEffect(HospitalRegistry.LYING.get());
        }
        return LyingState.get(player).isPresent();
    }

    public static Optional<BlockPos> anchor(Player player) {
        return LyingState.get(player).map(LyingState::anchor);
    }

    public static Optional<LyingState> state(Player player) {
        return LyingState.get(player);
    }

    public static boolean isAnaesthetised(Player player) {
        return player.hasEffect(HospitalRegistry.ANAESTHETISED.get());
    }

    /** Un autre joueur est-il déjà allongé sur ce bloc ? */
    public static boolean isOccupied(ServerLevel level, BlockPos anchor, Player except) {
        String dimension = level.dimension().location().toString();
        for (ServerPlayer other : level.getServer().getPlayerList().getPlayers()) {
            if (other != except && LyingState.get(other).map(s -> s.anchor().equals(anchor)
                    && s.dimension().equals(dimension)).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    // --- S'allonger ------------------------------------------------------------------------------------------------

    /**
     * Couche ce joueur sur ce bloc, tourné vers {@code yaw} (la direction où il regarde, du côté des pieds) : état,
     * effet, pose, gestes en cours arrêtés. Faux si le joueur ne peut pas s'allonger (mort, à terre, déjà allongé,
     * spectateur) ; le bloc n'est pas contrôlé ici (c'est au geste qui appelle).
     */
    public static boolean lie(ServerPlayer player, BlockPos anchor, float yaw, Cause cause) {
        if (!player.isAlive() || player.isSpectator() || isLying(player) || DownedService.isDowned(player)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        VoxelShape shape = level.getBlockState(anchor).getCollisionShape(level, anchor);
        double top = shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y);
        double x = anchor.getX() + 0.5;
        double y = anchor.getY() + top;
        double z = anchor.getZ() + 0.5;
        LyingState.put(player, new LyingState(anchor.immutable(), level.dimension().location().toString(), yaw, cause,
                x, y, z));
        player.stopUsingItem();
        player.stopRiding();
        player.setSprinting(false);
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        player.closeContainer();
        TreatmentService.stopInvolving(player);
        player.teleportTo(level, x, y, z, yaw, 0f);
        player.setDeltaMovement(Vec3.ZERO);
        level.playSound(null, anchor, SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.8f, 1.0f);
        refreshView(player, true);
        announce(player, true, yaw);
        player.displayClientMessage(Component.translatable(KEY + "lie"), true);
        return true;
    }

    // --- Se relever ------------------------------------------------------------------------------------------------

    /**
     * Relève ce joueur : l'état et l'effet partent, la pose se libère. Il se redresse à côté de la table quand il
     * se relève de lui-même ({@link Reason#LEFT}) ou quand l'opération s'achève ({@link Reason#ENDED}) ; dans les autres
     * cas il reste où il est.
     *
     * @return faux si le joueur n'était pas allongé
     */
    public static boolean stop(ServerPlayer player, Reason reason) {
        Optional<LyingState> state = LyingState.get(player);
        if (state.isEmpty()) {
            return false;
        }
        LyingState.clear(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WOOL_STEP, SoundSource.PLAYERS, 0.8f, 1.0f);
        HospitalEffects.remove(player, HospitalRegistry.LYING.get());
        player.setForcedPose(null);
        announce(player, false, state.get().yaw());
        if ((reason == Reason.LEFT || reason == Reason.ENDED) && player.isAlive()) {
            standBeside(player, state.get());
        }
        if (reason == Reason.ANCHOR_LOST) {
            player.displayClientMessage(Component.translatable(KEY + "anchor_lost"), true);
        }
        return true;
    }

    /** Dit aux clients qui suivent ce joueur (lui compris) qu'il est allongé ou relevé : leur pose en dépend. */
    private static void announce(ServerPlayer player, boolean lying, float yaw) {
        BenchNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new HospitalPackets.LyingMark(player.getUUID(), lying, yaw));
    }

    /** Un client qui commence à suivre un joueur apprend s'il est allongé : il a pu se relever hors de sa vue. */
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            Optional<LyingState> state = LyingState.get(target);
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), new HospitalPackets.LyingMark(
                    target.getUUID(), state.isPresent(), state.map(LyingState::yaw).orElse(0f)));
        }
    }

    /** Pose le joueur debout au bord de son bloc (côté de la table), sinon dessus. */
    private static void standBeside(ServerPlayer player, LyingState state) {
        ServerLevel level = player.serverLevel();
        BlockPos anchor = state.anchor();
        Direction first = Direction.fromYRot(state.yaw());
        Direction[] order = {first.getClockWise(), first.getCounterClockWise(), first, first.getOpposite()};
        for (Direction side : order) {
            double x = anchor.getX() + 0.5 + side.getStepX();
            double z = anchor.getZ() + 0.5 + side.getStepZ();
            for (double y : new double[] {anchor.getY(), anchor.getY() + 1.0}) {
                if (level.noCollision(player.getType().getDimensions().makeBoundingBox(x, y, z))) {
                    player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
                    return;
                }
            }
        }
        player.teleportTo(level, state.x(), state.y(), state.z(), player.getYRot(), player.getXRot());
    }

    // --- Tic, connexion, mort --------------------------------------------------------------------------------------

    /** Le bloc d'appui porte-t-il encore ? Une table d'opération doit rester une table. */
    private static boolean anchorHolds(ServerLevel level, LyingState state) {
        BlockPos anchor = state.anchor();
        if (!level.isLoaded(anchor)) {
            return false;
        }
        BlockState block = level.getBlockState(anchor);
        if (block.isAir()) {
            return false;
        }
        return StationCatalog.kindOf(block).orElse(null)
                == (state.cause() == Cause.BED ? StationKind.BED : StationKind.OPERATING_TABLE);
    }

    /** Relève, ou garde, ce joueur d'après l'état de son bloc, de sa distance et de son accroupi ; vrai s'il reste allongé. */
    private static boolean check(ServerPlayer player, LyingState state) {
        if (DownedService.isDowned(player)) {
            stop(player, Reason.DOWNED);
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (!level.dimension().location().toString().equals(state.dimension()) || !anchorHolds(level, state)) {
            stop(player, Reason.ANCHOR_LOST);
            return false;
        }
        double distance = player.position().distanceTo(new Vec3(state.x(), state.y(), state.z()));
        double max = HospitalConfig.lyingMaxDistance();
        if (LyingRules.mayLeave(player.isShiftKeyDown(), isAnaesthetised(player), distance, max)) {
            stop(player, distance > max ? Reason.TOO_FAR : Reason.LEFT);
            return false;
        }
        return true;
    }

    /** Ce qu'un patient alité atteint autour de son lit : vers le bas, de la hauteur d'un lit ; sur les côtés, de plus d'un bloc. */
    static final double BED_REACH_DOWN = 1.25;
    static final double BED_REACH_SIDE = 1.5;

    /**
     * Un patient alité ne peut pas se baisser : la pilule qu'on lui jette, quand elle retombe au sol à côté du lit (un lit
     * plein monte d'un bloc au-dessus du sol, et la boîte de ramassage d'un joueur couché ne descend que d'un demi-bloc),
     * resterait hors de sa portée. On étend donc sa boîte de ramassage vers le bas, de la hauteur d'un lit, et d'un demi-bloc de plus sur les côtés ; le délai de
     * ramassage et les droits du ramassage restent ceux de {@link ItemEntity#playerTouch}.
     */
    public static void gatherNearbyItems(ServerPlayer player) {
        AABB reach = player.getBoundingBox().inflate(BED_REACH_SIDE, 0.5, BED_REACH_SIDE).expandTowards(0.0, -BED_REACH_DOWN, 0.0);
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, reach)) {
            if (!item.isRemoved()) {
                item.playerTouch(player);
            }
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Optional<LyingState> state = LyingState.get(player);
            if (state.isEmpty() || !player.isAlive()) {
                continue;
            }
            if (check(player, state.get())) {
                refreshView(player, false);
                if (state.get().cause() == Cause.BED) {
                    gatherNearbyItems(player);
                }
                if (handsAsleep(player) && player.containerMenu != player.inventoryMenu) {
                    player.closeContainer();
                }
            }
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Optional<LyingState> state = LyingState.get(player);
            if (state.isPresent() && check(player, state.get())) {
                refreshView(player, true);
                announce(player, true, state.get().yaw());
            }
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_MESSAGE.remove(event.getEntity().getUUID());
    }

    /** La mort efface l'état : {@code PlayerPersisted} est recopié sur le joueur qui réapparaît (fait F6 du lot M2). */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Optional<LyingState> state = LyingState.get(player);
            LyingState.clear(player);
            player.setForcedPose(null);
            state.ifPresent(s -> announce(player, false, s.yaw()));
        }
    }

    /** Pose l'effet infini, la pose couchée, coupe le sprint ; {@code force} repose l'effet sans comparer. */
    private static void refreshView(ServerPlayer player, boolean force) {
        MobEffect effect = HospitalRegistry.LYING.get();
        if (force || player.getEffect(effect) == null) {
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
        }
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        if (player.getForcedPose() != Pose.SLEEPING) {
            player.setForcedPose(Pose.SLEEPING);
        }
        if (player.isSprinting()) {
            player.setSprinting(false);
        }
    }

    // --- Les gestes coupés -----------------------------------------------------------------------------------------

    private static boolean blocks(Player player) {
        return player instanceof ServerPlayer && isLying(player);
    }

    /** Le téléphone du mod reste permis allongé, mais pas sous anesthésie. */
    private static boolean isPhone(Player player, ItemStack stack) {
        return stack.getItem() instanceof PhoneItem && !isAnaesthetised(player);
    }

    /** Ce qui se mange ou se boit, pilules comprises. */
    public static boolean consumable(ItemStack stack) {
        return stack.isEdible() || stack.getUseAnimation() == UseAnim.EAT || stack.getUseAnimation() == UseAnim.DRINK;
    }

    /** Au lit (pas sur la table) et éveillé, le patient mange, boit et prend ses médicaments. */
    private static boolean mayConsume(Player player, ItemStack stack) {
        return consumable(stack) && !isAnaesthetised(player) && player instanceof ServerPlayer sp
                && LyingState.get(sp).map(state -> state.cause() == Cause.BED).orElse(false);
    }

    /** Le seul usage d'objet permis à un joueur allongé. */
    private static boolean allowed(Player player, ItemStack stack) {
        return isPhone(player, stack) || mayConsume(player, stack);
    }

    private static void tell(Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        long now = sp.serverLevel().getGameTime();
        Long last = LAST_MESSAGE.get(sp.getUUID());
        if (last != null && now - last >= 0 && now - last < MESSAGE_GAP_TICKS) {
            return;
        }
        LAST_MESSAGE.put(sp.getUUID(), now);
        sp.displayClientMessage(Component.translatable(KEY + (isAnaesthetised(sp) ? "no_action_anaesthetised" : "no_action")),
                true);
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
        tell(event.getEntity());
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (blocks(event.getEntity()) && !allowed(event.getEntity(), event.getItemStack())) {
            refuse(event);
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!blocks(event.getEntity())) {
            return;
        }
        if (allowed(event.getEntity(), event.getItemStack())) {
            event.setUseBlock(Event.Result.DENY);
        } else {
            refuse(event);
        }
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (blocks(event.getEntity()) && !isPhone(event.getEntity(), event.getItemStack())) {
            refuse(event);
        }
    }

    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (blocks(event.getEntity()) && !isPhone(event.getEntity(), event.getItemStack())) {
            refuse(event);
        }
    }

    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (blocks(event.getEntity())) {
            event.setCanceled(true);
            tell(event.getEntity());
        }
    }

    public static void onAttackEntity(AttackEntityEvent event) {
        if (blocks(event.getEntity())) {
            event.setCanceled(true);
            tell(event.getEntity());
        }
    }

    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (blocks(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && blocks(player)) {
            event.setCanceled(true);
        }
    }

    /** Un usage qui commencerait quand même (arc, nourriture) est refusé. */
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && blocks(player) && !allowed(player, event.getItem())) {
            event.setCanceled(true);
        }
    }

    // --- L'inventaire sous anesthésie ------------------------------------------------------------------------------

    /** Endormi : ni rangement, ni conteneur, ni jet, ni échange de mains (le client, lui, n'ouvre plus l'écran). */
    private static boolean handsAsleep(Player player) {
        return player instanceof ServerPlayer && player.isAlive() && isAnaesthetised(player);
    }

    /** Vrai si ce clic d'inventaire ou de conteneur est refusé ({@code mixin.AbstractContainerMenuMixin}). */
    public static boolean refusesInventory(Player player) {
        if (!handsAsleep(player)) {
            return false;
        }
        tell(player);
        return true;
    }

    public static void onSwapHands(LivingSwapItemsEvent.Hands event) {
        if (event.getEntity() instanceof Player player && refusesInventory(player)) {
            event.setCanceled(true);
        }
    }

    /**
     * Un jet refusé rend la pile à sa case : elle est déjà sortie de l'inventaire quand l'événement part, l'annuler seul
     * la ferait disparaître. Ce qui ne tient pas tombe quand même, plutôt que de se perdre.
     */
    public static void onItemToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !refusesInventory(player)) {
            return;
        }
        ItemEntity dropped = event.getEntity();
        ItemStack stack = dropped.getItem().copy();
        Inventory inventory = player.getInventory();
        if (inventory.getSelected().isEmpty()) {
            inventory.setItem(inventory.selected, stack.split(stack.getCount()));
        } else {
            inventory.add(stack);
        }
        if (stack.isEmpty()) {
            event.setCanceled(true);
        } else {
            dropped.setItem(stack);
        }
        player.inventoryMenu.sendAllDataToRemote();
    }

    /** Minage nul (des deux côtés : le client lit l'effet, le serveur l'état). */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity().hasEffect(HospitalRegistry.LYING.get())) {
            event.setNewSpeed(0f);
        }
    }

    // --- Le geste de la table --------------------------------------------------------------------------------------

    /** Le cap d'un joueur couché sur ce bloc : celui de la table (du côté des pieds), sinon celui du joueur. */
    public static float yawFor(BlockState block, ServerPlayer player) {
        for (Property<?> property : block.getProperties()) {
            if (property instanceof DirectionProperty direction && "facing".equals(property.getName())
                    && block.getValue(direction).getAxis().isHorizontal()) {
                return block.getValue(direction).toYRot();
            }
        }
        return Math.round(player.getYRot() / 90f) * 90f;
    }

    private static final class TableHandler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            if (isLying(player)) {
                return;
            }
            // Un médecin accroupi y place d'office un blessé à terre (lot M5, tâche 9).
            if (player.isShiftKeyDown()) {
                OperationService.placeDowned(player, level, pos);
                return;
            }
            // Main vide seulement : un instrument (ou tout autre objet) tenu ne couche personne.
            if (!player.getMainHandItem().isEmpty()) {
                return;
            }
            if (isOccupied(level, pos, player)) {
                player.displayClientMessage(Component.translatable(KEY + "occupied"), true);
                return;
            }
            lie(player, pos, yawFor(level.getBlockState(pos), player), Cause.TABLE);
        }
    }
}
