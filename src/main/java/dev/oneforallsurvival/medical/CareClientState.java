package dev.oneforallsurvival.medical;

import javax.annotation.Nullable;

/**
 * Ce que le client a reçu du soin ciblé : la dernière ouverture et le dernier avancement. Simple dépôt, sans classe du
 * client, que l'écran de soin (tâche 4) lit ; rien n'y est cru par le serveur.
 */
public final class CareClientState {

    @Nullable
    private static volatile CarePackets.Open lastOpen;
    @Nullable
    private static volatile CarePackets.Progress lastProgress;

    private CareClientState() {}

    static void open(CarePackets.Open packet) {
        lastOpen = packet;
    }

    static void progress(CarePackets.Progress packet) {
        lastProgress = packet;
    }

    @Nullable
    public static CarePackets.Open lastOpen() {
        return lastOpen;
    }

    @Nullable
    public static CarePackets.Progress lastProgress() {
        return lastProgress;
    }
}
