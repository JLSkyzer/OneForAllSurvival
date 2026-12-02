package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoStore.Engine;
import dev.oneforallsurvival.phone.photo.PhotoStore.Limits;
import dev.oneforallsurvival.phone.photo.PhotoStore.Outcome;
import dev.oneforallsurvival.phone.photo.PhotoStore.Stored;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Le service des photos sans serveur : quota, frein, écriture sur un fil à part publiée au tic suivant, balayage,
 * retrait. Le « fil des entrées-sorties » des essais est une file que l'essai vide à la main, pour voir ce qui se passe
 * entre l'acceptation et la publication.
 */
class PhotoStoreEngineTest {

    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();
    private static final UUID PHONE = UUID.randomUUID();
    private static final UUID STAFF = UUID.randomUUID();

    @TempDir
    Path temp;

    private final Queue<Runnable> ioQueue = new ArrayDeque<>();
    private final AtomicLong now = new AtomicLong(1_000_000_000L);
    private final List<Supplier<Set<UUID>>> sources = new ArrayList<>();
    private Limits limits = new Limits(65_536, 640, 360, 3, 5, 100);
    private PhotoIndex index;
    private PhotoLog log;
    private PhotoFiles files;
    private Engine engine;

    @BeforeEach
    void setUp() {
        index = new PhotoIndex();
        log = new PhotoLog();
        files = new PhotoFiles(temp.resolve("photos"));
        engine = new Engine(index, log, files, ioQueue::add, now::get, () -> limits,
                () -> (Collection<Supplier<Set<UUID>>>) sources);
    }

    /** Fait tourner le fil des entrées-sorties, puis publie au « tic suivant ». */
    private int tick() {
        while (!ioQueue.isEmpty()) {
            ioQueue.poll().run();
        }
        return engine.drain();
    }

