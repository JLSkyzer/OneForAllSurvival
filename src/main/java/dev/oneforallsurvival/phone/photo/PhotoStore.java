package dev.oneforallsurvival.phone.photo;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;

/**
 * Le service des photos du serveur (lot T4) : contrôle, quota et frein <b>avant</b> tout travail, rangement des
 * fichiers hors du fil du serveur, balayage des orphelines. Les images ne passent que par {@link PhotoFiles}, sur un fil
 * à part : lire 64 Kio coûte 5 ms (lot T4, tâche 0, F6), jamais d'entrée-sortie de photo sur le fil du serveur. Le
 * résultat d'une écriture, d'une lecture ou d'un balayage est publié au tic suivant ({@link #onServerTick}).
 *
 * <p>La photo est inscrite à l'index (et compte au quota) dès qu'elle est acceptée, avant la fin de l'écriture ; une
 * écriture qui échoue l'efface de l'index. Aucune image dans un journal : un identifiant, un nom et une taille.
 */
public final class PhotoStore {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Ce que {@link #store} rend. */
    public record Stored(Outcome outcome, @Nullable UUID id) {}

    public enum Outcome {
        /** Acceptée et inscrite ; l'écriture est lancée (sa fin est publiée au tic suivant). */
        STORED,
        TOO_FAST,
        PLAYER_FULL,
        SERVER_FULL,
        INVALID,
        IO_ERROR
    }

    /** Les plafonds réglables, relus à chaque envoi. */
    public record Limits(int maxBytes, int maxWidth, int maxHeight, int perPlayer, int serverMax, int perMinute) {
        static Limits fromConfig() {
            return new Limits(PhoneConfig.photoMaxBytes(), PhoneConfig.photoMaxWidth(), PhoneConfig.photoMaxHeight(),
                    PhoneConfig.photosPerPlayer(),
                    PhoneConfig.photosServerMax(), PhoneConfig.photosPerMinute());
        }
    }

    /**
     * Les plafonds des vidéos, relus à chaque envoi : taille, dimensions des images, durée, et les places propres aux
     * vidéos (elles comptent aussi comme des photos dans {@link Limits}).
     */
    public record VideoLimits(int maxBytes, int maxWidth, int maxHeight, int maxSeconds, int perPlayer,
            int serverMax) {
        static VideoLimits fromConfig() {
            return new VideoLimits(PhoneConfig.videoMaxBytes(), PhoneConfig.videoMaxWidth(),
                    PhoneConfig.videoMaxHeight(), PhoneConfig.videoMaxSeconds(), PhoneConfig.videosPerPlayer(),
                    PhoneConfig.videosServerMax());
        }
    }

    /** Écritures en cours au plus (mémoire bornée : une photo de {@link Limits#maxBytes} chacune). */
    static final int MAX_PENDING_WRITES = 64;
    /** Lectures en attente au plus. */
    static final int MAX_PENDING_READS = 256;

    // ---------------------------------------------------------------------------------------------
    // Le moteur : toute la logique, sans serveur (JUnit)
    // ---------------------------------------------------------------------------------------------

    /**
     * La logique du service, sans {@link MinecraftServer} : les entrées-sorties vont à {@code io}, leurs résultats sont
     * publiés par {@link #drain()} (au tic suivant, côté jeu). Fil du serveur seulement, sauf {@code io}.
     */
    public static final class Engine {

        private final PhotoIndex index;
        private final PhotoLog log;
        private final PhotoFiles files;
        private final Executor io;
        private final LongSupplier clock;
        private final Supplier<Limits> limits;
        private final Supplier<VideoLimits> videoLimits;
        private final Supplier<Collection<Supplier<Set<UUID>>>> sources;
        private final PhotoRules.Throttle throttle = new PhotoRules.Throttle();
        private final Queue<Runnable> completions = new ConcurrentLinkedQueue<>();
        private final Set<UUID> pendingWrites = new HashSet<>();
        private int pendingReads;
        private boolean closed;

        public Engine(PhotoIndex index, PhotoLog log, PhotoFiles files, Executor io, LongSupplier clock,
                Supplier<Limits> limits, Supplier<Collection<Supplier<Set<UUID>>>> sources) {
            this(index, log, files, io, clock, limits, PhotoStore::videoLimits, sources);
        }

