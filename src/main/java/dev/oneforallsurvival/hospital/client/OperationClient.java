package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.hospital.surgery.OperationPackets;

/**
 * Ce que le client retient de l'opération (lot M5, tâche 9) : la dernière proposition reçue, la dernière fiche et le
 * dernier geste. Les écrans (consentement, fiche, écran noir) sont ceux de la tâche 10, qui les ouvre d'ici.
 */
public final class OperationClient {

    private static OperationPackets.Offer offer;
    private static OperationPackets.State state;
    private static OperationPackets.Step step;

    private OperationClient() {}

    public static void offer(OperationPackets.Offer packet) {
        offer = packet.seconds() > 0 ? packet : null;
    }

    public static void state(OperationPackets.State packet) {
        state = packet.active() ? packet : null;
    }

    public static void step(OperationPackets.Step packet) {
        step = packet;
    }

    public static OperationPackets.Offer offer() {
        return offer;
    }

    public static OperationPackets.State state() {
        return state;
    }

    public static OperationPackets.Step step() {
        return step;
    }
}
