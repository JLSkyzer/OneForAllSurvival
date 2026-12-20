package dev.oneforallsurvival.phone.vocal.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.client.PhotoDownload;
import dev.oneforallsurvival.phone.vocal.PhoneVoiceNotePacket;
import dev.oneforallsurvival.phone.vocal.PhoneVoiceNoteStatePacket;
import dev.oneforallsurvival.phone.vocal.VoiceNoteCodec;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;

/**
 * Ce que le client sait des messages vocaux, en mémoire seulement, oublié à la déconnexion (aucun son n'est écrit sur
 * le disque du client) : les vocaux reçus ({@link #note}, 12 au plus), ceux que le serveur a dit introuvables, le micro
 * ({@link VoiceRecorder}) et la lecture ({@link VoicePlayer}). Fil principal du client seulement ; les fils audio ne
 * font que lire des champs volatils que l'écran relève à chaque tic.
 */
public final class VoiceClient {

    /** Plus court que cela : un appui par erreur, jeté. */
    public static final int MIN_MILLIS = 600;
    private static final int MAX_CACHED = 12;
    private static final int MAX_DOWNLOADS = 4;

    /** Ce qui arrive à l'écran ouvert (la page ou le repli). */
    public interface Listener {
        void voiceReady(UUID voice);

        void voiceMissing(UUID voice);
    }

    /** Ce que donne la fin d'un enregistrement. */
    public enum Stop { SENT, TOO_SHORT, FAILED }

