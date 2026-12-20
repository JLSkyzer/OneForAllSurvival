package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoStore.Engine;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.PhotoStore.Stored;
import dev.oneforallsurvival.phone.photo.PhotoStore.VideoLimits;
import io.netty.buffer.Unpooled;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Les vidéos dans la chaîne des photos : même moteur, plafonds propres (taille, durée, nombre), relues identiques,
 * comptées aussi comme des photos ; le drapeau « vidéo » du paquet d'envoi et du début d'un envoi par morceaux.
 */
class VideoStorageTest {

    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();
    private static final UUID PHONE = UUID.randomUUID();

    @TempDir
    Path temp;

    private final Queue<Runnable> ioQueue = new ArrayDeque<>();
    private final AtomicLong now = new AtomicLong(1_000_000_000L);
    private final List<Supplier<Set<UUID>>> sources = new ArrayList<>();
    private Limits limits = new Limits(65_536, 640, 360, 20, 50, 100);
    private VideoLimits videoLimits = new VideoLimits(400_000, 480, 270, 15, 2, 3);
    private PhotoIndex index;
    private Engine engine;

    @BeforeEach
    void setUp() {
        index = new PhotoIndex();
        engine = new Engine(index, new PhotoLog(), new PhotoFiles(temp.resolve("photos")), ioQueue::add, now::get,
                () -> limits, () -> videoLimits, () -> (Collection<Supplier<Set<UUID>>>) sources);
    }

    private void tick() {
        while (!ioQueue.isEmpty()) {
            ioQueue.poll().run();
        }
        engine.drain();
    }

    private static byte[] video(int n) {
        return video(n, 200);
    }