        public Engine(PhotoIndex index, PhotoLog log, PhotoFiles files, Executor io, LongSupplier clock,
                Supplier<Limits> limits, Supplier<VideoLimits> videoLimits,
                Supplier<Collection<Supplier<Set<UUID>>>> sources) {
            this.index = index;
            this.log = log;
            this.files = files;
            this.io = io;
            this.clock = clock;
            this.limits = limits;
            this.videoLimits = videoLimits;
            this.sources = sources;
        }

        /** Les plafonds des vidéos du moment. */
        public VideoLimits videoLimits() {
            return videoLimits.get();
        }

        /** Reste-t-il de la place pour une vidéo de plus de cet auteur ? Même règle que {@link #storeVideo}, sans rien réserver. */
        public PhotoIndex.Room videoRoom(UUID author) {
            Limits l = limits.get();
            VideoLimits v = videoLimits.get();
            return index.videoRoom(author, l.perPlayer(), l.serverMax(), v.perPlayer(), v.serverMax());
        }

        public PhotoIndex index() {
            return index;
        }

        /** Les plafonds du moment (réglages du jeu, ou ceux d'un essai). */
        public Limits limits() {
            return limits.get();
        }

        /** Reste-t-il de la place pour une photo de plus de cet auteur ? Même règle que {@link #store}, sans rien réserver. */
        public PhotoIndex.Room room(UUID author) {
            Limits l = limits.get();
            return index.room(author, l.perPlayer(), l.serverMax());
        }

        public PhotoLog log() {
            return log;
        }

        public PhotoFiles files() {
            return files;
        }

        /** Écritures lancées dont le résultat n'est pas encore publié. */
        public int pendingWrites() {
            return pendingWrites.size();
        }

        /**
         * Accepte une photo : contrôle, quota du joueur, quota du serveur et frein, dans cet ordre et <b>avant</b>
         * toute écriture (au refus, rien n'est écrit, inscrit ni réservé). Acceptée, elle est inscrite à l'index et son
         * fichier part sur le fil des entrées-sorties ; {@code done} reçoit le résultat final au tic suivant.
         */
        public Stored store(UUID author, String authorName, UUID phoneId, byte[] jpeg, boolean selfie,
                @Nullable Consumer<Stored> done) {
            return accept(author, authorName, phoneId, jpeg, selfie, false, done);
        }

        /**
         * Accepte une vidéo ({@link VideoContainer}) : mêmes contrôles et même ordre que {@link #store}, aux plafonds des
         * vidéos (taille, dimensions, durée, places propres aux vidéos en plus de celles des photos). Elle compte dans le
         * frein d'envoi des photos.
         */
        public Stored storeVideo(UUID author, String authorName, UUID phoneId, byte[] video, boolean selfie,
                @Nullable Consumer<Stored> done) {
            return accept(author, authorName, phoneId, video, selfie, true, done);
        }

        private Stored accept(UUID author, String authorName, UUID phoneId, byte[] jpeg, boolean selfie, boolean video,
                @Nullable Consumer<Stored> done) {
            if (closed) {
                return new Stored(Outcome.IO_ERROR, null);
            }
            Limits l = limits.get();
            if (video) {
                VideoLimits v = videoLimits.get();
                if (VideoContainer.check(jpeg, v.maxBytes(), v.maxWidth(), v.maxHeight(), v.maxSeconds())
                        != VideoContainer.Check.OK) {
                    return new Stored(Outcome.INVALID, null);
                }
            } else if (PhotoRules.check(jpeg, l.maxBytes(), l.maxWidth(), l.maxHeight()) != PhotoRules.Check.OK) {
                return new Stored(Outcome.INVALID, null);
            }
            PhotoIndex.Room room = video ? videoRoom(author) : index.room(author, l.perPlayer(), l.serverMax());
            switch (room) {
                case PLAYER_FULL -> {
                    return new Stored(Outcome.PLAYER_FULL, null);
                }
                case SERVER_FULL -> {
                    return new Stored(Outcome.SERVER_FULL, null);
                }
                default -> { }
            }
            long now = clock.getAsLong();
            if (pendingWrites.size() >= MAX_PENDING_WRITES || !throttle.allow(author, now, l.perMinute())) {
                return new Stored(Outcome.TOO_FAST, null);
            }
            UUID id = UUID.randomUUID();
            PhotoIndex.Entry entry = new PhotoIndex.Entry(id, author, clip(authorName), phoneId, now, jpeg.length,
                    selfie, null, video);
            index.add(entry);
            pendingWrites.add(id);
            byte[] copy = jpeg.clone();
            try {
                io.execute(() -> {
                    boolean ok;
                    try {
                        files.write(id, copy);
                        ok = true;
                    } catch (java.io.IOException | RuntimeException e) {
                        LOGGER.warn("Photo {} : ecriture en echec ({})", id, e.getClass().getSimpleName());
                        ok = false;
                    }
                    boolean written = ok;
                    completions.add(() -> finishWrite(entry, written, done));
                });
            } catch (RejectedExecutionException e) {
                pendingWrites.remove(id);
                index.remove(id);
                return new Stored(Outcome.IO_ERROR, null);
            }
            return new Stored(Outcome.STORED, id);
        }

