package dev.oneforallsurvival.phone.photo;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Les gestes de photos rejoués par le serveur (lot T4, tâche 3). D'abord les contrôles de {@link PhoneService#held}
 * (vrai joueur, session de ce numéro, même téléphone dans la même main), puis le verrou et la batterie : sinon rien
 * n'est envoyé et l'envoi en cours de ce joueur est jeté. Prendre une photo ne demande pas de réseau.
 *
 * <p>Un envoi : {@code BEGIN} vérifie la place (quota du joueur et du serveur) avant de rien réserver ; les morceaux
 * passent par {@link PhotoUploads} (ordre, tailles exactes) ; à {@code END}, {@link PhotoStore#store} juge l'image
 * (marqueurs, dimensions, quota, frein) et la range ; la réponse finale arrive au tic où l'écriture est publiée. Un
 * envoi qui ne reçoit aucun morceau pendant {@value PhotoUploads#TIMEOUT_TICKS} tics, ou dont le joueur part, change
 * de dimension ou dont le serveur s'arrête, est jeté. Aucune image ni aucun UUID de titulaire dans un journal.
 */
public final class PhotoActions {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final PhotoUploads UPLOADS = new PhotoUploads(() -> PhotoStore.limits().maxBytes());

    private PhotoActions() {}

    /** Les envois en cours (essais). */
    static PhotoUploads uploads() {
        return UPLOADS;
    }

    /** Les envois en cours (essais de développement). */
    public static int uploadsInProgress() {
        return UPLOADS.inProgress();
    }

    /** Ce joueur a-t-il un envoi en cours ? (essais de développement) */
    public static boolean uploading(UUID player) {
        return UPLOADS.pending(player).isPresent();
    }

    /** Les octets que l'envoi en cours de ce joueur retient, zéro s'il n'en a pas (essais de développement). */
    public static long uploadReservedBytes(UUID player) {
        return UPLOADS.pending(player).map(PhotoUploads.Pending::bytes).orElse(0);
    }

    /** Les octets réservés par les envois en cours (essais de développement). */
    public static long uploadsReservedBytes() {
        return UPLOADS.reservedBytes();
    }

    /** Jette tous les envois en cours (essais, arrêt). */
    public static void reset() {
        UPLOADS.clear();
    }

    // ---------------------------------------------------------------------------------------------
    // Les gestes
    // ---------------------------------------------------------------------------------------------

    public static void act(ServerPlayer player, PhoneMediaUploadPacket packet) {
        // Un faux joueur (déployeur, mod) n'a ni téléphone ni envoi ; il ne doit pas non plus jeter celui d'un vrai
        // joueur dont il porte l'identifiant.
        if (player instanceof FakePlayer) {
            return;
        }
        UUID who = player.getUUID();
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            UPLOADS.drop(who);
            return;
        }
        PhoneService.Held held = found.get();
        if (!held.unlocked() || PhoneItem.stored(held.phone()) <= 0) {
            UPLOADS.drop(who);
            return;
        }
        long tick = player.server.getTickCount();
        switch (packet.part()) {
            case BEGIN -> begin(player, packet, tick);
            case CHUNK -> {
                PhotoUploads.Result result = UPLOADS.chunk(who, packet.upload(), packet.index(), packet.data(), tick);
                if (result != PhotoUploads.Result.OK) {
                    reply(player, packet.upload(), Outcome.INVALID, null);
                }
            }
            case END -> end(player, held, packet);
            case CANCEL -> UPLOADS.cancel(who, packet.upload());
        }
    }

    private static void begin(ServerPlayer player, PhoneMediaUploadPacket packet, long tick) {
        Limits limits = PhotoStore.limits();
        PhotoIndex.Room room = PhotoStore.engine(player.server).index().room(player.getUUID(), limits.perPlayer(),
                limits.serverMax());
        if (room != PhotoIndex.Room.YES) {
            reply(player, packet.upload(), room == PhotoIndex.Room.PLAYER_FULL ? Outcome.PLAYER_FULL
                    : Outcome.SERVER_FULL, null);
            return;
        }
        if (UPLOADS.begin(player.getUUID(), packet.upload(), packet.bytes(), packet.total(), packet.selfie(), tick)
                .isEmpty()) {
            reply(player, packet.upload(), Outcome.INVALID, null);
        }
    }

    private static void end(ServerPlayer player, PhoneService.Held held, PhoneMediaUploadPacket packet) {
        UUID who = player.getUUID();
        boolean selfie = UPLOADS.pending(who).map(PhotoUploads.Pending::selfie).orElse(false);
        Optional<byte[]> image = UPLOADS.end(who, packet.upload());
        if (image.isEmpty()) {
            reply(player, packet.upload(), Outcome.INVALID, null);
            return;
        }
        int upload = packet.upload();
        MinecraftServer server = player.server;
        PhotoStore.Stored stored = PhotoStore.store(player, held.session().phoneId(), image.get(), selfie,
                done -> finish(server, who, upload, done));
        if (stored.outcome() != Outcome.STORED) {
            reply(player, upload, stored.outcome(), null);
        }
    }

    /** Le résultat final d'une écriture, publié au tic suivant : dit au joueur s'il est encore là. */
    private static void finish(MinecraftServer server, UUID who, int upload, PhotoStore.Stored done) {
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        if (player != null) {
            reply(player, upload, done.outcome(), done.outcome() == Outcome.STORED ? done.id() : null);
        }
    }

    static void reply(ServerPlayer player, int upload, Outcome outcome, @Nullable UUID photo) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                PhoneMediaStatePacket.outcome(upload, outcome, photo));
    }

    // ---------------------------------------------------------------------------------------------
    // Évènements
    // ---------------------------------------------------------------------------------------------

    /** Les envois restés sans morceau depuis 30 s sont jetés, et leur joueur prévenu. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || UPLOADS.inProgress() == 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (PhotoUploads.Dropped dropped : UPLOADS.expired(server.getTickCount())) {
            ServerPlayer player = server.getPlayerList().getPlayer(dropped.player());
            if (player != null) {
                LOGGER.info("Photo : envoi de {} abandonne (30 s sans morceau)", player.getGameProfile().getName());
                reply(player, dropped.upload(), Outcome.INVALID, null);
            }
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UPLOADS.drop(event.getEntity().getUUID());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        UPLOADS.drop(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        UPLOADS.clear();
    }
}
