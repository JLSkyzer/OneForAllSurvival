package dev.oneforallsurvival.smoking;

import java.util.Arrays;
import java.util.stream.LongStream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Le seuil d'excès commun (feature 128) : chaque bouffée se note sur le joueur ; au-delà du seuil, la nausée de
 * Minecraft (vue qui ondule, aucun dégât, le lait l'enlève). Rien n'est gardé au-delà de deux minutes.
 */
public final class SmokingExcess {

    private static final String KEY = "oneforallsurvival_puffs";

    private SmokingExcess() {}

    /** Note une bouffée et pose la nausée s'il le faut. */
    public static void record(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long[] puffs = append(player.getPersistentData().getLongArray(KEY), now);
        player.getPersistentData().putLongArray(KEY, puffs);
        MobEffectInstance running = player.getEffect(MobEffects.CONFUSION);
        int current = running == null ? 0 : running.getDuration();
        int nausea = SmokingRules.nausea(puffs.length, current);
        if (nausea > current) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, nausea));
        }
    }

    /** Les bouffées encore dans la fenêtre, plus celle de {@code now}. Une date future (horloge changée) est oubliée. */
    static long[] append(long[] puffs, long now) {
        return LongStream.concat(
                        Arrays.stream(puffs).filter(t -> t <= now && now - t < SmokingRules.EXCESS_WINDOW_TICKS),
                        LongStream.of(now))
                .toArray();
    }
}
