package dev.oneforallsurvival.phone.call;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.call.CallBook.Call;
import dev.oneforallsurvival.phone.voice.VoiceActivity;
import com.mojang.authlib.properties.Property;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * Le relevé de pose d'un appel en FaceTime (lot T4, tâche 8) : à chaque période ({@link PhoneConfig#facetimePosePeriod}),
 * le serveur lit la tête du joueur dont la caméra est allumée et l'envoie à <b>l'autre bout seulement</b>
 * ({@link PhoneFaceTimePacket}), pourvu que l'appel soit décroché et ne soit pas une urgence. Le profil de skin part une
 * fois par caméra allumée, puis seules les poses qui changent. Jamais la position, jamais le monde autour.
 *
 * <p>La partie pure ({@link #read}, {@link Sent}) se juge sans serveur ; {@link #tick} fait le lien avec les appels. Fil du
 * serveur seulement ; aucune pose, aucun nom ni aucun profil dans un journal.
 */
public final class FaceTimePoses {

    /** Limite du lacet de la tête par rapport au corps, comme le jeu la tient (degrés). */
    public static final int MAX_RELATIVE_YAW = 75;

    /** La tête d'un joueur telle qu'elle est envoyée : angles entiers (un degré suffit à l'œil) et « parle ». */
    public record Pose(int yaw, int pitch, boolean talking) {}

    /** Qui est montré dans quel appel. */
    record Key(int callId, UUID shown) {

        @Override
        public String toString() {
            return "Key[callId=" + callId + "]";
        }
    }

    private static final Sent SENT = new Sent();

    private FaceTimePoses() {}

    /**
     * La pose à envoyer : lacet de la tête relatif au corps (ramené entre -180 et 180 puis limité à
     * {@value #MAX_RELATIVE_YAW}), tangage limité à ±90, arrondis au degré. Ce qui n'est pas un nombre vaut 0.
     */
    public static Pose read(float bodyYaw, float headYaw, float pitch, boolean talking) {
        float relative = Mth.wrapDegrees(headYaw - bodyYaw);
        if (Float.isNaN(relative) || Float.isInfinite(relative)) {
            relative = 0f;
        }
        float tilt = Float.isNaN(pitch) || Float.isInfinite(pitch) ? 0f : pitch;
        int yaw = Math.round(Math.max(-MAX_RELATIVE_YAW, Math.min(MAX_RELATIVE_YAW, relative)));
        int tiltDegrees = Math.round(Math.max(-PhoneFaceTimePacket.MAX_PITCH,
                Math.min(PhoneFaceTimePacket.MAX_PITCH, tilt)));
        return new Pose(yaw, tiltDegrees, talking);
    }

    /**
     * Ce qui a déjà été envoyé pour chaque (appel, joueur montré) : le profil une fois, la dernière pose et son tic.
     * Pur : le tic est donné. Mémoire bornée par les appels en FaceTime ({@link #retainOnly}).
     */
    static final class Sent {

        private record Last(Pose pose, long tick) {}

        private final Map<Key, Last> last = new HashMap<>();
        private final Set<Key> profiled = new HashSet<>();

        /** Vrai une seule fois par caméra allumée : le profil doit partir. */
        boolean needsProfile(Key key) {
            return profiled.add(key);
        }

        /**
         * La pose à envoyer à ce tic, s'il y en a une : la première, ou une pose qui diffère de la dernière envoyée
         * quand une période au moins a passé depuis cet envoi.
         */
        Optional<Pose> due(Key key, Pose pose, long tick, int period) {
            Last previous = last.get(key);
            if (previous != null && (pose.equals(previous.pose()) || tick - previous.tick() < period)) {
                return Optional.empty();
            }
            last.put(key, new Last(pose, tick));
            return Optional.of(pose);
        }

        /** Ne garde que ceux-là : un appel fini ou une caméra éteinte est oublié (le profil repartira si elle revient). */
        void retainOnly(Set<Key> live) {
            last.keySet().retainAll(live);
            profiled.retainAll(live);
        }

        int size() {
            return Math.max(last.size(), profiled.size());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tic
    // ---------------------------------------------------------------------------------------------

    /** À chaque tic serveur : les profils et les poses dus, seulement à l'autre bout des appels en FaceTime. */
    static void tick(MinecraftServer server) {
        Set<Key> live = new HashSet<>();
        long tick = server.getTickCount();
        for (Call call : CallService.calls()) {
            if (call.state() != CallBook.State.ACTIVE || !call.anyCamera()
                    || CallService.emergency(call.id()).isPresent()) {
                continue;
            }
            share(server, call, call.caller(), call.callee(), call.callerCamera(), call.callerMuted(), live, tick);
            share(server, call, call.callee(), call.caller(), call.calleeCamera(), call.calleeMuted(), live, tick);
        }
        SENT.retainOnly(live);
    }

    private static void share(MinecraftServer server, Call call, CallBook.Party shownParty, CallBook.Party viewerParty,
            boolean camera, boolean muted, Set<Key> live, long tick) {
        if (!camera) {
            return;
        }
        ServerPlayer shown = server.getPlayerList().getPlayer(shownParty.player());
        ServerPlayer viewer = server.getPlayerList().getPlayer(viewerParty.player());
        if (shown == null || viewer == null || shown == viewer || viewer instanceof FakePlayer
                || viewer.connection == null) {
            return;
        }
        Key key = new Key(call.id(), shown.getUUID());
        live.add(key);
        if (SENT.needsProfile(key)) {
            send(viewer, PhoneFaceTimePacket.profile(call.id(), shown.getGameProfile().getName(), textures(shown)));
        }
        boolean talking = !muted && VoiceActivity.talking(shown.getUUID());
        Pose pose = read(shown.yBodyRot, shown.getYHeadRot(), shown.getXRot(), talking);
        SENT.due(key, pose, tick, PhoneConfig.facetimePosePeriod()).ifPresent(p ->
                send(viewer, PhoneFaceTimePacket.pose(call.id(), p.yaw(), p.pitch(), p.talking())));
    }

    /** Les propriétés « textures » du profil du joueur montré (la skin telle que le serveur la connaît). */
    private static List<PhoneFaceTimePacket.Property> textures(ServerPlayer shown) {
        List<PhoneFaceTimePacket.Property> out = new ArrayList<>();
        for (Property property : shown.getGameProfile().getProperties().get("textures")) {
            out.add(new PhoneFaceTimePacket.Property(property.getName(), property.getValue(), property.getSignature()));
        }
        return out;
    }

    private static void send(ServerPlayer viewer, PhoneFaceTimePacket packet) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), packet);
    }

    /** Oublie tout ; arrêt du serveur et essais. */
    static void clear() {
        SENT.retainOnly(Set.of());
    }
}
