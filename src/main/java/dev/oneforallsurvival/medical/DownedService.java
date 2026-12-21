package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.phone.PhoneItem;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * À terre au lieu de mort (cahier, 38 B ; lot M2, tâche 1). Un coup d'un vrai joueur ({@link DamageOrigin#PLAYER}) qui
 * viderait la tête ou le torse ne tue pas : la partie critique reste à {@code criticalLimbFloor} et le joueur tombe à
 * terre ({@link #knockDown}). Depuis le 19/12/2026, un coup de mob ({@link DamageOrigin#MOB}, Overworld et Nether) qui
 * viderait le joueur jusqu'au plancher des blessés le met à terre aussi ({@link #knockDownByMob}). L'état fait foi
 * dans ses données persistantes ({@link DownedState}) ; l'effet {@code downed} en est la vue, réposé au besoin. Il rampe
 * (pose forcée), n'a plus ni geste ni coup, ne perd plus rien (tout dégât hors du tag {@code always_lethal} est annulé)
 * et les mobs l'oublient (cible et colère, relevé toutes les demi-secondes ; les monstres proches s'éloignent, voir
 * {@link FleeDownedPlayerGoal}). Le temps (réglage {@code downedTimeSeconds}, 90 s) ne se décompte que connecté ; à zéro,
 * le garde-fou le relève ({@link #revive}) au plancher des blessés. Le vide et
 * {@code /kill} tuent toujours, à terre ou non (et l'état s'efface avec la mort). Limite connue : un coup de {@code
 * Float.MAX_VALUE} d'un joueur tue malgré tout (First Aid tue sans publier de dégât réparti, fait F1).
 */
public final class DownedService {

    /** Comment un joueur à terre se relève. */
    public enum Revival { GUARD, DOCTOR, DEFIBRILLATOR, STAFF }

    static final String KEY = "message.oneforallsurvival.downed.";
    private static final int HEAD = FirstAidBody.index(EnumPlayerPart.HEAD);
    private static final int BODY = FirstAidBody.index(EnumPlayerPart.BODY);
    /** Rayon où les mobs oublient la cible qu'ils avaient prise sur le joueur qui tombe. */
    private static final double FORGET_RADIUS = 48.0;
    /** Tant qu'il est à terre, les mobs qui le visent encore l'oublient toutes les ce nombre de tics. */
    private static final long SWEEP_TICKS = 10;
    /** Un refus de geste, redit au plus toutes les ce nombre de tics. */
    private static final long MESSAGE_GAP_TICKS = 20;
    /** Le temps affiché par l'effet est reposé s'il s'écarte du temps réel de plus de ce nombre de tics. */
    private static final int EFFECT_DRIFT_TICKS = 40;

    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();

    private DownedService() {}

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Ce joueur est-il à terre ? Côté serveur seulement (le client lit l'effet). */
    public static boolean isDowned(Player player) {
        return !player.level().isClientSide() && DownedState.get(player).isPresent();
    }

    public static Optional<DownedState> state(Player player) {
        return DownedState.get(player);
    }

    // --- Tomber ----------------------------------------------------------------------------------------------------

    /**
     * Le dégât que First Aid vient de répartir. Un coup d'un joueur qui viderait la tête ou le torse relève cette partie
     * et met à terre ; sur un joueur déjà à terre, tout dégât hors « toujours mortel » est annulé (le modèle d'avant
     * revient : fait E1 du lot M1).
     */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DamageSource source = event.getSource();
        DamageOrigin origin = DamageOrigin.classify(source, player);
        if (origin == DamageOrigin.ALWAYS_LETHAL) {
            return;
        }
        if (isDowned(player)) {
            // Achever : rien ne change pour lui, mais le coup d'un vrai joueur laisse une trace (une ligne par agresseur
            // et par mise à terre). Le soin en cours s'interrompt déjà : LivingAttackEvent n'est pas annulé (fait E8).
            event.setCanceled(true);
            if (origin == DamageOrigin.PLAYER && source.getEntity() instanceof ServerPlayer by) {
                long episode = DownedState.get(player).map(DownedState::sinceGameTime).orElse(0L);
                AssaultTraces.get(player.server).finish(
                        trace(AssaultTraces.Kind.FINISHED, player, by, source, episode));
            }
            return;
        }
        if (origin == DamageOrigin.MOB && source.getEntity() instanceof Mob mob) {
            onMobHit(player, mob, event);
            return;
        }
        if (origin != DamageOrigin.PLAYER) {
            return;
        }
        float limbFloor = MedicalConfig.criticalLimbFloor();
        boolean[] lethal = new boolean[1];
        FirstAidBody.adjustDamage(event, (before, after, max) -> {
            lethal[0] = DownedRules.wouldKill(after, HEAD, BODY);
            return lethal[0] ? DownedRules.keepAlive(before, after, HEAD, BODY, limbFloor) : after;
        });
        if (lethal[0]) {
            knockDown(player, source.getEntity() instanceof ServerPlayer by ? by : null, source);
        }
    }

    /**
     * Un coup de mob (Overworld et Nether, réglage {@code mobKnockout}) : les parties restent celles d'un dégât du monde
     * (plancher des blessés), mais si le plancher a dû retenir le coup, le joueur tombe à terre au lieu d'être seulement
     * blessé.
     */
    private static void onMobHit(ServerPlayer player, Mob mob, FirstAidLivingDamageEvent event) {
        float limbFloor = MedicalConfig.criticalLimbFloor();
        boolean[] reached = new boolean[1];
        FirstAidBody.adjustDamage(event, (before, after, max) -> {
            int sumMax = 0;
            for (int m : max) {
                sumMax += m;
            }
            DownedRules.FloorOutcome outcome = DownedRules.mobFloor(before, after, max, HEAD, BODY,
                    WoundEvents.floorPoints(player, sumMax), limbFloor);
            reached[0] = outcome.reached();
            return outcome.parts();
        });
        // Un relevé de l'instant est à l'abri : le plancher retient le coup, il reste blessé (reviveGraceSeconds).
        if (reached[0] && !inReviveGrace(player)) {
            knockDownByMob(player, mob, event.getSource());
        } else {
            WoundEvents.update(player);
        }
    }

    /** Ce joueur vient-il d'être relevé (grâce prise sur sa convalescence, {@code reviveGraceSeconds}) ? */
    public static boolean inReviveGrace(ServerPlayer player) {
        MobEffectInstance convalescence = player.getEffect(MedicalRegistry.CONVALESCENT.get());
        return convalescence != null && DownedRules.reviveGrace(convalescence.getDuration(),
                MedicalConfig.convalescenceSeconds() * 20, MedicalConfig.reviveGraceSeconds());
    }

    /** Met ce joueur à terre : état, effet, pose, gestes en cours arrêtés, mobs qui oublient. */
    public static void knockDown(ServerPlayer victim, @Nullable ServerPlayer by, DamageSource source) {
        knockDown(victim, by, null, source);
    }

    /** Met ce joueur à terre par un mob : le message et le dossier disent « mis à terre par <mob> ». */
    public static void knockDownByMob(ServerPlayer victim, Mob mob, DamageSource source) {
        knockDown(victim, null, mob, source);
    }

    private static void knockDown(ServerPlayer victim, @Nullable ServerPlayer by, @Nullable Mob mob,
            DamageSource source) {
        if (isDowned(victim)) {
            return;
        }
        long since = victim.level().getGameTime();
        DownedState.put(victim, new DownedState(MedicalConfig.downedTimeSeconds() * 20, since));
        if (by != null) {
            AssaultTraces.get(victim.server).record(trace(AssaultTraces.Kind.DOWNED, victim, by, source, since));
        }
        // Au dossier : « mis à terre », sans auteur joueur ; le nom de l'agresseur ne vit qu'au registre caché. Un mob,
        // lui, n'a rien à cacher : « mis à terre par <mob> ».
        RecordText.Stamp stamp = RecordText.Stamp.now(victim.server);
        MedicalRecords.write(victim, mob == null ? RecordText.downed(stamp)
                : RecordText.downedByMob(stamp, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString()));
        victim.stopUsingItem();
        victim.stopRiding();
        victim.setSprinting(false);
        // Un planeur tombe, un dormeur quitte son lit (revue des cas limites, tâche 11 du lot M2 : jamais gardé jusqu'ici).
        if (victim.isFallFlying()) {
            victim.stopFallFlying();
        }
        if (victim.isSleeping()) {
            victim.stopSleeping();
        }
        // Toujours : l'écran d'inventaire du client n'a pas de menu côté serveur, seul le paquet de fermeture (menu 0) le
        // ferme (constat du premier client, lot M2 tâche 3, F9).
        victim.closeContainer();
        TreatmentService.stopInvolving(victim);
        forgetTargets(victim);
        MedicalEffects.remove(victim, MedicalRegistry.WOUNDED.get());
        refreshView(victim, true);
        victim.sendSystemMessage(mob == null ? Component.translatable(KEY + "down")
                : Component.translatable(KEY + "down_by_mob", mob.getDisplayName()));
        MedicalSounds.downed(victim);
        DoctorAlerts.onKnockedDown(victim);
    }

    private static AssaultTraces.Trace trace(AssaultTraces.Kind kind, ServerPlayer victim, ServerPlayer by,
            DamageSource source, long episode) {
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(by.getMainHandItem().getItem());
        ResourceLocation type = source.typeHolder().unwrapKey().map(k -> k.location())
                .orElse(new ResourceLocation("minecraft", "generic"));
        return new AssaultTraces.Trace(victim.level().getGameTime(), System.currentTimeMillis(), victim.getUUID(),
                by.getUUID(), kind, 1, item, type, victim.level().dimension().location(), victim.blockPosition(),
                episode);
    }

    /**
     * Tout mob qui visait ce joueur l'oublie : cible directe, cerveau (piglin), colère d'un mob neutre (loup, golem,
     * zombie cochon). Joué à la chute puis toutes les {@link #SWEEP_TICKS} tics tant qu'il est à terre : la cible
     * reprise par un chemin que l'événement ne voit pas (mémoire du cerveau) ne dure pas.
     */
    static void forgetTargets(ServerPlayer victim) {
        List<Mob> mobs = victim.serverLevel().getEntitiesOfClass(Mob.class,
                victim.getBoundingBox().inflate(FORGET_RADIUS), m -> m.getTarget() == victim || angryAt(m, victim)
                        || neutralAngryAt(m, victim) || brainTargets(m, victim));
        for (Mob mob : mobs) {
            if (mob instanceof NeutralMob neutral && victim.getUUID().equals(neutral.getPersistentAngerTarget())) {
                neutral.stopBeingAngry();
            }
            if (mob.getTarget() == victim) {
                mob.setTarget(null);
            }
            var brain = mob.getBrain();
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            if (angryAt(mob, victim)) {
                brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            }
        }
    }

    private static boolean neutralAngryAt(Mob mob, ServerPlayer victim) {
        return mob instanceof NeutralMob neutral && victim.getUUID().equals(neutral.getPersistentAngerTarget());
    }

    private static boolean brainTargets(Mob mob, ServerPlayer victim) {
        var brain = mob.getBrain();
        return brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                && brain.getMemory(MemoryModuleType.ATTACK_TARGET).map(t -> t == victim).orElse(false);
    }

    private static boolean angryAt(Mob mob, ServerPlayer victim) {
        // Une mémoire que le cerveau n'a pas enregistrée n'existe pas : la lire lève une erreur (constat de la tâche 0).
        var brain = mob.getBrain();
        return brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)
                && brain.getMemory(MemoryModuleType.ANGRY_AT).map(victim.getUUID()::equals).orElse(false);
    }

    // --- Se relever ------------------------------------------------------------------------------------------------

    /**
     * Relève ce joueur : l'état et l'effet partent, il se redresse. La vie remonte au plancher des blessés (jamais de
     * baisse), plus {@code defibBonusHearts} au défibrillateur, la tête et le torse d'abord.
     *
     * @return faux si le joueur n'était pas à terre
     */
    public static boolean revive(ServerPlayer patient, Revival how) {
        return revive(patient, how, null);
    }

    /** Comme {@link #revive(ServerPlayer, Revival)} ; {@code by} est le médecin dont le dossier retient le nom. */
    public static boolean revive(ServerPlayer patient, Revival how, @Nullable ServerPlayer by) {
        if (!isDowned(patient)) {
            return false;
        }
        DownedState.clear(patient);
        MedicalEffects.remove(patient, MedicalRegistry.DOWNED.get());
        patient.setForcedPose(null);
        List<PartState> parts = FirstAidBody.parts(patient);
        if (!parts.isEmpty()) {
            float[] current = new float[parts.size()];
            int[] max = new int[parts.size()];
            int sumMax = 0;
            for (int i = 0; i < current.length; i++) {
                current[i] = parts.get(i).current();
                max[i] = parts.get(i).max();
                sumMax += max[i];
            }
            // Un relevé retrouve reviveHealthPercent de sa vie (40 % : quatre cœurs sur dix), jamais moins que le plancher.
            float target = Math.max(WoundEvents.floorPoints(patient, sumMax),
                    sumMax * MedicalConfig.reviveHealthPercent() / 100f);
            if (how == Revival.DEFIBRILLATOR) {
                float vanillaMax = patient.getMaxHealth() > 0f ? patient.getMaxHealth() : 20f;
                target += WoundFloor.heartsToPoints(MedicalConfig.defibBonusHearts(), sumMax, vanillaMax);
            }
            float[] raised = DownedRules.raiseTo(current, max, HEAD, BODY, target, MedicalConfig.criticalLimbFloor());
            for (int i = 0; i < raised.length; i++) {
                if (raised[i] != current[i]) {
                    FirstAidBody.set(patient, parts.get(i).part(), raised[i]);
                }
            }
        }
        giveConvalescence(patient);
        RecordText.Author author = RecordText.Author.of(by);
        MedicalRecords.write(patient,
                RecordText.revived(RecordText.Stamp.now(patient.server), how, author.id(), author.name()));
        patient.displayClientMessage(Component.translatable(KEY + "revived"), true);
        MedicalSounds.revived(patient);
        WoundEvents.update(patient);
        forgetTargets(patient);
        DoctorAlerts.markDirty();
        return true;
    }

    /**
     * Tout relevage (et toute opération, lot M5) laisse la convalescence : la durée pleine au plus, jamais la somme avec
     * celle qui court (45).
     */
    public static void giveConvalescence(ServerPlayer patient) {
        MobEffect effect = MedicalRegistry.CONVALESCENT.get();
        MobEffectInstance has = patient.getEffect(effect);
        int duration = ConvalescenceRules.durationAfter(has == null ? 0 : has.getDuration(),
                MedicalConfig.convalescenceSeconds() * 20);
        patient.addEffect(new MobEffectInstance(effect, duration, 0, false, true, true));
    }

    // --- Tic, connexion, mort --------------------------------------------------------------------------------------

    /** Décompte du temps connecté ; garde-fou à zéro ; effet, pose et sprint tenus. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Optional<DownedState> state = DownedState.get(player);
            if (state.isEmpty() || !player.isAlive()) {
                continue;
            }
            int left = DownedRules.remainingAfter(state.get().ticksLeft(), 1);
            if (left <= 0) {
                revive(player, Revival.GUARD);
                continue;
            }
            DownedState.put(player, new DownedState(left, state.get().sinceGameTime()));
            refreshView(player, false);
            if (player.level().getGameTime() % SWEEP_TICKS == 0) {
                forgetTargets(player);
            }
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player)) {
            refreshView(player, true);
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_MESSAGE.remove(event.getEntity().getUUID());
    }

    /** La mort efface l'état : {@code PlayerPersisted} est recopié sur le joueur qui réapparaît (fait F6). */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DownedState.clear(player);
            player.setForcedPose(null);
            DoctorAlerts.markDirty();
        }
    }

    /** Pose l'effet (durée = temps restant), la pose couchée, coupe le sprint ; {@code force} repose l'effet sans comparer. */
    private static void refreshView(ServerPlayer player, boolean force) {
        int left = DownedState.get(player).map(DownedState::ticksLeft).orElse(0);
        MobEffect effect = MedicalRegistry.DOWNED.get();
        MobEffectInstance has = player.getEffect(effect);
        if (force || has == null || Math.abs(has.getDuration() - left) > EFFECT_DRIFT_TICKS) {
            // Un effet plus long que le temps restant se retire d'abord : addEffect ne raccourcit jamais une durée (le bandeau
            // du client aurait gardé l'ancienne).
            if (has != null && has.getDuration() > left) {
                MedicalEffects.remove(player, effect);
            }
            player.addEffect(new MobEffectInstance(effect, left, 0, false, false, true));
        }
        // Ni vol plané, ni sommeil à terre : un client qui relance le vol (saut en l'air) est arrêté au tic suivant.
        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        if (player.getForcedPose() != Pose.SWIMMING) {
            player.setForcedPose(Pose.SWIMMING);
        }
        if (player.isSprinting()) {
            player.setSprinting(false);
        }
        if (player.hasEffect(MedicalRegistry.WOUNDED.get())) {
            MedicalEffects.remove(player, MedicalRegistry.WOUNDED.get());
        }
    }

    // --- Les mobs --------------------------------------------------------------------------------------------------

    /** Un mob ne prend plus pour cible un joueur à terre (il garde l'ancienne cible : annulé, fait E6). */
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof ServerPlayer player && (isDowned(player) || inReviveGrace(player))) {
            event.setCanceled(true);
        }
    }

    /** Un mob ne touche plus un joueur à terre (ni coup, ni recul). Les coups d'un joueur passent : ils achèvent (tâche 2). */
    public static void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof Mob
                && isDowned(player)
                && DamageOrigin.classify(event.getSource(), player) != DamageOrigin.ALWAYS_LETHAL) {
            event.setCanceled(true);
        }
    }

    // --- Les gestes coupés -----------------------------------------------------------------------------------------

    private static boolean blocks(Player player) {
        return player instanceof ServerPlayer && isDowned(player);
    }

    /** Le téléphone du mod reste permis à terre (Q4). */
    private static boolean isPhone(ItemStack stack) {
        return stack.getItem() instanceof PhoneItem;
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
        sp.displayClientMessage(Component.translatable(KEY + "no_action"), true);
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
        if (blocks(event.getEntity()) && !isPhone(event.getItemStack())) {
            refuse(event);
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!blocks(event.getEntity())) {
            return;
        }
        if (isPhone(event.getItemStack())) {
            // Le bloc n'est pas touché, mais le téléphone en main garde son geste.
            event.setUseBlock(Event.Result.DENY);
        } else {
            refuse(event);
        }
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (blocks(event.getEntity()) && !isPhone(event.getItemStack())) {
            refuse(event);
        }
    }

    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (blocks(event.getEntity()) && !isPhone(event.getItemStack())) {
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

    /** Un usage qui commencerait quand même (arc, nourriture) est refusé ; un usage en cours est arrêté à la chute. */
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && blocks(player) && !isPhone(event.getItem())) {
            event.setCanceled(true);
        }
    }

    /** Minage nul (des deux côtés : le client lit l'effet, le serveur l'état). */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity().hasEffect(MedicalRegistry.DOWNED.get())) {
            event.setNewSpeed(0f);
        }
    }
}