        private void finishWrite(PhotoIndex.Entry entry, boolean written, @Nullable Consumer<Stored> done) {
            pendingWrites.remove(entry.id());
            if (written) {
                log.append(line(PhotoLog.Kind.UPLOAD, entry));
                LOGGER.info("Photo {} de {} : {} octets", entry.id(), entry.authorName(), entry.bytes());
                if (done != null) {
                    done.accept(new Stored(Outcome.STORED, entry.id()));
                }
            } else {
                index.remove(entry.id());
                if (done != null) {
                    done.accept(new Stored(Outcome.IO_ERROR, entry.id()));
                }
            }
        }

        /**
         * Lit une photo gardée (vide si inconnue, retirée ou absente) ; {@code done} reçoit les octets au tic suivant,
         * jamais sur le fil appelant.
         */
        public void read(UUID id, Consumer<Optional<byte[]>> done) {
            Optional<PhotoIndex.Entry> entry = index.get(id).filter(PhotoIndex.Entry::live);
            if (closed || entry.isEmpty() || pendingReads >= MAX_PENDING_READS) {
                completions.add(() -> done.accept(Optional.empty()));
                return;
            }
            pendingReads++;
            int max = Math.max(limits.get().maxBytes(), videoLimits.get().maxBytes());
            try {
                io.execute(() -> {
                    Optional<byte[]> bytes = files.read(id, max);
                    completions.add(() -> {
                        pendingReads--;
                        // Retirée entre-temps : la lecture ne rend rien.
                        done.accept(index.get(id).filter(PhotoIndex.Entry::live).isPresent() ? bytes
                                : Optional.empty());
                    });
                });
            } catch (RejectedExecutionException e) {
                pendingReads--;
                completions.add(() -> done.accept(Optional.empty()));
            }
        }

        /**
         * Du travail d'entrée-sortie d'un autre service (vignettes d'Écho) sur le fil des photos, derrière les écritures
         * déjà lancées ; {@code done} reçoit le résultat au tic suivant ({@link #drain()}), jamais sur le fil appelant.
         * Une faute du travail donne {@code null}. Faux, et rien n'est lancé, si le moteur est arrêté ou refuse.
         */
        public <T> boolean async(Supplier<T> work, Consumer<T> done) {
            if (closed) {
                return false;
            }
            try {
                io.execute(() -> {
                    T result;
                    try {
                        result = work.get();
                    } catch (RuntimeException e) {
                        LOGGER.warn("Photo : un travail d'entree-sortie a echoue ({})", e.getClass().getSimpleName());
                        result = null;
                    }
                    T finished = result;
                    completions.add(() -> done.accept(finished));
                });
                return true;
            } catch (RejectedExecutionException e) {
                return false;
            }
        }

