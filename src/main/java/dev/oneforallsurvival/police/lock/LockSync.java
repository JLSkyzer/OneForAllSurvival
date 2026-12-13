package dev.oneforallsurvival.police.lock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** L'envoi des serrures aux clients (tâche 3). */
public final class LockSync {

    private LockSync() {}

    static void changed(ServerLevel level, BlockPos pos) {
    }
}
