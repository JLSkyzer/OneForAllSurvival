package dev.oneforallsurvival.smoking;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Le nuage soufflé devant un fumeur : des particules envoyées par le serveur, donc vues de tous les joueurs proches. */
public final class SmokeClouds {

    private SmokeClouds() {}

    public static void exhale(ServerPlayer player, int drawnTicks) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        Vec3 look = player.getLookAngle();
        Vec3 mouth = player.getEyePosition().add(look.scale(0.35D)).add(0.0D, -0.14D, 0.0D);
        int size = SmokingRules.cloudSize(drawnTicks);
        double spread = 0.012D + 0.0006D * size;
        for (int i = 0; i < size; i++) {
            Vec3 speed = look.scale(0.04D + random.nextDouble() * 0.09D).add(random.nextGaussian() * spread,
                    random.nextGaussian() * spread, random.nextGaussian() * spread);
            // Nombre 0 : une seule particule, dont les « décalages » sont la vitesse.
            level.sendParticles(SmokingRegistry.SMOKE_PUFF.get(), mouth.x, mouth.y, mouth.z, 0, speed.x, speed.y,
                    speed.z, 1.0D);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.7F, 0.8F);
    }
}