        /**
         * Retire une photo pour l'équipe : l'entrée est marquée « retirée » (le quota de l'auteur est libéré), la ligne
         * {@code STAFF_REMOVED} est écrite, le fichier part sur le fil des entrées-sorties (derrière une écriture en
         * cours). Rend l'entrée telle qu'elle était, ou vide si la photo est inconnue ou déjà retirée.
         */
        public Optional<PhotoIndex.Entry> remove(UUID id, UUID staff) {
            Optional<PhotoIndex.Entry> found = index.get(id).filter(PhotoIndex.Entry::live);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            index.markRemoved(id, new PhotoIndex.Removal(staff, clock.getAsLong()));
            log.append(line(PhotoLog.Kind.STAFF_REMOVED, found.get()));
            LOGGER.info("Photo {} de {} retiree par l'equipe", id, found.get().authorName());
            deleteFile(id);
            return found;
        }

        private void deleteFile(UUID id) {
            try {
                io.execute(() -> files.delete(id));
            } catch (RejectedExecutionException e) {
                LOGGER.warn("Photo {} : suppression du fichier impossible (arret)", id);
            }
        }

        /**
         * Le balayage : supprime toute photo plus citée par aucune source de références (galeries, messages), passé le
         * délai de grâce, et tout fichier sans entrée. Sans aucune source inscrite, il ne fait rien (tout paraîtrait
         * orphelin) et rend {@code -1}. {@code done} reçoit le nombre de suppressions au tic suivant. Le listage du
         * dossier se fait sur le fil des entrées-sorties ; la décision se prend ici, avec les sources du moment.
         */
        public void sweep(@Nullable IntConsumer done) {
            if (closed || sources.get().isEmpty()) {
                if (done != null) {
                    completions.add(() -> done.accept(-1));
                }
                return;
            }
            try {
                io.execute(() -> {
                    files.deleteTemporaries();
                    Set<UUID> present = files.present();
                    completions.add(() -> finishSweep(present, done));
                });
            } catch (RejectedExecutionException e) {
                if (done != null) {
                    completions.add(() -> done.accept(-1));
                }
            }
        }

        private void finishSweep(Set<UUID> present, @Nullable IntConsumer done) {
            Collection<Supplier<Set<UUID>>> all = sources.get();
            if (all.isEmpty()) {
                if (done != null) {
                    done.accept(-1);
                }
                return;
            }
            Set<UUID> referenced = new HashSet<>();
            for (Supplier<Set<UUID>> source : all) {
                referenced.addAll(source.get());
            }
            long now = clock.getAsLong();
            Set<UUID> toDelete = new HashSet<>();
            int swept = 0;
            for (PhotoIndex.Entry e : index.all()) {
                if (e.live() && !referenced.contains(e.id()) && !pendingWrites.contains(e.id())
                        && e.atMillis() <= now - PhotoRules.SWEEP_GRACE_MILLIS) {
                    index.remove(e.id());
                    log.append(line(PhotoLog.Kind.SWEPT, e));
                    LOGGER.info("Photo {} de {} balayee : plus citee ({} octets)", e.id(), e.authorName(), e.bytes());
                    toDelete.add(e.id());
                    swept++;
                }
            }
            int strays = 0;
            for (UUID id : present) {
                // Un fichier sans entrée, ou dont l'entrée est retirée : il n'a plus de raison d'être.
                Optional<PhotoIndex.Entry> entry = index.get(id);
                if ((entry.isEmpty() || !entry.get().live()) && !pendingWrites.contains(id) && toDelete.add(id)) {
                    strays++;
                }
            }
            if (!toDelete.isEmpty()) {
                List<UUID> ids = new ArrayList<>(toDelete);
                try {
                    io.execute(() -> ids.forEach(files::delete));
                } catch (RejectedExecutionException e) {
                    LOGGER.warn("Photo : balayage de {} fichier(s) impossible (arret)", ids.size());
                }
            }
            if (strays > 0) {
                LOGGER.info("Photo : {} fichier(s) sans entree supprime(s)", strays);
            }
            if (done != null) {
                done.accept(swept + strays);
            }
        }

        /** Publie les résultats des entrées-sorties finies ; au tic suivant. Rend le nombre publié. */
        public int drain() {
            int n = 0;
            Queue<Runnable> batch = new ArrayDeque<>();
            Runnable next;
            while ((next = completions.poll()) != null) {
                batch.add(next);
            }
            for (Runnable r : batch) {
                try {
                    r.run();
                } catch (RuntimeException e) {
                    LOGGER.error("Photo : publication d'un resultat en echec", e);
                }
                n++;
            }
            return n;
        }

