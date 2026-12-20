package dev.oneforallsurvival.phone.call;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.call.CallBook.Call;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * Le relais de la caméra d'appel : l'image que le joueur dont la caméra est allumée envoie va à l'autre bout de
 * <b>son</b> appel, rien d'autre. Le serveur ne croit rien du client : il revérifie l'appel (décroché, ordinaire, jamais une
 * urgence), la caméra allumée de l'expéditeur, le réglage {@code callWorldAllowed}, l'image (JPEG lisible, au plus
 * {@code callWorldFrameMaxBytes} octets, au plus {@code callWorldWidth} x {@code callWorldHeight}) et le frein par joueur
 * ({@code callWorldBytesPerSecond}, {@code callWorldFps} images par seconde, avec une marge d'une image). Rien n'est
 * gardé, écrit ni journalisé ; l'état de vie privée du téléphone ({@code PhonePrivacy}) n'est pas touché : le paquet ne
 * porte ni identifiant de téléphone, ni carte, ni nom.
 */
public final class CallFrames {

    private static final CallFrameRules BUDGET = new CallFrameRules();

    private CallFrames() {}

    /** Pourquoi une image n'est pas relayée (essais) ; {@link #RELAYED} quand elle part. */
    public enum Verdict { RELAYED, FORBIDDEN, NO_CALL, NO_CAMERA, BAD_IMAGE, TOO_FAST, NO_PEER }

    /** Le relais, avec le verdict (essais et paquet). */
    public static Verdict relay(ServerPlayer sender, PhoneCallFrameUpPacket packet) {
        return relay(sender, packet, System.nanoTime() / 1_000_000L);
    }

    static Verdict relay(ServerPlayer sender, PhoneCallFrameUpPacket packet, long nowMillis) {
        if (sender instanceof FakePlayer || sender.connection == null || !PhoneConfig.callWorldAllowed()) {
            return Verdict.FORBIDDEN;
        }
        Optional<Call> found = CallService.callOf(sender);
        if (found.isEmpty() || found.get().id() != packet.callId() || found.get().state() != CallBook.State.ACTIVE
                || CallService.emergency(found.get().id()).isPresent()) {
            return Verdict.NO_CALL;
        }
        Call call = found.get();
        if (!call.cameraOf(sender.getUUID())) {
            return Verdict.NO_CAMERA;
        }
        int maxBytes = PhoneConfig.callWorldFrameMaxBytes();
        int maxWidth = PhoneConfig.callWorldWidth();
        int maxHeight = PhoneConfig.callWorldHeight();
        if (PhotoRules.check(packet.jpeg(), maxBytes, maxWidth, maxHeight) != PhotoRules.Check.OK) {
            return Verdict.BAD_IMAGE;
        }
        Optional<CallBook.Party> other = call.otherOf(sender.getUUID());
        ServerPlayer viewer = other.map(p -> sender.server.getPlayerList().getPlayer(p.player())).orElse(null);
        if (viewer == null || viewer == sender || viewer instanceof FakePlayer || viewer.connection == null) {
            return Verdict.NO_PEER;
        }
        // Une marge d'une image sur la cadence : deux images arrivées à la suite d'un retard du réseau ne sont pas jetées.
        if (!BUDGET.allow(sender.getUUID(), nowMillis, packet.jpeg().length, PhoneConfig.callWorldBytesPerSecond(),
                PhoneConfig.callWorldFps() + 1)) {
            return Verdict.TOO_FAST;
        }
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new PhoneCallFrameDownPacket(call.id(), packet.width(), packet.height(), packet.jpeg()));
        return Verdict.RELAYED;
    }

    /** Oublie le frein des joueurs qui n'ont rien envoyé depuis une seconde (chaque relevé des appels). */
    public static void purge() {
        BUDGET.purge(System.nanoTime() / 1_000_000L);
    }

    /** Oublie le frein d'un joueur parti. */
    public static void forget(java.util.UUID player) {
        BUDGET.forget(player);
    }

    /** Oublie tout (arrêt du serveur, essais). */
    public static void clear() {
        BUDGET.clear();
    }
}
