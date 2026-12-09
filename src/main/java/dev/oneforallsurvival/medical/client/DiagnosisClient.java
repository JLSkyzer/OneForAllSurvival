package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.DiagnosisPacket;
import net.minecraft.client.Minecraft;

/** Côté client : la fiche reçue du stéthoscope s'ouvre en lecture seule (lot M2, tâche 7). */
public final class DiagnosisClient {

    private DiagnosisClient() {}

    /** Ouvre la fiche (fil du client). Une fiche déjà ouverte est remplacée. */
    public static void open(DiagnosisPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new DiagnosisScreen(packet));
    }
}
