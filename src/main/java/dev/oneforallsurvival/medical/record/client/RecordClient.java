package dev.oneforallsurvival.medical.record.client;

import dev.oneforallsurvival.medical.record.RecordPackets;
import dev.oneforallsurvival.medical.record.RecordSnapshot;
import net.minecraft.client.Minecraft;

/** Le côté client du dossier : ouvre l'écran du médecin ou la lecture d'une copie, et le tient à jour. */
public final class RecordClient {

    private RecordClient() {}

    public static void open(RecordPackets.Open packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RecordScreen screen && screen.shows(packet.patient())) {
            screen.update(packet);
        } else if (!packet.refresh()) {
            // Une page qui arrive après la fermeture de l'écran ne le rouvre pas.
            mc.setScreen(new RecordScreen(packet));
        }
    }

    public static void notice(RecordPackets.Notice packet) {
        if (Minecraft.getInstance().screen instanceof RecordScreen screen && screen.shows(packet.patient())) {
            screen.notice(packet.key());
        }
    }

    public static void read(RecordSnapshot copy) {
        Minecraft.getInstance().setScreen(new RecordScreen(copy));
    }
}
