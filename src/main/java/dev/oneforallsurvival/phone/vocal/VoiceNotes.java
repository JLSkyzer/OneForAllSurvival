package dev.oneforallsurvival.phone.vocal;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.message.Extra;
import dev.oneforallsurvival.phone.message.MessageActions;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoServing;
import dev.oneforallsurvival.phone.photo.PhotoUploads;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Les messages vocaux côté serveur. Un vocal part par morceaux ({@link PhoneVoiceNotePacket}) vers un numéro : à la fin,
 * le serveur juge le fichier ({@link VoiceNoteCodec#check} : taille {@code voiceNoteMaxBytes}, durée
 * {@code voiceNoteMaxSeconds}, forme exacte), réserve la place ({@code voiceNoteStoreMaxMb}), l'écrit hors du fil du
 * serveur, puis envoie le message ({@link MessageService#sendExtra} : même frein, même trajet, mêmes antennes que
 * Messages). Un message refusé ou non rangé retire le fichier.
 *
 * <p>Vie privée, comme les photos : un vocal ne s'écoute que par la session d'un téléphone dont la carte SIM le cite
 * dans un de ses fils ({@link PhoneMessages#citesVoice}) ; tout refus répond « introuvable ». Le numéro du correspondant
 * est lu à l'ouverture de l'envoi, jamais ajouté après coup. Pas d'accès de l'équipe (aucune commande ne lit un vocal).
 * Les fichiers qu'aucun message ne cite, vieux de plus de cinq minutes, sont balayés au démarrage puis toutes les
 * trente minutes. Aucun octet ni numéro dans un journal.
 */
public final class VoiceNotes {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String MESSAGE = MessageService.MESSAGE;
    /** Morceaux servis au plus par joueur et par tic. */
    public static final int CHUNKS_PER_TICK = 4;
    private static final long SWEEP_PERIOD_TICKS = 36_000L;
    private static final long SWEEP_GRACE_MILLIS = 5L * 60_000L;

    private static final PhotoUploads UPLOADS = new PhotoUploads(PhoneConfig::voiceNoteMaxBytes);
    private static final PhotoServing SERVING = new PhotoServing();
    private static final Map<UUID, String> NUMBERS = new HashMap<>();

    private static MinecraftServer owner;
    private static VoiceNoteStore store;
    private static ExecutorService executor;
    @Nullable private static Path directoryOverride;

    private VoiceNotes() {}

    /** Inscrit les évènements sur {@code bus} (le bus de Forge pour le mod). */
    public static void register(IEventBus bus) {
        bus.addListener(VoiceNotes::onServerTick);
        bus.addListener(VoiceNotes::onLoggedOut);
        bus.addListener(VoiceNotes::onChangedDimension);
        bus.addListener(VoiceNotes::onServerStopping);
        bus.addListener(VoiceNotes::onServerStarted);
    }

    /** Pour les essais : un autre dossier de fichiers (nul : celui du monde). */
    public static synchronized void useDirectory(@Nullable Path directory) {
        directoryOverride = directory;
        owner = null;
        store = null;
    }

    public static synchronized VoiceNoteStore store(MinecraftServer server) {
        if (store == null || owner != server) {
            Path dir = directoryOverride != null ? directoryOverride
                    : server.getWorldPath(LevelResource.ROOT).resolve("oneforallsurvival").resolve("voicenotes");
            store = new VoiceNoteStore(dir);
            owner = server;
            if (executor == null) {
                executor = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "oneforallsurvival-voicenotes");
                    t.setDaemon(true);
                    return t;
                });
            }
        }
        return store;
    }

    /** Ce vocal a-t-il un fichier ? (sans disque) */
    public static boolean exists(MinecraftServer server, UUID id) {
        return store(server).exists(id);
    }

    /** Jette les envois et demandes en cours (essais, arrêt). */
    public static void reset() {
        UPLOADS.clear();
        SERVING.clear();
        NUMBERS.clear();
    }

    public static boolean uploading(UUID player) {
        return UPLOADS.pending(player).isPresent();
    }

    // ---------------------------------------------------------------------------------------------
    // Les gestes
    // ---------------------------------------------------------------------------------------------

    public static void act(ServerPlayer player, PhoneVoiceNotePacket packet) {
        UUID who = player.getUUID();
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            drop(who);
            return;
        }
        PhoneService.Held held = found.get();
        if (!held.unlocked() || PhoneItem.stored(held.phone()) <= 0) {
            drop(who);
            return;
        }
        switch (packet.part()) {
            case BEGIN -> begin(player, packet);
            case CHUNK -> {
                if (UPLOADS.chunk(who, packet.upload(), packet.index(), packet.data(), player.server.getTickCount())
                        != PhotoUploads.Result.OK) {
                    NUMBERS.remove(who);
                    refuse(player, "", "voice_bad");
                }
            }
            case END -> end(player, held, packet);
            case CANCEL -> {
                UPLOADS.cancel(who, packet.upload());
                NUMBERS.remove(who);
            }
            case FETCH -> fetch(player, held, packet);
        }
    }

    private static void drop(UUID who) {
        UPLOADS.drop(who);
        NUMBERS.remove(who);
    }

    private static void begin(ServerPlayer player, PhoneVoiceNotePacket packet) {
        if (PhoneService.throttle(player)) {
            return;
        }
        UUID who = player.getUUID();
        Optional<String> number = SimNumbers.parse(packet.number());
        if (number.isEmpty()) {
            refuse(player, "", "voice_bad");
            return;
        }
        if (packet.bytes() > PhoneConfig.voiceNoteMaxBytes()) {
            refuse(player, number.get(), "voice_too_big");
            return;
        }
        if (store(player.server).totalBytes() + packet.bytes() > PhoneConfig.voiceNoteStoreMaxBytes()) {
            refuse(player, number.get(), "voice_full");
            return;
        }
        if (UPLOADS.begin(who, packet.upload(), packet.bytes(), packet.total(), false, player.server.getTickCount())
                .isEmpty()) {
            refuse(player, number.get(), "voice_bad");
            return;
        }
        NUMBERS.put(who, number.get());
    }

    private static void end(ServerPlayer player, PhoneService.Held held, PhoneVoiceNotePacket packet) {
        UUID who = player.getUUID();
        String number = NUMBERS.remove(who);
        Optional<byte[]> blob = UPLOADS.end(who, packet.upload());
        if (blob.isEmpty() || number == null) {
            refuse(player, number == null ? "" : number, "voice_bad");
            return;
        }
        VoiceNoteCodec.Check check = VoiceNoteCodec.check(blob.get(), PhoneConfig.voiceNoteMaxBytes(),
                PhoneConfig.voiceNoteMaxSeconds());
        if (check != VoiceNoteCodec.Check.OK) {
            refuse(player, number, check == VoiceNoteCodec.Check.TOO_LONG ? "voice_too_long"
                    : check == VoiceNoteCodec.Check.TOO_BIG ? "voice_too_big" : "voice_bad");
            return;
        }
        MinecraftServer server = player.server;
        VoiceNoteStore files = store(server);
        if (!files.reserve(blob.get().length, PhoneConfig.voiceNoteStoreMaxBytes())) {
            refuse(player, number, "voice_full");
            return;
        }
        UUID id = UUID.randomUUID();
        int millis = VoiceNoteCodec.durationMillis(blob.get());
        int session = packet.session();
        byte[] bytes = blob.get();
        executor.execute(() -> {
            boolean written = files.write(id, bytes);
            server.execute(() -> finish(server, files, who, session, number, id, millis, written));
        });
    }

    /** Sur le fil du serveur, une fois le fichier écrit : envoie le message, ou retire le fichier. */
    private static void finish(MinecraftServer server, VoiceNoteStore files, UUID who, int session, String number,
            UUID id, int millis, boolean written) {
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        if (!written) {
            if (player != null) {
                refuse(player, number, "voice_bad");
            }
            return;
        }
        Optional<PhoneService.Held> held = player == null ? Optional.empty() : PhoneService.held(player, session);
        if (held.isEmpty() || !held.get().unlocked()) {
            files.delete(id);
            return;
        }
        MessageService.Send send = MessageService.sendExtra(player, held.get().phone(),
                held.get().record().airplane(), number, Extra.voice(id, millis));
        boolean stored = send.outcome() == MessageService.Outcome.DELIVERED
                || send.outcome() == MessageService.Outcome.UNDELIVERED;
        if (!stored) {
            files.delete(id);
        }
        Optional<SimCard> line = PhoneSims.line(server, held.get().phone());
        MessageActions.afterSend(player, line, number, send);
    }

    private static void refuse(ServerPlayer player, String number, String key) {
        MessageService.Send send = new MessageService.Send(MessageService.Outcome.BAD_VOICE,
                Component.translatable(MESSAGE + key));
        if (player.connection != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    PhoneMessageStatePacket.outcome(number, send));
        }
    }

    private static void fetch(ServerPlayer player, PhoneService.Held held, PhoneVoiceNotePacket packet) {
        Optional<UUID> voice = packet.voice();
        if (voice.isEmpty()) {
            return;
        }
        UUID id = voice.get();
        UUID who = player.getUUID();
        MinecraftServer server = player.server;
        VoiceNoteStore files = store(server);
        boolean allowed = PhoneSims.line(server, held.phone())
                .filter(card -> PhoneMessages.get(server).citesVoice(card.simId(), id)).isPresent()
                && files.exists(id);
        if (!allowed || !SERVING.request(who, id)) {
            send(player, PhoneVoiceNoteStatePacket.missing(id));
            return;
        }
        executor.execute(() -> {
            byte[] bytes = files.read(id, PhoneConfig.voiceNoteMaxBytes()).orElse(null);
            server.execute(() -> SERVING.deliver(who, id, bytes));
        });
    }

    private static void send(ServerPlayer player, PhoneVoiceNoteStatePacket packet) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    // ---------------------------------------------------------------------------------------------
    // Évènements
    // ---------------------------------------------------------------------------------------------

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
                send(player, st.missing() ? PhoneVoiceNoteStatePacket.missing(st.photo())
                        : PhoneVoiceNoteStatePacket.part(st.photo(), st.index(), st.total(), st.data()));
            }
        }
        if (UPLOADS.inProgress() > 0) {
            for (PhotoUploads.Dropped dropped : UPLOADS.expired(server.getTickCount())) {
                NUMBERS.remove(dropped.player());
                ServerPlayer player = server.getPlayerList().getPlayer(dropped.player());
                if (player != null) {
                    refuse(player, "", "voice_bad");
                }
            }
        }
        if (server.getTickCount() % SWEEP_PERIOD_TICKS == 0) {
            sweep(server);
        }
    }

    /** Retire les fichiers qu'aucun message ne cite et que personne n'est en train d'écrire (cinq minutes de grâce). */
    public static void sweep(MinecraftServer server) {
        VoiceNoteStore files = store(server);
        var cited = PhoneMessages.get(server).referencedVoiceNotes();
        for (UUID id : files.ids()) {
            if (!cited.contains(id) && files.ageMillis(id) > SWEEP_GRACE_MILLIS) {
                executor.execute(() -> files.delete(id));
            }
        }
    }

    public static void onServerStarted(ServerStartedEvent event) {
        sweep(event.getServer());
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        drop(event.getEntity().getUUID());
        SERVING.drop(event.getEntity().getUUID());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        drop(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        reset();
        synchronized (VoiceNotes.class) {
            store = null;
            owner = null;
        }
    }
}
