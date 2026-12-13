package dev.oneforallsurvival.hospital.ward;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Le « bip » d'un moniteur ou d'une unité de tête de lit en marche : un son du jeu, discret, une fois par seconde. */
public final class MonitorBeep {

    /** Tics entre deux bips. */
    public static final int PERIOD = 20;

    private MonitorBeep() {}

    static void play(ServerLevel level, BlockPos monitor) {
        level.playSound(null, monitor, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.25f, 1.6f);
    }
}
