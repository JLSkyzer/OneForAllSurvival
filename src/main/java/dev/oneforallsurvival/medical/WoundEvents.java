package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Blessé au lieu de mort (cahier, 38 A ; lot M1, tâche 6). Un dégât du monde qui viderait le joueur s'arrête au
 * plancher ({@link WoundFloor}), posé dans le dégât que First Aid vient de répartir, avant qu'il ne juge la mort (fait
 * E1). Le serveur recalcule l'état « blessé » toutes les 20 tics et à la connexion, pose ou retire l'effet
 * {@link WoundedEffect} et fait voir le souffle court. Le vide et {@code /kill} (tag {@link #ALWAYS_LETHAL}) tuent encore ;
 * un vrai joueur met à terre ({@link DownedService}, lot M2), et depuis le 19/12/2026 un mob aussi (Overworld et Nether :
 * il traite lui-même son coup, ce plancher ne voit que le monde), l'origine d'un dégât étant tranchée par {@link
 * DamageOrigin}. Un blessé coincé (eau, mur, feu) ne meurt jamais (Q4) ; seule exception, la lave après un long séjour
 * ({@link #lavaKills}, réglage {@code lavaDeathSeconds}).
 */
public final class WoundEvents {

    /** Les types de dégâts qui tuent toujours : le vide, {@code /kill}. */
    public static final TagKey<DamageType> ALWAYS_LETHAL =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "always_lethal"));

    static final int RECHECK_TICKS = 20;
    static final int BREATH_TICKS = 40;
    private static final int HEAD = FirstAidBody.index(EnumPlayerPart.HEAD);
    private static final int BODY = FirstAidBody.index(EnumPlayerPart.BODY);

    private static int ticks;
    /** Les tics passés d'affilée dans la lave, par joueur (sortir les ramène à zéro, un à la fois). */
    private static final java.util.Map<ServerPlayer, Integer> LAVA_TICKS = new java.util.WeakHashMap<>();

    private WoundEvents() {}

    /** Le plancher en points de partie pour ce corps (maximums des parties) et la vie maximale vanilla du joueur. */
    static float floorPoints(Player player, int sumMax) {
        float vanillaMax = player.getMaxHealth();
        return WoundFloor.heartsToPoints(MedicalConfig.floorHearts(), sumMax, vanillaMax > 0f ? vanillaMax : 20f);
    }

    /** Les tics d'affilée de ce joueur dans la lave. */
    static int lavaTicks(ServerPlayer player) {
        return LAVA_TICKS.getOrDefault(player, 0);
    }

    /** Pour les essais : pose les tics d'affilée dans la lave. */
    public static void setLavaTicks(ServerPlayer player, int tics) {
        LAVA_TICKS.put(player, tics);
    }

    /** Ce dégât est de la lave et le joueur y reste depuis trop longtemps : le plancher ne le retient plus. */
    static boolean lavaKills(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
        return source.is(net.minecraft.world.damagesource.DamageTypes.LAVA)
                && LavaRules.lethal(lavaTicks(player), MedicalConfig.lavaDeathSeconds());
    }

    /** Priorité la plus basse : le dégât est vu après les autres mods. */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || DamageOrigin.classify(event.getSource(), player) != DamageOrigin.WORLD
                || DownedService.isDowned(player)
                || lavaKills(player, event.getSource())) {
            return;
        }
        float limbFloor = MedicalConfig.criticalLimbFloor();
        FirstAidBody.adjustDamage(event, (before, after, max) -> {
            int sumMax = 0;
            for (int m : max) {
                sumMax += m;
            }
            return WoundFloor.clamp(before, after, max, HEAD, BODY, floorPoints(player, sumMax), limbFloor);
        });
        update(player);
    }

    /** Blessé selon son modèle de First Aid (faux sans modèle). */
    public static boolean isWounded(Player player) {
        List<PartState> parts = FirstAidBody.parts(player);
        if (parts.isEmpty()) {
            return false;
        }
        float[] current = new float[parts.size()];
        int sumMax = 0;
        for (int i = 0; i < current.length; i++) {
            current[i] = parts.get(i).current();
            sumMax += parts.get(i).max();
        }
        return WoundFloor.isWounded(current, HEAD, BODY, floorPoints(player, sumMax), MedicalConfig.criticalLimbFloor());
    }

    /** Pose ou retire l'effet selon l'état du joueur ; rend l'état. */
    public static boolean update(ServerPlayer player) {
        if (!player.isAlive()) {
            return false;
        }
        boolean wounded = isWounded(player);
        MobEffect effect = MedicalRegistry.WOUNDED.get();
        boolean has = player.hasEffect(effect);
        // Un joueur à terre n'est pas « blessé » en plus : un seul état à la fois, « À terre » d'abord.
        boolean show = wounded && !DownedService.isDowned(player);
        if (show && !has) {
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
            // Revue du 09/12 : rien ne disait au joueur ce que l'icône « Blessé » change pour lui.
            player.sendSystemMessage(Component.translatable("message.oneforallsurvival.wounded.begin"));
        } else if (!show && has) {
            MedicalEffects.remove(player, effect);
            if (!wounded) {
                player.sendSystemMessage(Component.translatable("message.oneforallsurvival.wounded.end"));
            }
        }
        return wounded;
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ticks++;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            int dans = LAVA_TICKS.getOrDefault(player, 0);
            int suite = LavaRules.next(dans, player.isInLava() && player.isAlive());
            if (suite != dans) {
                LAVA_TICKS.put(player, suite);
            }
        }
        if (ticks % RECHECK_TICKS != 0) {
            return;
        }
        boolean breath = ticks % BREATH_TICKS == 0;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (update(player) && breath && !player.isSpectator()) {
                Vec3 mouth = player.getEyePosition().add(player.getLookAngle().scale(0.35)).add(0, -0.15, 0);
                player.serverLevel().sendParticles(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z, 2, 0.04, 0.03, 0.04,
                        0.005);
            }
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            update(player);
        }
    }
}
