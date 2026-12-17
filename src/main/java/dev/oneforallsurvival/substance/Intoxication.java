package dev.oneforallsurvival.substance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

/** L'ivresse au serveur (feature 132) : boire, dessoûler, le malaise du dernier palier. Aucun palier ne blesse. */
public final class Intoxication {

    private static final int BLACKOUT_TICKS = 100;
    private static final int STUPOR_TICKS = 600;
    private static final int NAUSEA_TICKS = 200;

    private Intoxication() {}

    public static int remaining(ServerPlayer player) {
        MobEffectInstance effect = player.getEffect(SubstanceRegistry.DRUNK.get());
        return effect == null ? 0 : effect.getDuration();
    }

    public static int level(ServerPlayer player) {
        return IntoxicationRules.level(remaining(player), SubstanceConfig.levelTicks());
    }

    public static void drink(ServerPlayer player, int steps) {
        int levelTicks = SubstanceConfig.levelTicks();
        int ticks = IntoxicationRules.afterDrink(remaining(player), steps, levelTicks);
        if (IntoxicationRules.level(ticks, levelTicks) >= IntoxicationRules.MAX_LEVEL) {
            // Malaise : vue noire 5 s, lenteur forte 30 s, puis retour au palier 4.
            player.addEffect(new MobEffectInstance(SubstanceRegistry.BLACKOUT.get(), BLACKOUT_TICKS, 0, false, false,
                    false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STUPOR_TICKS, 3));
            ticks = 4 * levelTicks;
        }
        set(player, ticks);
    }

    /** Un café : un palier de moins. */
    public static void coffee(ServerPlayer player) {
        set(player, IntoxicationRules.afterCoffee(remaining(player), SubstanceConfig.levelTicks()));
    }

    /** Pose l'ivresse : l'effet, son palier et l'attribut que les autres joueurs lisent. */
    public static void set(ServerPlayer player, int ticks) {
        int level = IntoxicationRules.level(ticks, SubstanceConfig.levelTicks());
        player.removeEffect(SubstanceRegistry.DRUNK.get());
        if (level > 0) {
            player.addEffect(new MobEffectInstance(SubstanceRegistry.DRUNK.get(), ticks, level - 1, false, false, true));
        } else {
            player.removeEffect(MobEffects.CONFUSION);
        }
        publish(player, level);
    }

    /** Chaque tic : le palier suit le temps restant, et la nausée tient tant qu'on est au palier 4. */
    static void tick(ServerPlayer player) {
        MobEffectInstance effect = player.getEffect(SubstanceRegistry.DRUNK.get());
        int level = effect == null ? 0 : IntoxicationRules.level(effect.getDuration(), SubstanceConfig.levelTicks());
        if (effect != null && effect.getAmplifier() != level - 1) {
            set(player, effect.getDuration());
        }
        publish(player, level);
        if (level >= 4 && player.tickCount % 40 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, NAUSEA_TICKS, 0, false, false, true));
        }
    }

    /** L'attribut synchronisé : c'est lui qui fait tanguer le personnage chez les autres. */
    private static void publish(ServerPlayer player, int level) {
        AttributeInstance attribute = player.getAttribute(SubstanceRegistry.DRUNKENNESS.get());
        if (attribute != null && attribute.getBaseValue() != level) {
            attribute.setBaseValue(level);
        }
    }
}