    private Stored put(UUID author, byte[] jpeg) {
        return engine.store(author, author == ALICE ? "Alice" : "Bob", PHONE, jpeg, false, null);
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi par morceaux (lot T4, tâche 3) : le quota se rejuge à la fin
    // ---------------------------------------------------------------------------------------------

    @Test
    void leQuotaSeRejugeALaFinDUnEnvoiParMorceauxEtRienNEstEcrit() {
        PhotoUploads uploads = new PhotoUploads(() -> limits.maxBytes());
        byte[] jpeg = TestJpegs.jpegOfSize(PhotoRules.CHUNK_BYTES + 2_000);
        // Le début : il y a de la place, l'envoi s'ouvre.
        assertEquals(PhotoIndex.Room.YES, index.room(ALICE, limits.perPlayer(), limits.serverMax()));
        assertTrue(uploads.begin(ALICE, 1, jpeg.length, PhotoUploads.totalFor(jpeg.length), false, 0).isPresent());
        assertEquals(PhotoUploads.Result.OK, uploads.chunk(ALICE, 1, 0,
                java.util.Arrays.copyOfRange(jpeg, 0, PhotoRules.CHUNK_BYTES), 1));
        // Pendant l'envoi, l'auteur remplit son quota par un autre chemin (deux appareils).
        for (int i = 0; i < limits.perPlayer(); i++) {
            now.addAndGet(61_000);
            assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpegOfSize(3_000)).outcome());
        }
        tick();
        int fichiers = files.present().size();
        assertEquals(PhotoUploads.Result.OK, uploads.chunk(ALICE, 1, 1,
                java.util.Arrays.copyOfRange(jpeg, PhotoRules.CHUNK_BYTES, jpeg.length), 2));
        byte[] fini = uploads.end(ALICE, 1).orElseThrow();
        assertArrayEquals(jpeg, fini);
        // La fin : le moteur refuse, rien n'est écrit ni inscrit.
        assertEquals(Outcome.PLAYER_FULL, engine.store(ALICE, "Alice", PHONE, fini, false, null).outcome());
        assertTrue(ioQueue.isEmpty());
        assertEquals(fichiers, files.present().size());
        assertEquals(limits.perPlayer(), index.countBy(ALICE));
    }

    // ---------------------------------------------------------------------------------------------
    // Acceptation
    // ---------------------------------------------------------------------------------------------

    @Test
    void uneEcritureEstFaiteHorsDuFilAppelantEtPublieeAuTicSuivant() {
        byte[] jpeg = TestJpegs.jpegOfSize(5_000);
        AtomicReference<Stored> done = new AtomicReference<>();
        Stored stored = engine.store(ALICE, "Alice", PHONE, jpeg, true, done::set);
        assertEquals(Outcome.STORED, stored.outcome());
        UUID id = stored.id();
        assertTrue(index.get(id).isPresent(), "inscrite et comptée dès l'acceptation");
        assertEquals(1, index.countBy(ALICE));
        assertFalse(Files.exists(files.pathOf(id)), "rien n'est écrit sur le fil appelant");
        assertEquals(1, engine.pendingWrites());
        assertEquals(0, log.size(), "la ligne d'envoi naît avec le résultat");
        assertNull(done.get());
        tick();
        assertTrue(Files.exists(files.pathOf(id)));
        assertEquals(0, engine.pendingWrites());
        assertEquals(Outcome.STORED, done.get().outcome());
        assertEquals(id, done.get().id());
        assertEquals(1, log.size());
        PhotoLog.Line line = log.latest(1).get(0);
        assertEquals(PhotoLog.Kind.UPLOAD, line.kind());
        assertEquals(ALICE, line.author());
        assertEquals("Alice", line.authorName());
        assertEquals(PHONE, line.phoneId());
        assertEquals(5_000, line.bytes());
        assertEquals(now.get(), line.atMillis());
        PhotoIndex.Entry e = index.get(id).orElseThrow();
        assertEquals(5_000, e.bytes());
        assertTrue(e.selfie());
        assertEquals(now.get(), e.atMillis());
    }

    @Test
    void lImageEcriteEstRelueIdentiqueApresPublication() {
        byte[] jpeg = TestJpegs.jpegOfSize(8_000);
        UUID id = put(ALICE, jpeg).id();
        tick();
        AtomicReference<Optional<byte[]>> read = new AtomicReference<>();
        engine.read(id, read::set);
        assertNull(read.get(), "la lecture ne rend rien sur le fil appelant");
        tick();
        assertArrayEquals(jpeg, read.get().orElseThrow());
    }

    @Test
    void unRefusNEcritRienNInscritNiNReserve() {
        // Faux JPEG, trop gros, mauvaise taille.
        for (byte[] bad : List.of("pas une image".getBytes(), TestJpegs.jpegOfSize(65_537), TestJpegs.jpeg(641, 360, 0),
                new byte[0])) {
            assertEquals(Outcome.INVALID, put(ALICE, bad).outcome());
        }
        assertEquals(0, index.size());
        assertEquals(0, engine.pendingWrites());
        assertTrue(ioQueue.isEmpty(), "aucune écriture lancée");
        assertEquals(0, engine.throttleTracked(), "un refus ne consomme pas le frein");
        assertTrue(files.present().isEmpty());
    }

    @Test
    void lesPlafondsDeDimensionsEtDOctetsDesLimitesSontCeuxQueLeMoteurApplique() {
        // Tâche 12 : la photo a la taille de l'écran ; le moteur juge selon les plafonds réglables, jamais selon 640 x 360.
        limits = new Limits(400_000, 1920, 1080, 10, 100, 100);
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg(1920, 1080, 0)).outcome());
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpegOfSize(400_000)).outcome());
        int rangees = index.size();
        // Trop large, trop haute, ultra-large, en-tête qui ment sur sa taille : refusés, rien d'écrit.
        for (byte[] bad : List.of(TestJpegs.jpeg(1921, 1080, 0), TestJpegs.jpeg(1920, 1081, 0),
                TestJpegs.jpeg(2560, 1080, 0), TestJpegs.jpeg(65_535, 65_535, 0), TestJpegs.jpegOfSize(400_001))) {
            assertEquals(Outcome.INVALID, put(ALICE, bad).outcome());
        }
        assertEquals(rangees, index.size());
        // Les plafonds relevés (écran 2560 x 1440) acceptent ce qui était refusé.
        limits = new Limits(400_000, 2560, 1440, 10, 100, 100);
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg(2560, 1080, 0)).outcome());
        assertEquals(Outcome.INVALID, put(ALICE, TestJpegs.jpeg(2561, 1440, 0)).outcome());
    }

    @Test
    void leQuotaDuJoueurRefuseAvantToutTravail() {
        for (int i = 0; i < 3; i++) {
            assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome());
        }
        tick();
        int fichiers = files.present().size();
        int entrees = index.size();
        Stored refused = put(ALICE, TestJpegs.jpeg());
        assertEquals(Outcome.PLAYER_FULL, refused.outcome());
        assertNull(refused.id());
        assertTrue(ioQueue.isEmpty(), "aucune écriture lancée au refus");
        assertEquals(entrees, index.size());
        assertEquals(fichiers, files.present().size());
        assertEquals(0, engine.pendingWrites());
        // Un autre joueur n'est pas touché.
        assertEquals(Outcome.STORED, put(BOB, TestJpegs.jpeg()).outcome());
    }

    @Test
    void leQuotaDuServeurRefuseAvantToutTravail() {
        limits = new Limits(65_536, 640, 360, 10, 4, 100);
        for (int i = 0; i < 2; i++) {
            put(ALICE, TestJpegs.jpeg());
            put(BOB, TestJpegs.jpeg());
        }
        tick();
        int fichiers = files.present().size();
        Stored refused = put(BOB, TestJpegs.jpeg());
        assertEquals(Outcome.SERVER_FULL, refused.outcome());
        assertTrue(ioQueue.isEmpty());
        assertEquals(4, index.size());
        assertEquals(fichiers, files.present().size());
    }

    @Test
    void leFreinRefuseLaSeptiemePhotoDeLaMinuteEtLaLaisseRepartirApres() {
        limits = new Limits(65_536, 640, 360, 100, 100, 6);
        for (int i = 0; i < 6; i++) {
            assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome(), "photo " + i);
        }
        Stored refused = put(ALICE, TestJpegs.jpeg());
        assertEquals(Outcome.TOO_FAST, refused.outcome());
        assertEquals(6, index.size());
        assertEquals(Outcome.STORED, put(BOB, TestJpegs.jpeg()).outcome(), "le frein est par joueur");
        now.addAndGet(PhotoRules.THROTTLE_WINDOW_MILLIS);
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome());
    }

    @Test
    void leQuotaPasseAvantLeFreinEtUnRefusDeQuotaNeConsommePasLeFrein() {
        limits = new Limits(65_536, 640, 360, 1, 100, 2);
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome());
        for (int i = 0; i < 5; i++) {
            assertEquals(Outcome.PLAYER_FULL, put(ALICE, TestJpegs.jpeg()).outcome());
        }
        // Une place libérée : le frein n'a compté qu'une photo, la suivante passe.
        PhotoIndex.Entry only = index.by(ALICE).get(0);
        index.markRemoved(only.id(), new PhotoIndex.Removal(STAFF, 1));
        assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome());
    }

    @Test
    void lEchecDEcritureLiberePlaceEtEstDit() throws IOException {
        // Le dossier des photos est un fichier : toute écriture échoue.
        Files.write(temp.resolve("photos"), new byte[] {1});
        AtomicReference<Stored> done = new AtomicReference<>();
        Stored stored = engine.store(ALICE, "Alice", PHONE, TestJpegs.jpeg(), false, done::set);
        assertEquals(Outcome.STORED, stored.outcome());
        assertEquals(1, index.countBy(ALICE));
        tick();
        assertEquals(Outcome.IO_ERROR, done.get().outcome());
        assertEquals(0, index.countBy(ALICE), "le quota est libéré");
        assertEquals(0, log.size(), "aucun envoi au journal pour une photo jamais écrite");
        assertEquals(0, engine.pendingWrites());
    }

    @Test
    void unFilDesEntreesSortiesArreteRefuseSansRienReserver() {
        Engine closed = new Engine(index, log, files, r -> {
            throw new java.util.concurrent.RejectedExecutionException();
        }, now::get, () -> limits, () -> sources);
        Stored stored = closed.store(ALICE, "Alice", PHONE, TestJpegs.jpeg(), false, null);
        assertEquals(Outcome.IO_ERROR, stored.outcome());
        assertEquals(0, index.size());
        assertEquals(0, closed.pendingWrites());
        engine.close();
        assertEquals(Outcome.IO_ERROR, put(ALICE, TestJpegs.jpeg()).outcome());
    }

    @Test
    void lesEcrituresEnCoursSontBornees() {
        limits = new Limits(65_536, 640, 360, 1_000, 1_000, 1_000);
        for (int i = 0; i < PhotoStore.MAX_PENDING_WRITES; i++) {
            assertEquals(Outcome.STORED, put(ALICE, TestJpegs.jpeg()).outcome());
        }
        assertEquals(Outcome.TOO_FAST, put(BOB, TestJpegs.jpeg()).outcome());
        tick();
        assertEquals(Outcome.STORED, put(BOB, TestJpegs.jpeg()).outcome());
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    @Test
    void lireUneInconnueOuUneRetireeNeRendRien() {
        AtomicReference<Optional<byte[]>> read = new AtomicReference<>();
        engine.read(UUID.randomUUID(), read::set);
        tick();
        assertTrue(read.get().isEmpty());
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        engine.remove(id, STAFF);
        read.set(null);
        engine.read(id, read::set);
        tick();
        assertTrue(read.get().isEmpty());
    }

    @Test
    void uneLectureEnCoursQuandOnRetireNeRendRien() {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        AtomicReference<Optional<byte[]>> read = new AtomicReference<>();
        engine.read(id, read::set);
        // Le fil a lu le fichier, puis l'équipe retire avant la publication.
        while (!ioQueue.isEmpty()) {
            ioQueue.poll().run();
        }
        engine.remove(id, STAFF);
        engine.drain();
        assertTrue(read.get().isEmpty());
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait
    // ---------------------------------------------------------------------------------------------

    @Test
    void retirerSupprimeLeFichierMarqueEtLiberelQuotaEtJournalise() {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        assertEquals(1, index.countBy(ALICE));
        Optional<PhotoIndex.Entry> removed = engine.remove(id, STAFF);
        assertTrue(removed.isPresent());
        assertEquals(ALICE, removed.get().author());
        assertTrue(index.get(id).orElseThrow().removed() != null);
        assertEquals(STAFF, index.get(id).orElseThrow().removed().staff());
        assertEquals(0, index.countBy(ALICE), "quota libéré");
        tick();
        assertFalse(Files.exists(files.pathOf(id)), "fichier supprimé");
        PhotoLog.Line line = log.latest(1).get(0);
        assertEquals(PhotoLog.Kind.STAFF_REMOVED, line.kind());
        assertEquals(id, line.photo());
        assertEquals(ALICE, line.author());
        // Une seconde fois : rien de plus.
        assertTrue(engine.remove(id, STAFF).isEmpty());
        assertTrue(engine.remove(UUID.randomUUID(), STAFF).isEmpty());
        assertEquals(2, log.size());
    }

    @Test
    void retirerUnePhotoDontLEcritureEstEnCoursLaisseLeFichierSupprime() {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        engine.remove(id, STAFF);
        tick();
        assertFalse(Files.exists(files.pathOf(id)), "la suppression passe derrière l'écriture");
        assertTrue(files.present().isEmpty());
    }

    // ---------------------------------------------------------------------------------------------
    // Balayage
    // ---------------------------------------------------------------------------------------------

    private void aged(UUID id) {
        // Passé le délai de grâce.
        now.addAndGet(PhotoRules.SWEEP_GRACE_MILLIS + 1);
    }

    private int sweep() {
        AtomicInteger result = new AtomicInteger(Integer.MIN_VALUE);
        engine.sweep(result::set);
        tick();
        // Le balayage décide au tic suivant puis lance les suppressions : un second passage les exécute.
        tick();
        return result.get();
    }

    @Test
    void leBalayageGardeLaPhotoCiteEtSupprimeLOrphelineQuiLiberelQuota() {
        UUID cited = put(ALICE, TestJpegs.jpeg()).id();
        UUID orphan = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        Set<UUID> referenced = new HashSet<>(Set.of(cited));
        sources.add(() -> referenced);
        aged(cited);
        assertEquals(1, sweep());
        assertTrue(index.get(cited).isPresent());
        assertTrue(Files.exists(files.pathOf(cited)));
        assertTrue(index.get(orphan).isEmpty(), "l'orpheline n'est plus à l'index");
        assertFalse(Files.exists(files.pathOf(orphan)));
        assertEquals(1, index.countBy(ALICE), "quota libéré");
        PhotoLog.Line line = log.latest(1).get(0);
        assertEquals(PhotoLog.Kind.SWEPT, line.kind());
        assertEquals(orphan, line.photo());
        assertEquals(ALICE, line.author());
        // Citée par une seconde source seulement (un fil de messages) : elle reste.
        UUID inThread = put(BOB, TestJpegs.jpeg()).id();
        tick();
        sources.add(() -> Set.of(inThread));
        aged(inThread);
        assertEquals(0, sweep());
        assertTrue(index.get(inThread).isPresent());
        assertTrue(Files.exists(files.pathOf(inThread)));
    }

    @Test
    void leBalayageSupprimeUnFichierSansEntreeEtUnTemporaire() throws IOException {
        UUID kept = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        sources.add(() -> Set.of(kept));
        UUID stray = UUID.randomUUID();
        files.write(stray, TestJpegs.jpeg());
        Files.write(files.directory().resolve(UUID.randomUUID() + ".jpg.tmp"), new byte[] {1});
        aged(kept);
        assertEquals(1, sweep());
        assertFalse(Files.exists(files.pathOf(stray)));
        assertTrue(Files.exists(files.pathOf(kept)));
        try (var stream = Files.list(files.directory())) {
            assertEquals(1, stream.count(), "le temporaire est parti aussi");
        }
    }

    @Test
    void leBalayageNeTouchePasUnePhotoDansLeDelaiDeGrace() {
        UUID fresh = put(ALICE, TestJpegs.jpeg()).id();
        sources.add(() -> Set.of());
        tick();
        now.addAndGet(PhotoRules.SWEEP_GRACE_MILLIS - 1_000);
        assertEquals(0, sweep());
        assertTrue(index.get(fresh).isPresent());
        assertTrue(Files.exists(files.pathOf(fresh)));
        // Une horloge qui recule : une photo « du futur » n'est pas balayée.
        now.addAndGet(-10 * PhotoRules.SWEEP_GRACE_MILLIS);
        assertEquals(0, sweep());
        assertTrue(index.get(fresh).isPresent());
        now.addAndGet(20 * PhotoRules.SWEEP_GRACE_MILLIS);
        assertEquals(1, sweep());
        assertTrue(index.get(fresh).isEmpty());
        assertFalse(Files.exists(files.pathOf(fresh)));
    }

    @Test
    void leBalayageNeTouchePasUneEcritureInscriteApresLeListageMemeVieille() {
        sources.add(() -> Set.of());
        AtomicInteger result = new AtomicInteger(Integer.MIN_VALUE);
        engine.sweep(result::set);
        // Le listage est demandé ; la photo arrive ensuite, son écriture passe derrière lui sur le fil.
        UUID late = put(ALICE, TestJpegs.jpeg()).id();
        now.addAndGet(PhotoRules.SWEEP_GRACE_MILLIS + 1);
        while (!ioQueue.isEmpty()) {
            ioQueue.poll().run();
        }
        // Le résultat du listage est publié avant celui de l'écriture : l'écriture est encore en cours.
        engine.drain();
        assertEquals(0, result.get());
        assertTrue(index.get(late).isPresent());
        assertTrue(Files.exists(files.pathOf(late)));
    }

    @Test
    void sansAucuneSourceLeBalayageNeSupprimeRien() {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        aged(id);
        assertEquals(-1, sweep());
        assertTrue(index.get(id).isPresent());
        assertTrue(Files.exists(files.pathOf(id)));
    }

    @Test
    void leBalayageSupprimeLeFichierDUneRetireeRestee() throws IOException {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        engine.remove(id, STAFF);
        tick();
        // Le fichier est revenu (suppression ratée) : le balayage le reprend.
        files.write(id, TestJpegs.jpeg());
        sources.add(() -> Set.of());
        aged(id);
        assertEquals(1, sweep());
        assertFalse(Files.exists(files.pathOf(id)));
        assertTrue(index.get(id).isPresent(), "la retirée reste à l'index, avec son état");
    }

    @Test
    void uneSourceDeReferencesInscriteApresLaCreationCompteAuBalayageSuivant() {
        UUID id = put(ALICE, TestJpegs.jpeg()).id();
        tick();
        aged(id);
        Set<UUID> late = new HashSet<>();
        sources.add(() -> late);
        late.add(id);
        assertEquals(0, sweep());
        assertTrue(index.get(id).isPresent());
        late.clear();
        assertEquals(1, sweep());
    }
}
