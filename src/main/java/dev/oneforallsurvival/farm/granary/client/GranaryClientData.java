package dev.oneforallsurvival.farm.granary.client;

import dev.oneforallsurvival.farm.granary.GranaryDataPacket;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

/** La dernière réponse du serveur aux onglets du grenier ouvert. */
public final class GranaryClientData {

    @Nullable
    private static volatile GranaryDataPacket data;

    private GranaryClientData() {}

    public static void accept(GranaryDataPacket packet) {
        data = packet;
    }

    @Nullable
    public static GranaryDataPacket of(BlockPos pos) {
        GranaryDataPacket current = data;
        return current != null && current.pos().equals(pos) ? current : null;
    }

    public static void clear() {
        data = null;
    }
}
