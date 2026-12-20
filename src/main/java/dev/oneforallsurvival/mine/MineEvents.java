package dev.oneforallsurvival.mine;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les règles de la mine : aucun joueur n'y subit de dégât (donc ne meurt, ne tombe à terre, n'est blessé), aucun mob
 * hostile n'y entre ni n'y apparaît, un mur invisible borne la zone, la file de fin de tic et le planning du reset.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MineEvents {

    /** Coups annulés dans la mine depuis le démarrage (preuve pour les essais). */
    public static final java.util.concurrent.atomic.AtomicInteger CANCELLED_HITS = new java.util.concurrent.atomic.AtomicInteger();

    private static final Map<UUID, Long> WALL_MESSAGE = new ConcurrentHashMap<>();
    private static final int WALL_MESSAGE_TICKS = 40;

    private MineEvents() {}

    /** Un mob hostile : catégorie MONSTER (ce que les mods qui ajoutent des monstres utilisent) ou interface Enemy. */
    public static boolean isHostile(Entity entity) {
        return !(entity instanceof Player)
                && (entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER);
    }

    private static boolean inMine(LevelAccessor level) {
        return level instanceof net.minecraft.world.level.Level l && !l.isClientSide && MineKeys.isMine(l);
    }

    // ---- joueurs : aucun dégât ----------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inMine(p.level())) {
            CANCELLED_HITS.incrementAndGet();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inMine(p.level())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inMine(p.level())) {
            event.setCanceled(true);
        }
    }

    /** Dernier recours : une mort qui passerait quand même (dégâts posés sans événement) est annulée. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inMine(p.level())) {
            event.setCanceled(true);
            p.setHealth(p.getMaxHealth());
        }
    }

    // ---- mobs : aucun hostile, aucune cible humaine ------------------------------------------------

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (inMine(event.getLevel()) && isHostile(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPositionCheck(MobSpawnEvent.PositionCheck event) {
        if (inMine(event.getLevel()) && isHostile(event.getEntity())) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Même un animal « neutre » ne prend jamais un joueur de la mine pour cible. */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof Player p && inMine(p.level())) {
            event.setCanceled(true);
        }
    }

    /** Détruit les hostiles présents (arrivés sans passer par l'événement d'entrée) ; rendu pour les essais. */
    public static int purgeHostiles(ServerLevel level) {
        int n = 0;
        for (Entity e : level.getAllEntities()) {
            if (isHostile(e) && !e.isRemoved()) {
                e.discard();
                n++;
            }
        }
        return n;
    }

    // ---- tics ------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && MineKeys.isMine(level)
                && level.getGameTime() % 100 == 0) {
            purgeHostiles(level);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var server = event.getServer();
        MineWorld.drain(server);
        if (server.getTickCount() % 20 == 0) {
            MineWorld.secondTick(server);
            MineWorld.forgetVisitors(server);
        }
    }

    /** Mur invisible, joueur tombé hors du monde. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || !inMine(p.level())) {
            return;
        }
        if (p.getY() < p.level().getMinBuildHeight() - 8) {
            MineSavedData d = MineSavedData.get(p.server);
            p.teleportTo(p.serverLevel(), MineWorld.ARRIVAL_X, d.arrivalY(), MineWorld.ARRIVAL_Z, 180f, 0f);
            p.fallDistance = 0;
            return;
        }
        MineZone zone = zoneOf(p);
        double nx = zone.clampX(p.getX());
        double nz = zone.clampZ(p.getZ());
        if (nx != p.getX() || nz != p.getZ()) {
            if (p.isPassenger()) {
                p.stopRiding();
            }
            p.connection.teleport(nx, p.getY(), nz, p.getYRot(), p.getXRot());
            p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
            long now = p.server.getTickCount();
            Long last = WALL_MESSAGE.get(p.getUUID());
            if (last == null || now - last >= WALL_MESSAGE_TICKS) {
                WALL_MESSAGE.put(p.getUUID(), now);
                p.displayClientMessage(Component.translatable("message.oneforallsurvival.mine.wall"), true);
            }
        }
    }

    private static MineZone zoneOf(ServerPlayer p) {
        if (p.serverLevel().getChunkSource().getGenerator() instanceof MineChunkGenerator g) {
            return g.zone();
        }
        return MineZone.fromConfig();
    }

    // ---- cycle de vie ----------------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MineWorld.onStart(event.getServer());
    }

    /** À l'arrêt : les niveaux retirés mais pas encore fermés le sont tout de suite (le serveur ne les connaît plus). */
    @SubscribeEvent
    public static void onServerStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        MineLevels.finishRetired(event.getServer(), true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            MineWorld.onLogin(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MineWorld.forgetCooldown(event.getEntity().getUUID());
        WALL_MESSAGE.remove(event.getEntity().getUUID());
    }
}