    private static final Map<UUID, byte[]> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, byte[]> eldest) {
            return size() > MAX_CACHED;
        }
    };
    private static final Map<UUID, PhotoDownload> DOWNLOADS = new HashMap<>();
    private static final Set<UUID> MISSING = new LinkedHashSet<>();
    private static final Set<UUID> ASKED = new LinkedHashSet<>();
    @Nullable private static Listener listener;
    @Nullable private static VoiceRecorder recorder;
    @Nullable private static VoicePlayer player;
    @Nullable private static UUID playing;
    private static int nextUpload = 1;

    private VoiceClient() {}

    public static void listen(@Nullable Listener l) {
        listener = l;
    }

    // --- Réception ---------------------------------------------------------------------------------------------------

    public static void accept(PhoneVoiceNoteStatePacket packet) {
        UUID id = packet.voice();
        if (packet.missing()) {
            DOWNLOADS.remove(id);
            ASKED.remove(id);
            MISSING.add(id);
            if (listener != null) {
                listener.voiceMissing(id);
            }
            return;
        }
        PhotoDownload download = DOWNLOADS.get(id);
        if (download == null) {
            if (packet.index() != 0 || DOWNLOADS.size() >= MAX_DOWNLOADS) {
                return;
            }
            download = new PhotoDownload();
            DOWNLOADS.put(id, download);
        }
        PhotoDownload.Result result = download.accept(packet.index(), packet.total(), packet.data());
        if (result == PhotoDownload.Result.BAD) {
            DOWNLOADS.remove(id);
            ASKED.remove(id);
        } else if (result == PhotoDownload.Result.DONE) {
            DOWNLOADS.remove(id);
            ASKED.remove(id);
            byte[] blob = download.image();
            if (blob != null && VoiceNoteCodec.durationMillis(blob) > 0) {
                CACHE.put(id, blob);
                MISSING.remove(id);
                if (listener != null) {
                    listener.voiceReady(id);
                }
            }
        }
    }

    @Nullable
    public static byte[] note(UUID id) {
        return CACHE.get(id);
    }

    public static boolean missing(UUID id) {
        return MISSING.contains(id);
    }

    public static boolean loading(UUID id) {
        return ASKED.contains(id) || DOWNLOADS.containsKey(id);
    }

    /** Demande ce vocal au serveur s'il n'est ni là, ni introuvable, ni déjà demandé. */
    public static void request(int session, UUID id) {
        if (CACHE.containsKey(id) || MISSING.contains(id) || loading(id)) {
            return;
        }
        ASKED.add(id);
        send(PhoneVoiceNotePacket.fetch(session, id));
    }

    // --- Micro ---------------------------------------------------------------------------------------------------------

    /** Commence à enregistrer ; faux si le micro n'est pas disponible. Arrête une lecture en cours. */
    public static boolean startRecording() {
        stopPlayback();
        if (recorder != null) {
            return true;
        }
        recorder = VoiceRecorder.start(PhoneConfig.voiceNoteMaxSeconds());
        return recorder != null;
    }

    public static boolean recording() {
        return recorder != null;
    }

    public static int recordingMillis() {
        return recorder == null ? 0 : recorder.millis();
    }

    public static float recordingLevel() {
        return recorder == null ? 0f : recorder.level();
    }

    /** La durée maximale est atteinte : plus rien n'est capturé, l'envoi reste à faire. */
    public static boolean recordingFull() {
        return recorder != null && recorder.finished();
    }

    /** Arrête et envoie à ce numéro ; trop court : jeté. */
    public static Stop finishRecording(int session, String number) {
        VoiceRecorder r = recorder;
        recorder = null;
        if (r == null) {
            return Stop.FAILED;
        }
        short[] samples = r.stop();
        if (samples.length * 1000L / VoiceNoteCodec.SAMPLE_RATE < MIN_MILLIS) {
            return Stop.TOO_SHORT;
        }
        byte[] blob = VoiceNoteCodec.encode(samples, VoiceNoteCodec.SAMPLE_RATE);
        int upload = nextUpload++;
        send(PhoneVoiceNotePacket.begin(session, upload, blob.length, number));
        int total = (blob.length + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES;
        for (int i = 0; i < total; i++) {
            int from = i * PhotoRules.CHUNK_BYTES;
            int to = Math.min(blob.length, from + PhotoRules.CHUNK_BYTES);
            byte[] part = new byte[to - from];
            System.arraycopy(blob, from, part, 0, part.length);
            send(PhoneVoiceNotePacket.chunk(session, upload, i, total, part));
        }
        send(PhoneVoiceNotePacket.end(session, upload));
        return Stop.SENT;
    }

    public static void cancelRecording() {
        VoiceRecorder r = recorder;
        recorder = null;
        if (r != null) {
            r.cancel();
        }
    }

    // --- Lecture -------------------------------------------------------------------------------------------------------

    /** Lit ce vocal (le fichier doit être reçu) ; faux si la sortie audio n'est pas disponible. */
    public static boolean play(UUID id) {
        stopPlayback();
        byte[] blob = CACHE.get(id);
        if (blob == null) {
            return false;
        }
        player = VoicePlayer.start(blob);
        playing = player == null ? null : id;
        return player != null;
    }

    public static void stopPlayback() {
        VoicePlayer p = player;
        player = null;
        playing = null;
        if (p != null) {
            p.stop();
        }
    }

    @Nullable
    public static UUID playingId() {
        return playing;
    }

    public static int playingMillis() {
        return player == null ? 0 : player.millis();
    }

    public static int playingTotalMillis() {
        return player == null ? 0 : player.totalMillis();
    }

    /** La lecture est allée au bout (le micro de lecture est rendu) ; rend l'identifiant et oublie la lecture. */
    @Nullable
    public static UUID pollEnded() {
        if (player != null && player.finished()) {
            UUID id = playing;
            player = null;
            playing = null;
            return id;
        }
        return null;
    }

    // --- Cycle de vie --------------------------------------------------------------------------------------------------

    /** L'écran du téléphone se ferme : plus de micro, plus de son. */
    public static void screenClosed() {
        cancelRecording();
        stopPlayback();
        listener = null;
    }

    /** Déconnexion : tout est oublié. */
    public static void reset() {
        screenClosed();
        CACHE.clear();
        DOWNLOADS.clear();
        MISSING.clear();
        ASKED.clear();
    }

    private static void send(Object packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }
}
