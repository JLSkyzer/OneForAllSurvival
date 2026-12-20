package dev.oneforallsurvival.phone.photo;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Les gestes de photos rejoués par le serveur (lot T4, tâches 3 et 4). D'abord les contrôles de
 * {@link PhoneService#held} (vrai joueur, session de ce numéro, même téléphone dans la même main), puis le verrou et la
 * batterie : sinon rien n'est envoyé et l'envoi en cours de ce joueur est jeté. Prendre une photo ne demande pas de
 * réseau.
 *
 * <p>Un envoi : {@code BEGIN} vérifie la place (quota du joueur et du serveur, galerie du téléphone) avant de rien
 * réserver ; les morceaux passent par {@link PhotoUploads} (ordre, tailles exactes) ; à {@code END},
 * {@link PhotoStore#store} juge l'image (marqueurs, dimensions, quota, frein) et la range, la galerie du téléphone la
 * cite ; la réponse finale arrive au tic où l'écriture est publiée. Un envoi qui ne reçoit aucun morceau pendant
 * {@value PhotoUploads#TIMEOUT_TICKS} tics, ou dont le joueur part, change de dimension ou dont le serveur s'arrête,
 * est jeté.
 *
 * <p>La lecture : {@code FETCH} demande une image ; {@link PhotoAccess#maySee} juge le droit ; l'image se lit sur le fil
 * des entrées-sorties et part en morceaux, un par tic, une image à la fois par joueur ({@link PhotoServing}). Tout
 * refus répond « introuvable » ({@link PhoneMediaStatePacket.Kind#MISSING}), le même pour une photo inconnue. Aucune
 * image ni aucun UUID de titulaire dans un journal.
 */
public final class PhotoActions {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Morceaux (30 000 octets) servis au plus par joueur et par tic : 120 Ko par tic, 2,4 Mo/s au plus. */
    public static final int CHUNKS_PER_TICK = 4;
    private static final PhotoUploads UPLOADS = new PhotoUploads(() -> PhotoStore.limits().maxBytes(),
            () -> PhotoStore.videoLimits().maxBytes());
    private static final PhotoServing SERVING = new PhotoServing();
    private static boolean installed;

    private PhotoActions() {}

    /**
     * Branche les galeries au balayage (elles citent les photos qui doivent vivre) et le retrait par l'équipe aux
     * clients et aux galeries. Une seule fois, au démarrage du mod.
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        PhotoStore.addReferenceSource(server -> PhoneGallery.get(server).referenced());
        // Une photo citée par un message envoyé ou reçu vit tant que le fil la garde (lot T4, tâche 7).
        PhotoStore.addReferenceSource(server -> PhoneMessages.get(server).referencedPhotos());
        PhotoRemovals.addListener(PhotoActions::onPhotoRemoved);
        // Écho : ses publications citent des photos et perdent celles que l'équipe retire (lot T5).
        dev.oneforallsurvival.phone.echo.EchoService.install();
    }

    /** Ce joueur a-t-il un envoi en cours ? (essais de développement) */
    public static boolean uploading(UUID player) {
        return UPLOADS.pending(player).isPresent();
    }

    /** Les octets que l'envoi en cours de ce joueur retient, zéro s'il n'en a pas (essais de développement). */
    public static long uploadReservedBytes(UUID player) {
        return UPLOADS.pending(player).map(PhotoUploads.Pending::bytes).orElse(0);
    }

    /** Les demandes d'image en attente de ce joueur (essais de développement). */
    public static int servingQueued(UUID player) {
        return SERVING.queued(player);
    }

    /** Jette tous les envois et toutes les demandes en cours (essais, arrêt). */
    public static void reset() {
        UPLOADS.clear();
        SERVING.clear();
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
            case BEGIN -> begin(player, held, packet, tick);
            case CHUNK -> {
                PhotoUploads.Result result = UPLOADS.chunk(who, packet.upload(), packet.index(), packet.data(), tick);
                if (result != PhotoUploads.Result.OK) {
                    reply(player, packet.upload(), Outcome.INVALID, null);
                }
            }
            case END -> end(player, held, packet);
            case CANCEL -> UPLOADS.cancel(who, packet.upload());
            case LIST -> sendGallery(player, held.session().phoneId());
            case FETCH -> fetch(player, held.session(), packet);
            case DELETE -> {
                if (!PhoneService.throttle(player)) {
                    delete(player, held.session(), packet);
                }
            }
            case SAVE -> {
                if (!PhoneService.throttle(player)) {
                    save(player, held.session(), packet);
                }
            }
        }
    }

    private static void begin(ServerPlayer player, PhoneService.Held held, PhoneMediaUploadPacket packet, long tick) {
        Limits limits = PhotoStore.limits();
        PhotoIndex.Room room = packet.video() ? PhotoStore.engine(player.server).videoRoom(player.getUUID())
                : PhotoStore.engine(player.server).index().room(player.getUUID(), limits.perPlayer(),
                        limits.serverMax());
        if (room != PhotoIndex.Room.YES) {
            reply(player, packet.upload(), room == PhotoIndex.Room.PLAYER_FULL ? Outcome.PLAYER_FULL
                    : Outcome.SERVER_FULL, null);
            return;
        }
        // La galerie pleine se dit comme la mémoire pleine : la photo n'aurait nulle part où vivre.
        if (galleryFull(player.server, held.session().phoneId())) {
            reply(player, packet.upload(), Outcome.PLAYER_FULL, null);
            return;
        }
        if (UPLOADS.begin(player.getUUID(), packet.upload(), packet.bytes(), packet.total(), packet.selfie(),
                packet.video(), tick).isEmpty()) {
            reply(player, packet.upload(), Outcome.INVALID, null);
        }
    }

    private static void end(ServerPlayer player, PhoneService.Held held, PhoneMediaUploadPacket packet) {
        UUID who = player.getUUID();
        boolean selfie = UPLOADS.pending(who).map(PhotoUploads.Pending::selfie).orElse(false);
        boolean video = UPLOADS.pending(who).map(PhotoUploads.Pending::video).orElse(false);
        Optional<byte[]> image = UPLOADS.end(who, packet.upload());
        if (image.isEmpty()) {
            reply(player, packet.upload(), Outcome.INVALID, null);
            return;
        }
        int upload = packet.upload();
        MinecraftServer server = player.server;
        UUID phoneId = held.session().phoneId();
        if (galleryFull(server, phoneId)) {
            reply(player, upload, Outcome.PLAYER_FULL, null);
            return;
        }
        PhotoStore.Stored stored = video
                ? PhotoStore.storeVideo(player, phoneId, image.get(), selfie,
                        done -> finish(server, who, phoneId, upload, done))
                : PhotoStore.store(player, phoneId, image.get(), selfie,
                        done -> finish(server, who, phoneId, upload, done));
        if (stored.outcome() != Outcome.STORED) {
            reply(player, upload, stored.outcome(), null);
            return;
        }
        // Citée par la galerie du téléphone dès l'acceptation : l'écriture du fichier se publie au tic suivant.
        PhotoIndex.Entry entry = PhotoStore.engine(server).index().get(stored.id()).orElse(null);
        if (entry != null) {
            PhoneGallery.get(server).add(phoneId, new PhotoRef(entry.id(), entry.atMillis(), entry.selfie()));
        }
    }

    private static boolean galleryFull(MinecraftServer server, UUID phoneId) {
        return PhoneGallery.get(server).count(phoneId) >= PhoneConfig.galleryMax();
    }

    /** Le résultat final d'une écriture, publié au tic suivant : dit au joueur s'il est encore là. */
    private static void finish(MinecraftServer server, UUID who, UUID phoneId, int upload, PhotoStore.Stored done) {
        boolean stored = done.outcome() == Outcome.STORED;
        if (!stored && done.id() != null) {
            // L'écriture a échoué : l'index l'a oubliée, la galerie aussi.
            PhoneGallery.get(server).remove(phoneId, done.id());
        }
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        if (player != null) {
            reply(player, upload, done.outcome(), stored ? done.id() : null);
            sendGalleryIfOpen(player, phoneId);
        }
    }

    static void reply(ServerPlayer player, int upload, Outcome outcome, @Nullable UUID photo) {
        send(player, PhoneMediaStatePacket.outcome(upload, outcome, photo));
    }

    // ---------------------------------------------------------------------------------------------
    // La galerie et la lecture
    // ---------------------------------------------------------------------------------------------

    static void send(ServerPlayer player, PhoneMediaStatePacket packet) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    static void sendGallery(ServerPlayer player, UUID phoneId) {
        send(player, PhoneMediaStatePacket.gallery(PhotoAccess.gallery(player.server, phoneId)));
    }

    /** Remet la galerie à jour chez ce joueur si son écran est ouvert sur ce téléphone. */
    private static void sendGalleryIfOpen(ServerPlayer player, UUID phoneId) {
        Optional<PhoneSession> session = PhoneService.session(player.getUUID());
        if (session.isPresent() && session.get().phoneId().equals(phoneId)) {
            sendGallery(player, phoneId);
        }
    }

    private static void fetch(ServerPlayer player, PhoneSession session, PhoneMediaUploadPacket packet) {
        Optional<UUID> photo = packet.photo();
        if (photo.isEmpty()) {
            return;
        }
        if (packet.thumb()) {
            fetchThumb(player, session, photo.get());
            return;
        }
        // Inconnue, retirée, d'un autre ou file pleine : la même réponse, rien ne dit laquelle des raisons.
        if (!PhotoAccess.maySee(player, session, photo.get()) || !serve(player, photo.get())) {
            send(player, PhoneMediaStatePacket.missing(photo.get()));
        }
    }

    /**
     * La vignette d'une photo publiée sur Écho (lot T5), par la même file que les images : {@link
     * dev.oneforallsurvival.phone.echo.EchoService#readThumb} juge le droit. Tout refus répond « introuvable ».
     */
    private static void fetchThumb(ServerPlayer player, PhoneSession session, UUID photo) {
        UUID who = player.getUUID();
        if (!SERVING.request(who, photo, true)) {
            send(player, PhoneMediaStatePacket.thumbMissing(photo));
            return;
        }
        boolean reading = dev.oneforallsurvival.phone.echo.EchoService.readThumb(player, session, photo,
                bytes -> SERVING.deliver(who, photo, true, bytes.orElse(null)));
        if (!reading) {
            SERVING.deliver(who, photo, true, null);
        }
    }

    /**
     * Demande l'image au service des fichiers (hors du fil du serveur) puis la sert par morceaux, un par tic, une image
     * à la fois. Faux si la file de ce joueur est pleine. Le droit de voir est jugé par l'appelant.
     */
    public static boolean serve(ServerPlayer player, UUID photo) {
        UUID who = player.getUUID();
        if (!SERVING.request(who, photo)) {
            return false;
        }
        PhotoStore.read(player.server, photo, bytes -> SERVING.deliver(who, photo, bytes.orElse(null)));
        return true;
    }

    private static void delete(ServerPlayer player, PhoneSession session, PhoneMediaUploadPacket packet) {
        packet.photo().ifPresent(photo -> {
            PhoneGallery.get(player.server).remove(session.phoneId(), photo);
            // Plus citée par ce téléphone : le balayage la supprime si aucune autre galerie ni aucun fil ne la garde.
            sendGallery(player, session.phoneId());
        });
    }

    private static void save(ServerPlayer player, PhoneSession session, PhoneMediaUploadPacket packet) {
        packet.photo().ifPresent(photo -> {
            MinecraftServer server = player.server;
            if (!PhotoAccess.maySee(player, session, photo)) {
                send(player, PhoneMediaStatePacket.missing(photo));
                return;
            }
            PhotoIndex.Entry entry = PhotoStore.engine(server).index().get(photo).orElse(null);
            if (entry == null) {
                send(player, PhoneMediaStatePacket.missing(photo));
                return;
            }
            PhoneGallery.AddResult result = PhoneGallery.get(server).add(session.phoneId(),
                    new PhotoRef(entry.id(), entry.atMillis(), entry.selfie()));
            if (result == PhoneGallery.AddResult.FULL) {
                reply(player, 0, Outcome.PLAYER_FULL, null);
            }
            sendGallery(player, session.phoneId());
        });
    }

    /**
     * Un téléphone effacé perd sa galerie ; ses photos ne sont plus citées par lui (le balayage les supprime si rien
     * d'autre ne les garde).
     */
    public static void onPhoneErased(MinecraftServer server, UUID phoneId) {
        PhoneGallery.get(server).clear(phoneId);
    }

    /**
     * Une photo retirée par l'équipe disparaît de toutes les galeries ; les clients connectés qui la tiennent (reçue en
     * entier, ou dans la galerie du téléphone qu'ils ont ouvert) l'oublient et voient la galerie à jour.
     */
    static void onPhotoRemoved(UUID photo) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        Set<UUID> phones = PhoneGallery.get(server).removeEverywhere(photo);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Optional<PhoneSession> session = PhoneService.session(player.getUUID());
            boolean inGallery = session.isPresent() && phones.contains(session.get().phoneId());
            // Le fil d'une conversation qui la cite : la page et le repli montrent « Photo retirée ».
            boolean inThread = session.isPresent() && PhoneService.held(player, session.get().id())
                    .flatMap(held -> PhoneSims.line(server, held.phone()))
                    .filter(card -> PhoneMessages.get(server).cites(card.simId(), photo)).isPresent();
            if (inGallery || inThread || SERVING.servedTo(player.getUUID(), photo)) {
                send(player, PhoneMediaStatePacket.removed(photo));
            }
            if (inGallery) {
                sendGallery(player, session.get().phoneId());
            }
        }
        SERVING.cancel(photo);
    }

    // ---------------------------------------------------------------------------------------------
    // Évènements
    // ---------------------------------------------------------------------------------------------

    /**
     * Au plus {@link #CHUNKS_PER_TICK} morceaux d'image par joueur et par tic ; les envois restés sans morceau depuis 30 s sont jetés, et leur joueur
     * prévenu.
     */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (UUID who : SERVING.players()) {
            ServerPlayer player = server.getPlayerList().getPlayer(who);
            if (player == null) {
                SERVING.drop(who);
                continue;
            }
            for (int i = 0; i < CHUNKS_PER_TICK; i++) {
                var next = SERVING.next(who);
                if (next.isEmpty()) {
                    break;
                }
                var st = next.get();
                send(player, packet(st));
            }
        }
        if (UPLOADS.inProgress() == 0) {
            return;
        }
        for (PhotoUploads.Dropped dropped : UPLOADS.expired(server.getTickCount())) {
            ServerPlayer player = server.getPlayerList().getPlayer(dropped.player());
            if (player != null) {
                LOGGER.info("Photo : envoi de {} abandonne (30 s sans morceau)", player.getGameProfile().getName());
                reply(player, dropped.upload(), Outcome.INVALID, null);
            }
        }
    }

    private static PhoneMediaStatePacket packet(PhotoServing.Step st) {
        if (st.thumb()) {
            return st.missing() ? PhoneMediaStatePacket.thumbMissing(st.photo())
                    : PhoneMediaStatePacket.thumbPart(st.photo(), st.index(), st.total(), st.data());
        }
        return st.missing() ? PhoneMediaStatePacket.missing(st.photo())
                : PhoneMediaStatePacket.part(st.photo(), st.index(), st.total(), st.data());
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UPLOADS.drop(event.getEntity().getUUID());
        SERVING.drop(event.getEntity().getUUID());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        UPLOADS.drop(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        UPLOADS.clear();
        SERVING.clear();
    }
}