        /** Oublie le frein des joueurs sortis de la fenêtre. */
        public void purgeThrottle() {
            throttle.purge(clock.getAsLong());
        }

        public int throttleTracked() {
            return throttle.tracked();
        }

        /** Plus aucun envoi accepté ; à appeler après l'arrêt du fil des entrées-sorties puis {@link #drain()}. */
        public void close() {
            closed = true;
        }

        private PhotoLog.Line line(PhotoLog.Kind kind, PhotoIndex.Entry e) {
            return new PhotoLog.Line(clock.getAsLong(), kind, e.id(), e.author(), e.authorName(), e.phoneId(),
                    e.bytes());
        }

        private static String clip(String name) {
            String n = name == null ? "" : name;
            return n.length() > PhotoIndex.MAX_NAME ? n.substring(0, PhotoIndex.MAX_NAME) : n;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Le service du serveur
    // ---------------------------------------------------------------------------------------------

    private static final List<Function<MinecraftServer, Set<UUID>>> SOURCES = new CopyOnWriteArrayList<>();

    private static Engine engine;
    private static MinecraftServer owner;
    private static ExecutorService executor;
    @Nullable
    private static Path directoryOverride;
    @Nullable
    private static Limits limitsOverride;
    @Nullable
    private static VideoLimits videoLimitsOverride;
    @Nullable
    private static LocalDate lastSweepDay;
    /** Essais seulement : le balayage ne voit aucune source de références. */
    private static volatile boolean sourcesMuted;

    private PhotoStore() {}

    /**
     * Inscrit une source de références : les ensembles de photos qui comptent encore (galeries, messages). Rend de quoi
     * la retirer. Sans source inscrite, le balayage ne supprime rien.
     */
    public static Runnable addReferenceSource(Function<MinecraftServer, Set<UUID>> source) {
        SOURCES.add(source);
        return () -> SOURCES.remove(source);
    }

    /** Le moteur du serveur, créé au premier besoin. */
    public static synchronized Engine engine(MinecraftServer server) {
        if (engine != null && owner == server) {
            return engine;
        }
        shutdown();
        Path dir = directoryOverride != null ? directoryOverride
                : server.getWorldPath(LevelResource.ROOT).resolve("oneforallsurvival").resolve("photos");
        executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "oneforallsurvival-photos");
            t.setDaemon(true);
            return t;
        });
        MinecraftServer self = server;
        engine = new Engine(PhotoIndex.get(server), PhotoLog.get(server), new PhotoFiles(dir), executor,
                EconomyClock::now, () -> limitsOverride != null ? limitsOverride : Limits.fromConfig(),
                PhotoStore::videoLimits,
                () -> sourcesMuted ? List.<Supplier<Set<UUID>>>of()
                        : SOURCES.stream().<Supplier<Set<UUID>>>map(f -> () -> f.apply(self)).toList());
        owner = server;
        lastSweepDay = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(EconomyClock.now()),
                EconomyCalendar.configuredZone());
        return engine;
    }

    /** Arrête le fil des entrées-sorties (les écritures en cours finissent) et publie leurs résultats. */
    public static synchronized void shutdown() {
        if (engine == null) {
            return;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                LOGGER.warn("Photo : des entrees-sorties n'ont pas fini en 10 s");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        engine.drain();
        engine.close();
        engine = null;
        owner = null;
        executor = null;
        lastSweepDay = null;
    }

    /**
     * Essais seulement : un autre dossier pour les fichiers et d'autres plafonds. Arrête le moteur courant ; le suivant
     * relit ces réglages. Appeler avec {@code null} pour revenir aux réglages du jeu.
     */
    public static synchronized void overrideForTests(@Nullable Path directory, @Nullable Limits limits) {
        shutdown();
        directoryOverride = directory;
        limitsOverride = limits;
    }

    /**
     * Essais seulement : tant que c'est vrai, le balayage ne voit aucune source de références (comme avant que les
     * galeries et les messages s'y inscrivent), pour prouver qu'il ne supprime alors rien.
     */
    public static void muteSourcesForTests(boolean muted) {
        sourcesMuted = muted;
    }

    /** Les plafonds du moment : ceux du jeu, ou ceux qu'un essai a posés. */
    public static Limits limits() {
        Limits override = limitsOverride;
        return override != null ? override : Limits.fromConfig();
    }

    /** Les plafonds des vidéos du moment : ceux du jeu, ou ceux qu'un essai a posés. */
    public static VideoLimits videoLimits() {
        VideoLimits override = videoLimitsOverride;
        return override != null ? override : VideoLimits.fromConfig();
    }

    /** Essais seulement : d'autres plafonds pour les vidéos ({@code null} rend ceux du jeu). */
    public static synchronized void overrideVideoLimitsForTests(@Nullable VideoLimits limits) {
        videoLimitsOverride = limits;
    }

    /** {@link Engine#store} pour un joueur ; l'auteur est connu par son identifiant et son nom, rien d'autre. */
    public static Stored store(ServerPlayer author, UUID phoneId, byte[] jpeg, boolean selfie) {
        return store(author, phoneId, jpeg, selfie, null);
    }

    public static Stored store(ServerPlayer author, UUID phoneId, byte[] jpeg, boolean selfie,
            @Nullable Consumer<Stored> done) {
        return engine(author.server).store(author.getUUID(), author.getGameProfile().getName(), phoneId, jpeg, selfie,
                done);
    }

    /** {@link Engine#storeVideo} pour un joueur. */
    public static Stored storeVideo(ServerPlayer author, UUID phoneId, byte[] video, boolean selfie,
            @Nullable Consumer<Stored> done) {
        return engine(author.server).storeVideo(author.getUUID(), author.getGameProfile().getName(), phoneId, video,
                selfie, done);
    }

    /** {@link Engine#read} : les octets au tic suivant, vides si la photo est retirée ou absente. */
    public static void read(MinecraftServer server, UUID id, Consumer<Optional<byte[]>> done) {
        engine(server).read(id, done);
    }

    /** {@link Engine#sweep} avec les sources inscrites. */
    public static void sweep(MinecraftServer server, @Nullable IntConsumer done) {
        engine(server).sweep(done);
    }

    /**
     * Retrait par l'équipe (tâche 2) : voir {@link Engine#remove}, puis les écouteurs ({@link PhotoRemovals}) et l'avis
     * à l'auteur.
     */
    public static Optional<PhotoIndex.Entry> remove(MinecraftServer server, UUID id, ServerPlayer staff) {
        return remove(server, id, staff.getUUID());
    }

    /** Comme {@link #remove(MinecraftServer, UUID, ServerPlayer)}, pour l'équipe qui tape sans joueur (console). */
    public static Optional<PhotoIndex.Entry> remove(MinecraftServer server, UUID id, UUID staff) {
        Optional<PhotoIndex.Entry> removed = engine(server).remove(id, staff);
        removed.ifPresent(entry -> PhotoRemovals.onRemoved(server, entry));
        return removed;
    }

    // ---------------------------------------------------------------------------------------------
    // Évènements
    // ---------------------------------------------------------------------------------------------

    /** Publie les résultats des entrées-sorties finies, et lance le balayage de chaque minuit de l'horloge de l'économie. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Engine current;
        synchronized (PhotoStore.class) {
            current = engine;
        }
        if (current == null) {
            return;
        }
        current.drain();
        if (event.getServer().getTickCount() % 200 == 0) {
            current.purgeThrottle();
            LocalDate today = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(EconomyClock.now()),
                    EconomyCalendar.configuredZone());
            if (lastSweepDay != null && !today.equals(lastSweepDay)) {
                lastSweepDay = today;
                current.sweep(null);
            }
        }
    }

    /** Au démarrage : un balayage (les orphelines d'un arrêt brutal) ; le jour de référence du balayage de minuit naît avec le moteur. */
    public static void onServerStarted(ServerStartedEvent event) {
        engine(event.getServer()).sweep(null);
    }

    /** À l'arrêt : les écritures en cours finissent et sont inscrites avant la sauvegarde du monde. */
    public static void onServerStopping(ServerStoppingEvent event) {
        shutdown();
    }
}