    private static byte[] video(int n, int padding) {
        List<byte[]> frames = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            frames.add(TestJpegs.jpeg(96, 54, padding + i));
        }
        return VideoContainer.build(frames, 6, 96, 54);
    }

    private Stored putVideo(UUID who, byte[] data) {
        return engine.storeVideo(who, "n", PHONE, data, false, null);
    }

    @Test
    void uneVideoEstRangeeRelueIdentiqueEtMarqueeVideo() {
        byte[] v = video(6);
        Stored s = putVideo(ALICE, v);
        assertEquals(Outcome.STORED, s.outcome());
        assertTrue(index.get(s.id()).orElseThrow().video());
        tick();
        Optional<byte[]>[] relu = new Optional[1];
        engine.read(s.id(), r -> relu[0] = r);
        tick();
        assertArrayEquals(v, relu[0].orElseThrow());
    }

    @Test
    void laVideoCompteAussiCommeUnePhotoEtLesPlacesDesVideosSontPropres() {
        assertEquals(Outcome.STORED, putVideo(ALICE, video(3)).outcome());
        assertEquals(Outcome.STORED, putVideo(ALICE, video(3)).outcome());
        assertEquals(Outcome.PLAYER_FULL, putVideo(ALICE, video(3)).outcome(), "2 vidéos par joueur");
        // Les photos de la même joueuse restent permises (20) : le plafond des vidéos n'est pas celui des photos.
        assertEquals(Outcome.STORED, engine.store(ALICE, "n", PHONE, TestJpegs.jpeg(), false, null).outcome());
        assertEquals(Outcome.STORED, putVideo(BOB, video(3)).outcome());
        assertEquals(Outcome.SERVER_FULL, putVideo(UUID.randomUUID(), video(3)).outcome(), "3 vidéos sur le serveur");
        assertEquals(3, index.liveVideoCount());
        assertEquals(4, index.liveCount(), "les vidéos et la photo comptent toutes comme des photos");
    }

    @Test
    void uneVideoTropLourdeLongueOuQuiNEstPasUneVideoEstRefuseeSansRienEcrire() {
        videoLimits = new VideoLimits(1_000, 480, 270, 15, 2, 3);
        assertEquals(Outcome.INVALID, putVideo(ALICE, video(6)).outcome());
        videoLimits = new VideoLimits(400_000, 480, 270, 15, 2, 3);
        assertEquals(Outcome.INVALID, putVideo(ALICE, TestJpegs.jpeg()).outcome(), "une photo n'est pas une vidéo");
        assertEquals(0, index.size());
        assertEquals(0, engine.pendingWrites());
    }

    @Test
    void uneVideoNeSePasseJamaisPourUnePhotoQuandLaPhotoEstPlusPetite() {
        byte[] v = video(30, 3_000);
        assertTrue(v.length > limits.maxBytes() && v.length < videoLimits.maxBytes(), "taille : " + v.length);
        assertEquals(Outcome.INVALID, engine.store(ALICE, "n", PHONE, v, false, null).outcome());
        assertEquals(Outcome.STORED, putVideo(ALICE, v).outcome());
    }

    @Test
    void leFreinDEnvoiDesPhotosComptePourLesVideos() {
        limits = new Limits(65_536, 640, 360, 20, 50, 2);
        assertEquals(Outcome.STORED, putVideo(ALICE, video(2)).outcome());
        assertEquals(Outcome.STORED, engine.store(ALICE, "n", PHONE, TestJpegs.jpeg(), false, null).outcome());
        assertEquals(Outcome.TOO_FAST, putVideo(ALICE, video(2)).outcome());
    }

    @Test
    void uneVideoRetireeLibereSaPlaceDeVideo() {
        Stored a = putVideo(ALICE, video(2));
        putVideo(ALICE, video(2));
        assertEquals(Outcome.PLAYER_FULL, putVideo(ALICE, video(2)).outcome());
        engine.remove(a.id(), UUID.randomUUID());
        assertEquals(Outcome.STORED, putVideo(ALICE, video(2)).outcome());
    }

    @Test
    void leDrapeauVideoDuPaquetFaitSonAllerRetourEtNExisteQuAuDebut() {
        PhoneMediaUploadPacket begin = PhoneMediaUploadPacket.begin(3, 9, 50_000, false, true);
        assertTrue(begin.video());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        begin.encode(buf);
        PhoneMediaUploadPacket out = PhoneMediaUploadPacket.decode(buf);
        assertEquals(0, buf.readableBytes());
        assertTrue(out.video());
        assertFalse(PhoneMediaUploadPacket.begin(3, 9, 50_000, false).video());
        assertFalse(PhoneMediaUploadPacket.chunk(3, 9, 0, 1, new byte[3]).video());
        assertTrue(begin.toString().contains("video=true"));
        assertFalse(new PhoneMediaUploadPacket(3, PhoneMediaUploadPacket.Part.CHUNK, 9, 0, 1, 0, false, new byte[3],
                false, true).video(), "seul le début d'un envoi porte le drapeau");
    }

    @Test
    void lAssembleurJugeUneVideoAuPlafondDesVideos() {
        PhotoUploads uploads = new PhotoUploads(() -> 65_536, () -> 400_000);
        int big = 200_000;
        assertTrue(uploads.begin(ALICE, 1, big, PhotoUploads.totalFor(big), false, 0L).isEmpty(), "une photo de 200 Ko : non");
        assertTrue(uploads.begin(ALICE, 2, big, PhotoUploads.totalFor(big), false, true, 0L).isPresent());
        assertTrue(uploads.pending(ALICE).orElseThrow().video());
        uploads.drop(ALICE);
        assertTrue(uploads.begin(ALICE, 3, 400_001, PhotoUploads.totalFor(400_001), false, true, 0L).isEmpty());
    }

    @Test
    void l_indexGardeLeDrapeauSurLeDisqueEtLesPlacesDeVideosSeCompteNtPasPourLesPhotos() {
        Stored a = putVideo(ALICE, video(2));
        engine.store(ALICE, "n", PHONE, TestJpegs.jpeg(), false, null);
        PhotoIndex back = PhotoIndex.load(index.save(new net.minecraft.nbt.CompoundTag()));
        assertTrue(back.get(a.id()).orElseThrow().video());
        assertEquals(1, back.videoCountBy(ALICE));
        assertEquals(2, back.countBy(ALICE));
        assertEquals(PhotoIndex.Room.YES, back.videoRoom(BOB, 20, 50, 2, 3));
    }
}
