package dev.oneforallsurvival.phone.echo;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRemovals;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialThrottle;
import dev.oneforallsurvival.role.RoleGate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Écho côté serveur (lot T5, tâche 2) : le fil public de l'île. Publier, aimer, supprimer, lire, mentions, compte
 * « Mairie ». La page et le repli n'y touchent que par les paquets de la tâche 8.
 *
 * <p>Le serveur fait foi. Le compte Écho est le <b>joueur</b> (son nom Minecraft), pas la carte ni le téléphone ; la photo
 * d'une publication est une photo de la galerie du téléphone de la session. {@link #publish} contrôle dans cet ordre (rien
 * n'est écrit, prélevé ni compté à un refus) : joueur et téléphone de la session (verrou, batterie), texte, frein,
 * suspension, réseau, galerie, droit officiel, plafond officiel. Lire ({@link #page}), aimer et supprimer supposent que
 * l'appelant a déjà passé {@link SocialGate#check} avec le réseau demandé (ils ne portent pas de session) ; ils refusent
 * eux-mêmes un joueur simulé. Aucun texte, nom ni UUID dans le journal du serveur : un identifiant tronqué et des tailles.
 * Fil du serveur seulement.
 */
public final class EchoService {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Le nom du compte vérifié. */
    public static final String OFFICIAL_NAME = "Mairie";
    /** L'« auteur » d'une publication automatique ({@link #publishOfficial}) : personne. */
    static final UUID SYSTEM_AUTHOR = new UUID(0L, 0L);
    public static final String MESSAGE = "message.oneforallsurvival.echo.";
    /** Publications montrées par page, au plus. */
    public static final int PAGE_MAX = 20;

    private static final long HOUR = 3_600_000L;
    private static final int TICK_PERIOD = 200;
    private static final int MAX_THROTTLE_KEYS = 10_000;

    /** Les issues d'une publication ; les quatre premiers refus viennent du contrôle du téléphone. */
    public enum Outcome {
        POSTED, EMPTY, TOO_LONG, TOO_FAST, SUSPENDED, NO_NETWORK, NOT_IN_GALLERY, NOT_OFFICIAL, OFFICIAL_LIMIT,
        /** Joueur simulé, ou pas de session ouverte de ce numéro avec ce téléphone en main. */
        NO_SESSION,
        LOCKED,
        NO_BATTERY
    }

    /** @param id l'identifiant de la publication née, nul à un refus */
    public record Published(Outcome outcome, @Nullable UUID id) {}

    public enum Feed { ALL, MENTIONS, MINE }

    /** Les issues d'un « j'aime ». */
    public enum LikeOutcome { DONE, UNCHANGED, NO_SUCH_POST, TOO_FAST, SUSPENDED, REFUSED }

    /**
     * D'où vient une publication de la Mairie faite sans téléphone ({@link #publishOfficial}) : composée par la mairie
     * ({@code AUTOMATIC}) ou copie d'une annonce du maire ou de l'équipe ({@code ANNOUNCEMENT}). Jamais comptée au plafond
     * officiel d'Écho. Tout ajout à la fin.
     */
    public enum Origin { AUTOMATIC, ANNOUNCEMENT }

    private static final SocialThrottle<UUID> POSTS = new SocialThrottle<>(HOUR, MAX_THROTTLE_KEYS);
    private static final SocialThrottle<UUID> LIKES = new SocialThrottle<>(HOUR, MAX_THROTTLE_KEYS);
    private static final List<EchoListener> LISTENERS = new CopyOnWriteArrayList<>();
    private static boolean installed;
    private static long lastPurgeDay = Long.MIN_VALUE;

    private EchoService() {}

    // ---------------------------------------------------------------------------------------------
    // Branchements
    // ---------------------------------------------------------------------------------------------

    /**
     * Branche Écho au reste du mod : les photos citées par une publication ne se balaient pas, une photo retirée par
     * l'équipe est retirée des publications, et les évènements du serveur (connexion, tic, démarrage). Une seule fois.
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        addListener(new EchoUpdates());
        PhotoStore.addReferenceSource(server -> EchoBook.get(server).referencedPhotos());
        PhotoRemovals.addListener(EchoService::onPhotoRemoved);
        MinecraftForge.EVENT_BUS.addListener(EchoService::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(EchoService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(EchoService::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(EchoService::onServerStopping);
    }

    public static void addListener(EchoListener listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(EchoListener listener) {
        LISTENERS.remove(listener);
    }

    /** Essais : oublie les freins. */
    public static void resetThrottles() {
        POSTS.clear();
        LIKES.clear();
    }

    private static void announce(Consumer<EchoListener> call) {
        for (EchoListener listener : LISTENERS) {
            try {
                call.accept(listener);
            } catch (RuntimeException e) {
                LOGGER.error("Un ecouteur d'Echo a echoue", e);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Publier
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code player} publie {@code rawText} depuis le téléphone de sa session, avec la photo {@code photo} de la galerie
     * de ce téléphone (nul : sans photo ; texte vide permis avec une photo). {@code asOfficial} publie au nom de la
     * Mairie : le maire et l'équipe (niveau 2), {@code echoOfficialPerDay} par jour. Coût à l'antenne : {@code
     * antennaMessageFe}, {@code antennaPhotoMessageFe} avec une photo, payé une fois.
     */
    public static Published publish(ServerPlayer player, int session, @Nullable String rawText, @Nullable UUID photo,
            boolean asOfficial) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return refused(Outcome.NO_SESSION);
            }
            case LOCKED -> {
                return refused(Outcome.LOCKED);
            }
            case NO_BATTERY -> {
                return refused(Outcome.NO_BATTERY);
            }
            default -> { }
        }
        PhoneService.Held held = gate.held();
        MinecraftServer server = player.server;
        UUID who = player.getUUID();
        long now = EconomyClock.now();
        int maxText = PhoneConfig.echoMaxText();
        String raw = rawText == null ? "" : rawText;
        // Une borne grossière avant tout travail : un texte énorme n'est pas même parcouru.
        if (raw.length() > maxText * 4L + 64L) {
            return refused(Outcome.TOO_LONG);
        }
        Optional<String> cleaned = MessageRules.clean(raw, maxText);
        if (cleaned.isEmpty()) {
            return refused(Outcome.TOO_LONG);
        }
        String text = cleaned.get();
        if (text.isEmpty() && photo == null) {
            return refused(Outcome.EMPTY);
        }
        if (POSTS.count(who, now) >= PhoneConfig.echoPostsPerHour()) {
            return refused(Outcome.TOO_FAST);
        }
        EchoBook book = EchoBook.get(server);
        if (book.suspended(who, now)) {
            return refused(Outcome.SUSPENDED);
        }
        Either<RelayPlanner.Route, RelayFailure> uplink = PhoneNetwork.uplink(server, player, held.phone(),
                held.record().airplane());
        if (uplink.right().isPresent()) {
            return refused(Outcome.NO_NETWORK);
        }
        // Une photo hors de la galerie du téléphone, d'un autre ou retirée : la même réponse que pour une photo inconnue.
        if (photo != null && !(PhotoAccess.staffMaySee(server, photo)
                && PhoneGallery.get(server).contains(held.session().phoneId(), photo))) {
            return refused(Outcome.NOT_IN_GALLERY);
        }
        long day = EchoRules.dayOf(now, EconomyCalendar.configuredZone());
        if (asOfficial) {
            if (!(player.hasPermissions(2) || RoleGate.isMayor(player))) {
                return refused(Outcome.NOT_OFFICIAL);
            }
            if (book.officialToday(day) >= PhoneConfig.echoOfficialPerDay()) {
                return refused(Outcome.OFFICIAL_LIMIT);
            }
        }
        // Tout est en règle : on compte, on paie, on écrit.
        if (!POSTS.allow(who, now, PhoneConfig.echoPostsPerHour())) {
            return refused(Outcome.TOO_FAST);
        }
        PhoneNetwork.uplinkSent(server, uplink.left().get(),
                photo == null ? PhoneConfig.antennaMessageFe() : PhoneConfig.antennaPhotoMessageFe());
        String name = player.getGameProfile().getName();
        List<UUID> mentioned = mentionsIn(server, text, who);
        EchoPost post = new EchoPost(UUID.randomUUID(), who, name, asOfficial, text, photo, false, now, mentioned,
                false);
        for (EchoPost dropped : book.add(post, PhoneConfig.echoPostsMax())) {
            afterDropped(server, dropped);
        }
        if (asOfficial) {
            book.noteOfficial(day);
            ModerationLog.get(server).add(new ModerationLog.Line(now, ModerationLog.Family.ECHO,
                    ModerationLog.Kind.OFFICIAL_POSTED, post.id(), who, name, null));
        }
        LOGGER.info("Echo : publication {} ({} caracteres, photo {}, officielle {})", shortId(post.id()), text.length(),
                photo != null, asOfficial);
        if (photo != null) {
            makeThumb(server, post);
        }
        notifyMentioned(server, book, post, now);
        return new Published(Outcome.POSTED, post.id());
    }

    private static Published refused(Outcome outcome) {
        return new Published(outcome, null);
    }

    /**
     * Une publication de la Mairie (annonces : taxe, suppression d'opérateur, annonce du maire), sans joueur ni
     * téléphone ni coût ; elle ne compte pas au plafond du maire. Vide si le texte est vide ou trop long.
     */
    public static Optional<UUID> publishOfficial(MinecraftServer server, String text, Origin origin) {
        Optional<String> cleaned = MessageRules.clean(text, PhoneConfig.echoMaxText());
        if (cleaned.isEmpty() || cleaned.get().isEmpty() || origin == null) {
            return Optional.empty();
        }
        long now = EconomyClock.now();
        EchoBook book = EchoBook.get(server);
        EchoPost post = new EchoPost(UUID.randomUUID(), SYSTEM_AUTHOR, "", true, cleaned.get(), null, false, now,
                List.of(), false);
        for (EchoPost dropped : book.add(post, PhoneConfig.echoPostsMax())) {
            afterDropped(server, dropped);
        }
        ModerationLog.get(server).add(new ModerationLog.Line(now, ModerationLog.Family.ECHO,
                ModerationLog.Kind.OFFICIAL_POSTED, post.id(), null, "", null));
        return Optional.of(post.id());
    }

    /** Les joueurs connus du serveur que ce texte mentionne (sans l'auteur), {@code echoMentionsMax} noms examinés. */
    private static List<UUID> mentionsIn(MinecraftServer server, String text, UUID author) {
        List<UUID> out = new ArrayList<>();
        for (String name : EchoRules.mentionNames(text, PhoneConfig.echoMentionsMax())) {
            PowerPairing.knownPlayer(server, name).map(GameProfile::getId).ifPresent(id -> {
                if (!id.equals(author) && !out.contains(id)) {
                    out.add(id);
                }
            });
        }
        return out;
    }

    private static void notifyMentioned(MinecraftServer server, EchoBook book, EchoPost post, long now) {
        for (UUID id : post.mentions()) {
            ServerPlayer target = server.getPlayerList().getPlayer(id);
            if (target != null) {
                // En ligne : annoncée tout de suite ; la connexion suivante ne la redira pas.
                book.markMentionsNoticed(id, now);
                announce(listener -> listener.mentioned(id, post.id()));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Vignettes
    // ---------------------------------------------------------------------------------------------

    private static void makeThumb(MinecraftServer server, EchoPost post) {
        UUID photo = post.photo();
        PhotoStore.Engine engine = PhotoStore.engine(server);
        EchoThumbs.create(engine, photo, PhoneConfig.echoThumbWidth(), PhoneConfig.echoThumbMaxBytes(), ok -> {
            Optional<EchoPost> now = EchoBook.get(server).visible(post.id());
            boolean wanted = now.isPresent() && photo.equals(now.get().photo());
            if (ok && wanted) {
                EchoBook.get(server).replace(now.get().withPhoto(photo, true));
            } else if (ok) {
                // La publication a disparu (ou perdu sa photo) pendant le travail : la vignette n'a plus de raison d'être.
                EchoThumbs.delete(engine, photo);
            }
        });
    }

    /** Une publication tombée du plafond ou périmée : sa vignette part, ses lecteurs sont prévenus. */
    private static void afterDropped(MinecraftServer server, EchoPost post) {
        // Une autre publication visible qui cite la même photo garde sa vignette (le fichier est celui de la photo).
        if (post.photo() != null && !EchoBook.get(server).referencedPhotos().contains(post.photo())) {
            EchoThumbs.delete(PhotoStore.engine(server), post.photo());
        }
        announce(listener -> listener.postRemoved(post.id()));
    }

    /**
     * Les octets de la vignette de cette photo pour ce joueur, au tic suivant ({@code done}) : seulement si une
     * publication visible la cite avec une vignette prête, et que sa session a du réseau ; sinon, et sans le dire,
     * rien. Vrai si une lecture est lancée.
     */
    public static boolean readThumb(ServerPlayer player, PhoneSession session, UUID photo,
            Consumer<Optional<byte[]>> done) {
        if (!maySeePublished(player, session, photo)) {
            return false;
        }
        MinecraftServer server = player.server;
        boolean ready = EchoBook.get(server).all().stream()
                .anyMatch(p -> !p.removed() && photo.equals(p.photo()) && p.hasThumb());
        if (!ready) {
            return false;
        }
        EchoThumbs.read(PhotoStore.engine(server), photo, PhoneConfig.echoThumbMaxBytes(), done);
        return true;
    }

    /**
     * Cette photo est-elle citée par une publication visible, et ce joueur peut-il la voir (session ouverte, écran
     * déverrouillé, batterie, réseau) ? Le droit de voir d'{@link PhotoAccess#maySee} pour les photos d'Écho.
     */
    public static boolean maySeePublished(ServerPlayer player, PhoneSession session, UUID photo) {
        if (player == null || player instanceof FakePlayer || session == null || photo == null) {
            return false;
        }
        MinecraftServer server = player.server;
        if (EchoBook.get(server).all().stream().noneMatch(p -> !p.removed() && photo.equals(p.photo()))) {
            return false;
        }
        return SocialGate.check(player, session.id(), true).ok();
    }

    /** L'équipe retire une photo : les publications qui la citent la perdent, leur vignette part. */
    private static void onPhotoRemoved(UUID photo) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        EchoBook book = EchoBook.get(server);
        for (EchoPost post : book.all()) {
            if (photo.equals(post.photo())) {
                book.replace(post.withPhoto(null, false));
                announce(listener -> listener.photoRemoved(post.id()));
            }
        }
        EchoThumbs.delete(PhotoStore.engine(server), photo);
    }

    // ---------------------------------------------------------------------------------------------
    // Lire
    // ---------------------------------------------------------------------------------------------

    /**
     * Une page du fil, la plus récente d'abord, {@code max} publications au plus (au plus {@value #PAGE_MAX}), après la
     * publication {@code before} (nul : depuis la plus récente). Ouvrir « Mentions » depuis le haut les compte comme vues.
     */
    public static List<EchoView> page(ServerPlayer player, Feed feed, @Nullable UUID before, int max) {
        if (player == null || player instanceof FakePlayer || feed == null) {
            return List.of();
        }
        MinecraftServer server = player.server;
        EchoBook book = EchoBook.get(server);
        UUID who = player.getUUID();
        long now = EconomyClock.now();
        List<EchoPost> posts = book.newestFirst(switch (feed) {
            case ALL -> p -> true;
            case MENTIONS -> p -> p.mentions().contains(who);
            case MINE -> p -> p.author().equals(who);
        }, before, Math.max(0, Math.min(max, PAGE_MAX)));
        if (feed == Feed.MENTIONS && before == null) {
            book.markMentionsSeen(who, now);
        }
        List<EchoView> out = new ArrayList<>(posts.size());
        for (EchoPost p : posts) {
            out.add(view(server, book, p, who, now));
        }
        return out;
    }

    /** La vue d'une publication pour un lecteur ; vide si elle n'existe pas ou est retirée. */
    public static Optional<EchoView> view(ServerPlayer player, UUID post) {
        if (player == null || player instanceof FakePlayer) {
            return Optional.empty();
        }
        EchoBook book = EchoBook.get(player.server);
        return book.visible(post).map(p -> view(player.server, book, p, player.getUUID(), EconomyClock.now()));
    }

    private static EchoView view(MinecraftServer server, EchoBook book, EchoPost p, UUID viewer, long now) {
        UUID photo = p.photo();
        boolean photoAlive = photo != null
                && PhotoStore.engine(server).index().get(photo).filter(PhotoIndex.Entry::live).isPresent();
        return new EchoView(p.id(), p.official() ? OFFICIAL_NAME : p.authorName(), p.official(), p.text(),
                photoAlive ? photo : null, photoAlive && p.hasThumb(),
                EchoRules.minute(EchoRules.clampAt(p.at(), now)), book.likeCount(p.id()), book.liked(p.id(), viewer),
                p.author().equals(viewer));
    }

    /** Les mentions que ce joueur n'a pas encore vues (la pastille de l'icône). */
    public static int unreadMentions(UUID player, MinecraftServer server) {
        EchoBook book = EchoBook.get(server);
        return book.mentionsAfter(player, book.mentionsSeen(player));
    }

    // ---------------------------------------------------------------------------------------------
    // Aimer, supprimer
    // ---------------------------------------------------------------------------------------------

    /**
     * Pose ou retire le « j'aime » de ce joueur ; un deuxième « j'aime » n'en fait pas deux ({@link
     * LikeOutcome#UNCHANGED}, qui ne coûte rien au frein). {@code echoLikesPerHour} changements par heure ; un compte
     * suspendu n'aime plus. Une publication retirée ou inconnue : {@link LikeOutcome#NO_SUCH_POST}.
     */
    public static LikeOutcome like(ServerPlayer player, UUID post, boolean on) {
        if (player == null || player instanceof FakePlayer || post == null) {
            return LikeOutcome.REFUSED;
        }
        MinecraftServer server = player.server;
        EchoBook book = EchoBook.get(server);
        UUID who = player.getUUID();
        long now = EconomyClock.now();
        if (book.visible(post).isEmpty()) {
            return LikeOutcome.NO_SUCH_POST;
        }
        if (book.suspended(who, now)) {
            return LikeOutcome.SUSPENDED;
        }
        if (book.liked(post, who) == on) {
            return LikeOutcome.UNCHANGED;
        }
        if (!LIKES.allow(who, now, PhoneConfig.echoLikesPerHour())) {
            return LikeOutcome.TOO_FAST;
        }
        return book.setLike(post, who, on) ? LikeOutcome.DONE : LikeOutcome.UNCHANGED;
    }

    /**
     * Supprime la publication de ce joueur (jamais celle d'un autre : la même réponse qu'une publication inconnue).
     * Elle disparaît pour tous, avec ses « j'aime » et sa vignette ; sa photo cesse d'être retenue et sera balayée si
     * rien d'autre ne la cite. Une ligne {@code DELETED} reste au journal de modération.
     */
    public static boolean delete(ServerPlayer player, UUID post) {
        if (player == null || player instanceof FakePlayer || post == null) {
            return false;
        }
        MinecraftServer server = player.server;
        EchoBook book = EchoBook.get(server);
        Optional<EchoPost> found = book.get(post).filter(p -> p.author().equals(player.getUUID()));
        if (found.isEmpty() || found.get().removed()) {
            return false;
        }
        book.remove(post);
        ModerationLog.get(server).add(new ModerationLog.Line(EconomyClock.now(), ModerationLog.Family.ECHO,
                ModerationLog.Kind.DELETED, post, player.getUUID(), player.getGameProfile().getName(), null));
        afterDropped(server, found.get());
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Modération par l'équipe (lot T5, tâche 3)
    // ---------------------------------------------------------------------------------------------

    /** Le membre de l'équipe « sans joueur » (console, RCON) au journal de modération : une valeur fixe, jamais une identité. */
    public static final UUID CONSOLE = new UUID(0L, 0L);

    /**
     * L'équipe retire une publication : elle disparaît de tous les fils (« Tout », « Mentions », « Mes publications »),
     * perd ses « j'aime » et la rétention de sa photo, sa vignette part si aucune autre publication visible ne la cite, les
     * lecteurs branchés sont prévenus ({@link EchoListener#postRemoved}). L'auteur reçoit un avis sans le nom du membre de
     * l'équipe : tout de suite s'il est en ligne, à sa connexion sinon (un auteur « système » n'en a pas). Une ligne
     * {@code REMOVED} reste au journal de modération, avec l'auteur réel et le membre de l'équipe ({@code staff}).
     * Faux (rien fait) si la publication n'existe pas ou est déjà retirée. Fil du serveur.
     */
    public static boolean remove(MinecraftServer server, UUID post, UUID staff) {
        if (server == null || post == null || staff == null) {
            return false;
        }
        EchoBook book = EchoBook.get(server);
        Optional<EchoPost> gone = book.retire(post);
        if (gone.isEmpty()) {
            return false;
        }
        EchoPost p = gone.get();
        boolean system = SYSTEM_AUTHOR.equals(p.author());
        ModerationLog.get(server).add(new ModerationLog.Line(EconomyClock.now(), ModerationLog.Family.ECHO,
                ModerationLog.Kind.REMOVED, p.id(), system ? null : p.author(), p.authorName(), staff));
        afterDropped(server, p);
        if (!system) {
            ServerPlayer author = server.getPlayerList().getPlayer(p.author());
            if (author != null) {
                author.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice"));
            } else {
                book.addRemovalNotice(p.author());
            }
        }
        LOGGER.info("Echo : publication {} retiree par l'equipe", shortId(p.id()));
        return true;
    }

    /**
     * Suspend le compte Écho de ce joueur : il ne publie plus et n'aime plus, ses publications restent visibles
     * (l'équipe les retire à part). {@code hours} vide : « toujours » ; sinon cette durée, ramenée à un an au plus. Une
     * suspension déjà en cours est remplacée. Rend l'instant de fin ({@link EchoRules#FOREVER} pour « toujours »). Une
     * ligne {@code SUSPENDED} reste au journal. Le joueur, s'il est connecté, en est prévenu avec la durée, sans le nom
     * de qui l'a posée ; hors ligne, rien (réponse de Killian, 03/12). Fil du serveur.
     */
    public static long suspend(MinecraftServer server, UUID target, String targetName, java.util.OptionalLong hours,
            UUID staff) {
        long now = EconomyClock.now();
        long until = hours.isPresent() ? EchoRules.suspensionUntil(now, hours.getAsLong()) : EchoRules.FOREVER;
        EchoBook.get(server).suspend(target, until);
        ModerationLog.get(server).add(new ModerationLog.Line(now, ModerationLog.Family.ECHO,
                ModerationLog.Kind.SUSPENDED, target, target, targetName, staff));
        ServerPlayer online = server.getPlayerList().getPlayer(target);
        if (online != null) {
            online.sendSystemMessage(until == EchoRules.FOREVER
                    ? Component.translatable(MESSAGE + "suspended_notice_forever")
                    : Component.translatable(MESSAGE + "suspended_notice", (until - now) / HOUR));
        }
        LOGGER.info("Echo : un compte suspendu par l'equipe");
        return until;
    }

    /** Lève la suspension de ce joueur. Faux (rien fait, rien au journal) s'il n'était pas suspendu à cet instant. */
    public static boolean lift(MinecraftServer server, UUID target, String targetName, UUID staff) {
        EchoBook book = EchoBook.get(server);
        long now = EconomyClock.now();
        boolean wasSuspended = book.suspended(target, now);
        boolean had = book.lift(target);
        if (!wasSuspended) {
            return false;
        }
        ModerationLog.get(server).add(new ModerationLog.Line(now, ModerationLog.Family.ECHO, ModerationLog.Kind.LIFTED,
                target, target, targetName, staff));
        return had;
    }

    // ---------------------------------------------------------------------------------------------
    // Purge et évènements
    // ---------------------------------------------------------------------------------------------

    /**
     * Les publications de plus de {@code echoKeepDays} jours et celles au-delà de {@code echoPostsMax} tombent ; les
     * suspensions finies sont oubliées ; les vignettes qu'aucune publication ne cite sont effacées. Rend le nombre de
     * publications tombées.
     */
    public static int purge(MinecraftServer server) {
        EchoBook book = EchoBook.get(server);
        long now = EconomyClock.now();
        int keepDays = PhoneConfig.echoKeepDays();
        List<EchoPost> dropped = new ArrayList<>();
        for (EchoPost p : book.all()) {
            if (EchoRules.expired(p.at(), now, keepDays)) {
                book.remove(p.id());
                dropped.add(p);
            }
        }
        dropped.addAll(book.trim(PhoneConfig.echoPostsMax()));
        for (EchoPost p : dropped) {
            afterDropped(server, p);
        }
        book.forgetEndedSuspensions(now);
        EchoThumbs.sweep(PhotoStore.engine(server), thumbsToKeep(book), null);
        return dropped.size();
    }

    private static java.util.Set<UUID> thumbsToKeep(EchoBook book) {
        return book.referencedPhotos();
    }

    private static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        EchoBook book = EchoBook.get(player.server);
        UUID who = player.getUUID();
        int removed = book.takeRemovalNotices(who);
        if (removed == 1) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice"));
        } else if (removed > 1) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice_many", removed));
        }
        long since = Math.max(book.mentionsSeen(who), book.mentionsNoticed(who));
        int news = book.mentionsAfter(who, since);
        if (news > 0) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "mentions_notice", news));
            book.markMentionsNoticed(who, EconomyClock.now());
        }
    }

    private static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        lastPurgeDay = today();
        purge(server);
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % TICK_PERIOD != 0) {
            return;
        }
        long now = EconomyClock.now();
        POSTS.purge(now);
        LIKES.purge(now);
        long day = today();
        if (lastPurgeDay != Long.MIN_VALUE && day != lastPurgeDay) {
            lastPurgeDay = day;
            purge(event.getServer());
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        resetThrottles();
        lastPurgeDay = Long.MIN_VALUE;
    }

    private static long today() {
        ZoneId zone = EconomyCalendar.configuredZone();
        return EchoRules.dayOf(EconomyClock.now(), zone);
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }
}
