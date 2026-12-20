package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.client.web.WebBridge;
import dev.oneforallsurvival.client.web.WebFailure;
import dev.oneforallsurvival.client.web.WebFallbackNotice;
import dev.oneforallsurvival.client.web.WebPages;
import dev.oneforallsurvival.client.web.WebScreen;
import dev.oneforallsurvival.client.web.WebScript;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.net.OperatorActionPacket;
import dev.oneforallsurvival.phone.net.OperatorNoticePacket;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.client.PhotoClient;
import dev.oneforallsurvival.phone.photo.client.PhotoFetcher;
import dev.oneforallsurvival.phone.vocal.client.VoiceClient;
import java.util.UUID;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Le téléphone dans le navigateur du jeu : la page {@code phone/index.html} (propriété de développement
 * {@code oneforallsurvival.phonePage} pour une autre page du mod) dans le cadre de {@link PhoneFrameLayout}, entourée de
 * {@code phone_frame.png}. Chaque état du serveur est passé à {@code window.phone.render} ; chaque message de la page
 * est relu par {@link PhoneBridgeMessages} avant de partir. La dernière mise en page reçue ({@code layout}, en px CSS)
 * est gardée pour un automate ({@link #rects()}). Si le navigateur ne sert pas, l'écran de repli prend la suite sur le
 * même état. Aucun message de la page n'est écrit au journal (il peut contenir un code).
 *
 * <p>Appli « Antenne » (lot T2, tâche 10) : chaque vue de source {@code PHONE} part à {@code window.phone.antenna}
 * ({@link OperatorViewJson}), {@code null} à la fermeture par le serveur ; le retour d'un geste à
 * {@code window.phone.antennaStatus} ; les gestes {@code op*} de la page sont relus par {@link AntennaBridgeMessages} au
 * numéro du panneau que cet écran tient, jamais à celui de la page.
 *
 * <p>Lot T3, tâche 4b : chaque état d'appel part à {@code window.phone.call} et son carnet à {@code window.phone.directory}
 * ({@link PhoneCallJson}) ; les gestes d'appel et de carnet de la page sont relus par {@link CallBridgeMessages}, le
 * numéro de l'appel visé pris au dernier état reçu.
 *
 * <p>Retours d'essai du 27/11 : les touches du téléphone sont traduites ici ({@link PhoneKeys#press}) et données à la
 * page par {@code window.phone.key}, jamais aussi au navigateur ; un champ de texte qui a la main (message
 * {@code textFocus} de la page, relu par {@link PhoneBridgeMessages#textFocus}) garde sa saisie. Les touches « parler »
 * et « chuchoter » du voice chat ne sont pas prises : l'événement clavier de Forge part, que Simple Voice Chat écoute.
 * Rien de ce qui est tapé n'est écrit au journal.
 */
public final class PhoneWebScreen extends WebScreen implements PhoneClient.Shown {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-phone");
    static final ResourceLocation FRAME = new ResourceLocation("oneforallsurvival", "textures/gui/phone_frame.png");
    /** Taille de {@code phone_frame.png} et de son bord (l'écran fait 112 x 244 au milieu). */
    static final int FRAME_TEX_W = 124;
    static final int FRAME_TEX_H = 256;
    static final int FRAME_TEX_BORDER = 6;
    private static final String PAGE_PROPERTY = "oneforallsurvival.phonePage";
    private static final String DEFAULT_PAGE = "phone/index.html";

    private PhoneStatePacket state;
    private static final int IMPORT_UPLOAD_BASE = 50_000;
    private static int importCount;
    /** Le numéro de l'envoi de l'image importée en cours, {@code -1} sans import. */
    private int importUpload = -1;
    /** Le vocal à lire dès qu'il est reçu. */
    @Nullable private UUID autoPlay;
    private int voiceTicks;
    /** Une couche de la conversation (image en grand, feuille, menu « + », enregistrement) est ouverte dans la page. */
    private boolean overlayOpen;
    /** L'issue de l'ouverture (Face ID), due à la page : tout état montré passe par elle. */
    private final OpeningOutcome opening;
    /** L'heure locale ({@code System.currentTimeMillis()}) à la réception de {@link #state}, pour l'heure du serveur. */
    private long stateAt = System.currentTimeMillis();
    /** Lot T3 : le dernier état d'appel reçu (nul avant le premier). */
    @Nullable private PhoneCallStatePacket call = PhoneClient.lastCall().orElse(null);
    private Map<String, int[]> rects = Map.of();
    private boolean byServer;
    private boolean toFallback;
    /** Le viseur de l'appareil photo prend la suite : la session du téléphone reste ouverte (lot T4, tâche 5). */
    private boolean toCamera;
    /** Les images que la page voit, demandées au serveur trois à la fois (lot T4, tâche 6). */
    private final PhotoFetcher fetcher = new PhotoFetcher();
    /** Lot T5 : les vignettes d'Écho qu'on voit, par la même file du serveur que les images. */
    private final PhotoFetcher thumbs = new PhotoFetcher();
    /** Lot T5 : les numéros que la page d'Écho voit à la place des identifiants. */
    private final EchoRefs echo = new EchoRefs();
    /** Lot T5 : les numéros que la page d'Ombre voit à la place des identifiants de messages. */
    private final ShadowRefs shadow = new ShadowRefs();
    /** Lot T5, tâche 12 : les numéros et les morceaux de l'App Store et de ses applis. */
    private final StoreRefs store = new StoreRefs();
    private final TownController town = new TownController(() -> state.session(), PhoneClient::sendTown,
            (key, args) -> net.minecraft.client.resources.language.I18n.get(key, args),
            amount -> dev.oneforallsurvival.economy.CoinMath.format(amount).getString(),
            millis -> TownTimes.when(millis, state.zoneOffsetSeconds()),
            dev.oneforallsurvival.economy.EconomyConfig::treasuryReasonMax);
    /** Lot T5 : le brouillon de notes gardé a été rendu à cette page. */
    private boolean draftGiven;
    /** Lot T5 : la photo ouverte en entier dans Écho, ou nulle. */
    @Nullable private UUID echoFull;
    /** Les photos que les applications Photos et Messages ont demandées (leur dernière demande). */
    private java.util.Set<UUID> pageWants = java.util.Set.of();
    /** Le panneau de l'appli « Antenne » montré par la page (son numéro), et sa dernière vue. */
    private final AntennaSession antenna = new AntennaSession();
    @Nullable private OperatorView antennaView;
    /** Le champ de saisie de la page qui a la main (dernier {@code textFocus} reçu). */
    private PhoneKeys.Field textFocus = PhoneKeys.Field.NONE;
    private final PhoneKeys.Held held = new PhoneKeys.Held();
    private final PhoneKeys.Typed typed = new PhoneKeys.Typed();

    public PhoneWebScreen(PhoneStatePacket state) {
        this(state, new Bridge());
    }

    private PhoneWebScreen(PhoneStatePacket state, Bridge bridge) {
        super(Component.translatable("item.oneforallsurvival.phone"), page(), bridge);
        this.state = state;
        this.opening = new OpeningOutcome(state);
        bridge.screen = this;
        VoiceClient.listen(voiceListener);
    }

    /** La page ouverte : celle du téléphone, ou une autre page du mod donnée par la propriété de développement. */
    static String page() {
        String asked = System.getProperty(PAGE_PROPERTY);
        if (asked != null && !asked.isBlank()) {
            try {
                return WebPages.url(asked.trim());
            } catch (IllegalArgumentException e) {
                LOG.warn("[telephone] page de développement refusée : {}", asked);
            }
        }
        return WebPages.url(DEFAULT_PAGE);
    }

    // --- PhoneClient.Shown -----------------------------------------------------------------------------------------

    @Override
    public int session() {
        return state.session();
    }

    @Override
    public void show(PhoneStatePacket next) {
        state = next;
        stateAt = System.currentTimeMillis();
        if (isReady()) {
            render();
        }
    }

    @Override
    public void closedByServer() {
        byServer = true;
    }

    /**
     * Lot T3, tâche 4b : l'état d'appel part à {@code window.phone.call} ({@link PhoneCallJson}, un appel porté par un
     * autre téléphone y arrive vide), le carnet qu'il porte à {@code window.phone.directory}.
     */
    @Override
    public void showCall(PhoneCallStatePacket next) {
        call = next;
        if (isReady()) {
            pushCall(next);
        }
    }

    /**
     * Retours d'essai du 27/11 : la liste « Partager mon numéro » part à {@code window.phone.share}
     * ({@link PhoneCallJson#share}).
     */
    @Override
    public void showShare(dev.oneforallsurvival.phone.call.PhoneSharePacket share) {
        if (isReady()) {
            run(WebScript.call("phone.share", PhoneCallJson.share(share, share.message().getString())));
        }
    }

    /**
     * Lot T3, tâche 10 : un état de la messagerie part à {@code window.phone.messages} ({@link PhoneMessageJson}).
     */
    @Override
    public void showMessage(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket next) {
        if (isReady()) {
            run(WebScript.call("phone.messages", PhoneMessageJson.toJson(next, next.message().getString())));
        }
    }

    /**
     * Lot T5, tâche 10 : un état d'Écho part à {@code window.phone.echo} ({@link EchoBridgeMessages#state}), les
     * identifiants remplacés par les numéros de cet écran. Une page reçue permet de redemander ses images.
     */
    @Override
    public void showEcho(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket next) {
        if (next.body() instanceof dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Page p
                && p.issue() == dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Issue.OK) {
            p.posts().forEach(post -> {
                if (post.photo() != null) {
                    PhotoClient.retry(post.photo());
                }
            });
        }
        pushEcho(EchoBridgeMessages.state(next.body(), echo, dev.oneforallsurvival.phone.PhoneConfig.echoMaxText()));
    }

    private void pushEcho(JsonObject message) {
        if (isReady()) {
            run(WebScript.call("phone.echo", message));
        }
    }

    /**
     * Lot T5, tâche 11 : un état d'Ombre part à {@code window.phone.shadow} ({@link ShadowBridgeMessages#state}), les
     * identifiants de messages remplacés par les numéros de cet écran.
     */
    @Override
    public void showShadow(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket next) {
        if (isReady()) {
            run(WebScript.call("phone.shadow", ShadowBridgeMessages.state(next.body(), shadow,
                    dev.oneforallsurvival.phone.PhoneConfig.shadowMaxText(),
                    dev.oneforallsurvival.phone.PhoneConfig.shadowKeepHours())));
        }
    }

    /** Lot Maire M4 : la réponse de l'appli Mairie ; la page reçoit l'écran tout écrit ({@link TownController}). */
    @Override
    public void showTown(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket next) {
        town.accept(next);
        pushTown();
    }

    private void pushTown() {
        if (isReady()) {
            run(WebScript.call("phone.town", TownBridgeMessages.screen(town.screen())));
        }
    }

    /**
     * Lot T5, tâche 12 : un état de l'App Store ou d'une de ses applis part à {@code window.phone.store}
     * ({@link StoreBridgeMessages#state}) ; les prix des applis sont écrits par le jeu, en coupures.
     */
    @Override
    public void showStore(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket next) {
        StoreBridgeMessages.state(next.body(), store, new StoreBridgeMessages.Settings(
                        dev.oneforallsurvival.phone.PhoneConfig.adsActivePerPlayer(),
                        dev.oneforallsurvival.phone.PhoneConfig.adsKeepDays(),
                        dev.oneforallsurvival.phone.PhoneConfig.noteMaxText(),
                        dev.oneforallsurvival.phone.PhoneConfig.notesPerPhone()),
                        amount -> dev.oneforallsurvival.economy.CoinMath.format(amount).getString())
                .ifPresent(message -> {
                    if (isReady()) {
                        run(WebScript.call("phone.store", message));
                    }
                });
    }

    /** La vignette d'une photo, à chaque publication vue qui la porte. */
    private void pushThumb(UUID photo) {
        for (int post : echo.postsShowing(photo)) {
            pushEcho(EchoBridgeMessages.image("THUMB", post, PhotoClient.thumb(photo))
                    .orElseGet(() -> EchoBridgeMessages.about("THUMB_MISSING", post)));
        }
    }

    /** La photo ouverte en entier dans Écho : l'image réduite pour la page, ou « introuvable ». */
    private void pushEchoFull(UUID photo) {
        byte[] forPage = forPage(photo).orElse(null);
        for (int post : echo.postsShowing(photo)) {
            pushEcho(EchoBridgeMessages.image("IMAGE", post, forPage)
                    .orElseGet(() -> EchoBridgeMessages.about("IMAGE_MISSING", post)));
        }
    }

    private void pushEchoFullMissing(UUID photo) {
        echo.postsShowing(photo).forEach(post -> pushEcho(EchoBridgeMessages.about("IMAGE_MISSING", post)));
    }

    /**
     * Une photo que seule l'appli Écho connaît : rien d'elle (son identifiant compris) ne part aux applications Photos
     * et Messages.
     */
    private boolean echoOnly(UUID photo) {
        return (photo.equals(echoFull) || !echo.postsShowing(photo).isEmpty()) && !pageWants.contains(photo)
                && PhotoClient.gallery().stream().noneMatch(ref -> ref.id().equals(photo));
    }

    /** Un geste d'Écho, relu : au serveur, ou aux vignettes et à l'image entière demandées par la page. */
    private void onEchoMessage(JsonObject message) {
        EchoBridgeMessages.toGesture(message, state.session(), echo).ifPresent(g -> {
            if (g instanceof EchoBridgeMessages.Gesture.Send s) {
                sendToServer(s.packet());
            } else if (g instanceof EchoBridgeMessages.Gesture.Thumbs t) {
                thumbs.want(t.photos());
                for (UUID photo : t.photos()) {
                    if (PhotoClient.thumb(photo) != null) {
                        pushThumb(photo);
                    } else if (PhotoClient.thumbMissing(photo)) {
                        echo.postsShowing(photo)
                                .forEach(post -> pushEcho(EchoBridgeMessages.about("THUMB_MISSING", post)));
                    }
                }
                pumpPhotos();
            } else if (g instanceof EchoBridgeMessages.Gesture.Full f) {
                echoFull = f.photo();
                if (echoFull == null) {
                    fetcher.want(java.util.List.of());
                } else if (PhotoClient.image(echoFull) != null) {
                    pushEchoFull(echoFull);
                } else {
                    PhotoClient.retry(echoFull);
                    fetcher.want(java.util.List.of(echoFull));
                    pumpPhotos();
                }
            }
        });
    }

    private void pushCall(PhoneCallStatePacket c) {
        run(WebScript.call("phone.call", callJson(c, c.message().getString())));
        PhoneCallJson.directoryOf(c).ifPresent(d -> run(WebScript.call("phone.directory", d)));
    }

    /**
     * L'état d'appel pour la page, avec les textes de FaceTime déjà traduits (lot T4, tâche 9) : la page n'en écrit
     * aucun elle-même.
     */
    private JsonObject callJson(PhoneCallStatePacket c, String message) {
        JsonObject v = PhoneCallJson.call(c, serverNow(), message);
        JsonObject texts = new JsonObject();
        String who = !c.name().isEmpty() ? c.name()
                : c.number().isEmpty() ? "—" : dev.oneforallsurvival.phone.net.SimNumbers.format(c.number());
        texts.addProperty("camera", Component.translatable(PhoneFallbackCall.KEY + "camera").getString());
        texts.addProperty("facetime", Component.translatable(PhoneFallbackCall.KEY + "facetime").getString());
        texts.addProperty("cameraOff", Component.translatable(PhoneFallbackCall.KEY + "camera_off", who).getString());
        boolean world = PhoneClientPrefs.instance().callWorld();
        texts.addProperty("world", Component.translatable("screen.oneforallsurvival.phone.call.world."
                + (world ? "on" : "off")).getString());
        v.addProperty("world", world);
        v.addProperty("worldAllowed", dev.oneforallsurvival.phone.PhoneConfig.callWorldAllowed());
        v.add("texts", texts);
        return v;
    }

    /**
     * Lot T4, tâche 9 : le personnage de l'autre bout, dessiné par le jeu par-dessus la page dans la boîte
     * {@code facetime-view} de la dernière mise en page, et sa propre vignette dans son coin.
     */
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        PhoneCallStatePacket c = call;
        int[] box = rects.get("facetime-view");
        if (box == null || c == null || !c.here() || c.phase() != PhoneCallStatePacket.Phase.ACTIVE || !isReady()) {
            return;
        }
        Rect f = currentFrame();
        double k = f.width() / (double) PhoneFrameLayout.PAGE_WIDTH;
        Rect view = new Rect(f.x() + (int) Math.round(box[0] * k), f.y() + (int) Math.round(box[1] * k),
                (int) Math.round(box[2] * k), (int) Math.round(box[3] * k));
        if (c.cameraTheirs()) {
            dev.oneforallsurvival.phone.client.facetime.FaceTimeRenderer.drawOther(g, view,
                    dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view());
        }
        if (c.cameraMine()) {
            dev.oneforallsurvival.phone.client.facetime.FaceTimeRenderer.drawSelf(g,
                    dev.oneforallsurvival.phone.client.facetime.FaceTimeLayout.selfRect(view));
        }
    }

    /** L'heure du serveur estimée : celle du dernier état, plus le temps écoulé ici depuis (aucune horloge à croire). */
    private long serverNow() {
        return state.serverMillis() + Math.max(0L, System.currentTimeMillis() - stateAt);
    }

    /** Le dernier état d'appel reçu par cet écran, ou nul (lu par un automate). */
    @Nullable
    public PhoneCallStatePacket call() {
        return call;
    }

    /**
     * Lot T4, tâche 6 : un état des photos (déjà rangé par {@code PhotoClient}) part à {@code window.phone.photos} : la
     * galerie, l'image qu'on attendait (en {@code data:}), « introuvable » ou « retirée ». Rien n'est écrit au journal.
     */
    @Override
    public void showMedia(PhoneMediaStatePacket media, PhotoClient.Event event) {
        switch (event) {
            case GALLERY -> push(MediaBridgeMessages.gallery(PhotoClient.gallery()));
            case OUTCOME -> {
                if (importUpload >= 0 && media.upload() == importUpload) {
                    importOutcome(media);
                } else {
                    push(MediaBridgeMessages.outcome(media.outcome().name()));
                }
            }
            case IMAGE_REQUESTED, IMAGE_PUSHED -> {
                fetcher.done(media.photo());
                if (media.photo().equals(echoFull)) {
                    pushEchoFull(media.photo());
                }
                if (event == PhotoClient.Event.IMAGE_PUSHED || !echoOnly(media.photo())) {
                    pushImage(media.photo());
                }
            }
            case MISSING -> {
                fetcher.done(media.photo());
                if (media.photo().equals(echoFull)) {
                    pushEchoFullMissing(media.photo());
                }
                if (!echoOnly(media.photo())) {
                    push(MediaBridgeMessages.missing(media.photo()));
                }
            }
            case REMOVED -> {
                fetcher.done(media.photo());
                thumbs.done(media.photo());
                if (media.photo().equals(echoFull)) {
                    pushEchoFullMissing(media.photo());
                }
                if (!echoOnly(media.photo())) {
                    push(MediaBridgeMessages.removed(media.photo()));
                }
            }
            case THUMB -> {
                thumbs.done(media.photo());
                pushThumb(media.photo());
            }
            case THUMB_MISSING -> {
                thumbs.done(media.photo());
                echo.postsShowing(media.photo())
                        .forEach(post -> pushEcho(EchoBridgeMessages.about("THUMB_MISSING", post)));
            }
            default -> {
            }
        }
        pumpPhotos();
    }

    private void push(JsonObject media) {
        if (isReady()) {
            run(WebScript.call("phone.photos", media));
        }
    }

    /** Les images déjà réduites pour la page (une par photo ; les 32 dernières lues). */
    private final java.util.Map<UUID, byte[]> pageImages = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<UUID, byte[]> eldest) {
            return size() > 32;
        }
    };

    /** L'image reçue de cette photo, réduite pour la page (gardée) ; vide si elle manque ou ne se lit pas. */
    private java.util.Optional<byte[]> forPage(UUID photo) {
        byte[] forPage = pageImages.get(photo);
        if (forPage == null) {
            byte[] image = PhotoClient.image(photo);
            if (image != null && dev.oneforallsurvival.phone.photo.VideoContainer.isVideo(image)) {
                // Une vidéo : la page reçoit son affiche, la première image ; les autres viennent à « Lire la vidéo ».
                java.util.List<byte[]> frames = dev.oneforallsurvival.phone.photo.VideoContainer.frames(image);
                image = frames.isEmpty() ? null : frames.get(0);
            }
            forPage = image == null ? null : PageImage.forPage(image).orElse(null);
            if (forPage != null) {
                pageImages.put(photo, forPage);
            }
        }
        return java.util.Optional.ofNullable(forPage);
    }

    private void pushImage(UUID photo) {
        if (PhotoClient.image(photo) != null) {
            byte[] forPage = forPage(photo).orElse(null);
            if (forPage == null) {
                push(MediaBridgeMessages.missing(photo));
                return;
            }
            MediaBridgeMessages.image(photo, forPage,
                    dev.oneforallsurvival.phone.photo.VideoContainer.header(PhotoClient.image(photo)).orElse(null))
                    .ifPresentOrElse(this::push, () -> push(MediaBridgeMessages.missing(photo)));
        }
    }

    /**
     * Demande au serveur les images voulues qui ne sont ni là, ni introuvables, ni retirées, puis les vignettes d'Écho
     * (trois en route au plus pour les deux ensemble : le serveur n'a qu'une file par joueur).
     * Une image déjà reçue n'est jamais redemandée ni renvoyée ici : {@link #wanted} la donne une fois à la page.
     */
    private void pumpPhotos() {
        for (UUID photo : fetcher.next(p -> PhotoClient.image(p) != null || PhotoClient.missing(p)
                || PhotoClient.removed(p), System.currentTimeMillis(), thumbs.inFlight())) {
            if (PhotoClient.request(photo)) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.fetch(state.session(), photo));
            } else {
                fetcher.done(photo);
            }
        }
        for (UUID photo : thumbs.next(p -> PhotoClient.thumb(p) != null || PhotoClient.thumbMissing(p)
                || PhotoClient.removed(p), System.currentTimeMillis(), fetcher.inFlight())) {
            PhoneClient.sendMedia(PhoneMediaUploadPacket.fetchThumb(state.session(), photo));
        }
    }

    /** Ce que la page veut voir : ce que le client sait déjà lui part tout de suite (une fois), le reste est demandé. */
    private void wanted(java.util.List<UUID> photos) {
        pageWants = java.util.Set.copyOf(photos);
        fetcher.want(photos);
        for (UUID photo : photos) {
            if (PhotoClient.image(photo) != null) {
                pushImage(photo);
            } else if (PhotoClient.removed(photo)) {
                push(MediaBridgeMessages.removed(photo));
            } else if (PhotoClient.missing(photo)) {
                push(MediaBridgeMessages.missing(photo));
            }
        }
        pumpPhotos();
    }

    @Override
    public void tick() {
        super.tick();
        if (fetcher.inFlight() > 0 || thumbs.inFlight() > 0 || isReady()) {
            pumpPhotos();
        }
        pumpVoice();
    }

    // --- Vocaux, import d'image du PC (bouton « + » de Messages) ---------------------------------------------------

    /** Un tic sur trois : la durée et le niveau du micro, ou l'avancée de la lecture, vont à la page. */
    private void pumpVoice() {
        if (!isReady() || ++voiceTicks % 3 != 0) {
            return;
        }
        if (VoiceClient.recording()) {
            pushVoice(VoiceBridgeMessages.recording(VoiceClient.recordingMillis(), VoiceClient.recordingLevel(),
                    VoiceClient.recordingFull()));
        }
        UUID playing = VoiceClient.playingId();
        if (playing != null) {
            pushVoice(VoiceBridgeMessages.playing(playing, VoiceClient.playingMillis(),
                    VoiceClient.playingTotalMillis()));
        }
        UUID ended = VoiceClient.pollEnded();
        if (ended != null) {
            pushVoice(VoiceBridgeMessages.withId("ENDED", ended));
        }
    }

    private void pushVoice(JsonObject message) {
        if (isReady()) {
            run(WebScript.call("phone.voice", message));
        }
    }

    private final VoiceClient.Listener voiceListener = new VoiceClient.Listener() {
        @Override
        public void voiceReady(UUID voice) {
            pushVoice(VoiceBridgeMessages.withId("READY", voice));
            if (voice.equals(autoPlay)) {
                autoPlay = null;
                playVoice(voice);
            }
        }

        @Override
        public void voiceMissing(UUID voice) {
            if (voice.equals(autoPlay)) {
                autoPlay = null;
            }
            pushVoice(VoiceBridgeMessages.withId("MISSING", voice));
        }
    };

    private void playVoice(UUID voice) {
        if (!VoiceClient.play(voice)) {
            pushVoice(VoiceBridgeMessages.withId("PLAY_ERROR", voice));
        }
    }

    /** Un geste du micro, de la lecture ou de l'import, relu ; le serveur rejoue tout ce qui s'envoie. */
    private void onVoiceMessage(JsonObject message) {
        VoiceBridgeMessages.toGesture(message).ifPresent(g -> {
            if (state.lock() != PhoneStatePacket.Lock.UNLOCKED) {
                return;
            }
            if (g instanceof VoiceBridgeMessages.Gesture.Record) {
                if (!VoiceClient.startRecording()) {
                    JsonObject error = VoiceBridgeMessages.of("REC_ERROR");
                    error.addProperty("reason", "NO_MIC");
                    pushVoice(error);
                }
            } else if (g instanceof VoiceBridgeMessages.Gesture.Send s) {
                VoiceClient.Stop result = VoiceClient.finishRecording(state.session(), s.number());
                pushVoice(VoiceBridgeMessages.of(result == VoiceClient.Stop.SENT ? "SENT"
                        : result == VoiceClient.Stop.TOO_SHORT ? "SHORT" : "REC_ERROR"));
            } else if (g instanceof VoiceBridgeMessages.Gesture.Cancel) {
                VoiceClient.cancelRecording();
            } else if (g instanceof VoiceBridgeMessages.Gesture.Play p) {
                if (VoiceClient.note(p.id()) != null) {
                    playVoice(p.id());
                } else {
                    autoPlay = p.id();
                    VoiceClient.request(state.session(), p.id());
                    if (VoiceClient.missing(p.id())) {
                        autoPlay = null;
                        pushVoice(VoiceBridgeMessages.withId("MISSING", p.id()));
                    }
                }
            } else if (g instanceof VoiceBridgeMessages.Gesture.StopPlay) {
                VoiceClient.stopPlayback();
            } else if (g instanceof VoiceBridgeMessages.Gesture.ImportImage) {
                importImage();
            } else if (g instanceof VoiceBridgeMessages.Gesture.Overlay o) {
                overlayOpen = o.open();
            }
        });
    }

    /** « Image de cet ordinateur » : la boîte de choix du système, puis l'envoi comme une photo ; la page suit l'issue. */
    private void importImage() {
        if (importUpload >= 0 || minecraft == null) {
            return;
        }
        importUpload = IMPORT_UPLOAD_BASE + (importCount++ % 1000);
        pushVoice(VoiceBridgeMessages.importing("WAIT", "", null));
        int session = state.session();
        ImageImport.pick(result -> minecraft.execute(() -> {
            if (minecraft.screen != this || importUpload < 0) {
                importUpload = -1;
                return;
            }
            if (result.jpeg() == null) {
                importUpload = -1;
                pushVoice(VoiceBridgeMessages.importing("FAIL", result.reason(), null));
                return;
            }
            pushVoice(VoiceBridgeMessages.importing("SENDING", "", null));
            for (PhoneMediaUploadPacket packet : ImageImport.packets(session, importUpload, result.jpeg())) {
                PhoneClient.sendMedia(packet);
            }
        }));
    }

    /** L'issue du serveur à l'envoi d'une image importée : la photo est rangée (la page l'envoie), ou refusée. */
    private void importOutcome(PhoneMediaStatePacket media) {
        importUpload = -1;
        boolean stored = media.outcome() == dev.oneforallsurvival.phone.photo.PhotoStore.Outcome.STORED;
        pushVoice(VoiceBridgeMessages.importing(stored ? "DONE" : "FAIL", stored ? "" : media.outcome().name(),
                stored ? media.photo() : null));
    }

    /** Un geste de l'appli Photos ou Appareil photo, relu : rien ne part s'il n'est pas exactement celui du contrat. */
    private void onMediaMessage(JsonObject message) {
        MediaBridgeMessages.toGesture(message).ifPresent(g -> {
            if (g instanceof MediaBridgeMessages.Gesture.Gallery) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.list(state.session()));
            } else if (g instanceof MediaBridgeMessages.Gesture.Want w) {
                wanted(w.photos());
            } else if (g instanceof MediaBridgeMessages.Gesture.Delete d) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.delete(state.session(), d.photo()));
            } else if (g instanceof MediaBridgeMessages.Gesture.Save s) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.save(state.session(), s.photo()));
            } else if (g instanceof MediaBridgeMessages.Gesture.Camera) {
                openCamera();
            } else if (g instanceof MediaBridgeMessages.Gesture.Play p) {
                playVideo(p.photo());
            }
        });
    }

    /** « Lire la vidéo » : les images de la vidéo reçue partent à la page par lots ; rien si elle n'est pas là. */
    private void playVideo(UUID photo) {
        byte[] bytes = PhotoClient.image(photo);
        if (bytes == null || !isReady()) {
            return;
        }
        java.util.List<byte[]> frames = dev.oneforallsurvival.phone.photo.VideoContainer.frames(bytes);
        for (int from = 0; from < frames.size(); from += MediaBridgeMessages.VIDEO_BATCH) {
            int to = Math.min(frames.size(), from + MediaBridgeMessages.VIDEO_BATCH);
            MediaBridgeMessages.videoFrames(photo, from, frames.subList(from, to)).ifPresent(this::push);
        }
    }

    /** « Appareil photo » : l'écran se ferme sans fermer la session, le viseur du jeu s'ouvre. */
    private void openCamera() {
        if (state.lock() != dev.oneforallsurvival.phone.PhoneStatePacket.Lock.UNLOCKED || minecraft == null) {
            return;
        }
        toCamera = true;
        int session = state.session();
        minecraft.setScreen(null);
        dev.oneforallsurvival.phone.client.camera.CameraClient.enter(session, false);
    }

    // --- Appli « Antenne » -----------------------------------------------------------------------------------------

    /** Une vue de l'appli, reçue du serveur. */
    void antenna(OperatorView view) {
        if (antenna.view(view.session()) == AntennaSession.OnView.CLOSE) {
            // « Accueil » touché avant la première vue : ce panneau-là se ferme sans être montré.
            antennaView = null;
            closeAntennaPanel(view.session());
            return;
        }
        antennaView = view;
        if (isReady()) {
            run(WebScript.call("phone.antenna", OperatorViewJson.toJson(view)));
        }
    }

    /** Un mot du serveur pour l'appli : la ligne d'état, ou la fermeture ({@code phone.antenna(null)}). */
    void antennaNotice(OperatorNoticePacket notice) {
        if (notice.session() != antenna.session()) {
            return;
        }
        if (notice.closed()) {
            antenna.serverClosed(notice.session());
            antennaView = null;
            if (isReady()) {
                run(WebScript.call("phone.antenna", JsonNull.INSTANCE));
            }
        } else if (isReady()) {
            run(WebScript.call("phone.antennaStatus", new JsonPrimitive(notice.message().getString())));
        }
    }

    /** La dernière vue de l'appli reçue, ou nulle (lu par un automate). */
    @Nullable
    public OperatorView antennaView() {
        return antennaView;
    }

    /** Le numéro du panneau de l'appli ouvert, -1 sans appli (lu par un automate). */
    public int antennaSession() {
        return antenna.session();
    }

    // --- Lu par un automate (tâche 11) -----------------------------------------------------------------------------

    /** Le dernier état montré. */
    public PhoneStatePacket state() {
        return state;
    }

    /** Les boîtes de la dernière mise en page reçue, en px CSS ({@code [x, y, largeur, hauteur]}), par identifiant. */
    public Map<String, int[]> rects() {
        return rects;
    }

    /** Le cadre de la page, en coordonnées d'interface. */
    public Rect frameRect() {
        return currentFrame();
    }

    /** Vrai une fois le signal {@code ready} de la page reçu. */
    public boolean pageReady() {
        return isReady();
    }

    /** L'agrandissement de la page : px CSS vers pixels réels. */
    public double pageScale() {
        return scale();
    }

    // --- WebScreen -------------------------------------------------------------------------------------------------

    @Override
    protected Rect frame(int guiWidth, int guiHeight) {
        return PhoneFrameLayout.fit(guiWidth, guiHeight);
    }

    @Override
    protected double scale() {
        return PhoneFrameLayout.scale((int) Math.round(currentFrame().width() * minecraft.getWindow().getGuiScale()));
    }

    @Override
    protected void drawFrame(GuiGraphics g, Rect frame) {
        // Le verre du cadre est transparent : du noir dessous, que les coins arrondis de la page laissent voir.
        g.fill(frame.x(), frame.y(), frame.x() + frame.width(), frame.y() + frame.height(), 0xFF000000);
        drawBezel(g, frame);
    }

    /**
     * Le cadre du téléphone autour de {@code screen} : bord proportionnel à la largeur de l'écran. Son verre est
     * transparent : posé par-dessus un fond, il en arrondit les coins.
     */
    static void drawBezel(GuiGraphics g, Rect screen) {
        int border = Math.max(2, (int) Math.round(screen.width() * FRAME_TEX_BORDER
                / (double) (FRAME_TEX_W - 2 * FRAME_TEX_BORDER)));
        RenderSystem.enableBlend();
        g.blit(FRAME, screen.x() - border, screen.y() - border, screen.width() + 2 * border,
                screen.height() + 2 * border, 0, 0, FRAME_TEX_W, FRAME_TEX_H, FRAME_TEX_W, FRAME_TEX_H);
        RenderSystem.disableBlend();
    }

    /**
     * Vrai si cette touche est liée à « parler » ou « chuchoter » de Simple Voice Chat ({@link PhoneKeys#VOICE_MAPPINGS}),
     * telle que le joueur l'a réglée. Une liaison à la souris ne répond jamais : la souris passe déjà par un événement de
     * Forge publié avant l'écran.
     */
    static boolean voiceKey(net.minecraft.client.Minecraft mc, int key, int scan) {
        if (mc == null || mc.options == null) {
            return false;
        }
        for (net.minecraft.client.KeyMapping mapping : mc.options.keyMappings) {
            if (PhoneKeys.isVoiceMapping(mapping.getName()) && mapping.matches(key, scan)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (overlayOpen && isReady()) {
                // Échap ferme d'abord la couche du dessus (image en grand...), jamais la conversation ni l'écran.
                run("window.phone && window.phone.escape && window.phone.escape();");
                return true;
            }
            return super.keyPressed(key, scan, modifiers);
        }
        PhoneKeys.Decision d = PhoneKeys.press(key, modifiers, voiceKey(minecraft, key, scan), textFocus);
        typed.keyPressed(key, d.route() == PhoneKeys.Route.TYPE);
        switch (d.route()) {
            case VOICE -> {
                return false;
            }
            case TYPE -> {
                typeInPage(d.key().charAt(0));
                return true;
            }
            case CHAR_ONLY -> {
                typed.withhold(key);
                return true;
            }
            case PAGE -> {
                boolean repeat = held.press(key);
                if (isReady()) {
                    run(WebScript.call("phone.key", new JsonPrimitive(d.key()), new JsonPrimitive(repeat)));
                }
                return true;
            }
            default -> {
                return super.keyPressed(key, scan, modifiers);
            }
        }
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        held.release(key);
        if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && voiceKey(minecraft, key, scan)) {
            return false;
        }
        if (typed.keyReleased(key)) {
            return true; // touche retenue : son appui n'est pas parti au navigateur, son relâchement non plus
        }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (typed.swallowChar()) {
            return true; // caractère de la touche dont le jeu vient de taper le chiffre
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    protected void onFallback(WebFailure failure) {
        toFallback = true;
        WebFallbackNotice.warnOnce(failure);
        // Une page tombée avant d'être prête n'a pas montré l'issue de l'ouverture : le repli la reçoit.
        minecraft.setScreen(new PhoneFallbackScreen(opening.toShow(state)));
    }

    @Override
    public void removed() {
        super.removed();
        VoiceClient.screenClosed();
        antenna.removed().ifPresent(this::closeAntennaPanel);
        if (!byServer && !toFallback && !toCamera) {
            PhoneClient.sendClose(state.session());
        }
    }

    private void render() {
        run(WebScript.call("phone.render", PhoneViewJson.toJson(opening.toShow(state))));
        giveDraft();
    }

    /** Le brouillon de note de ce téléphone, rendu une fois à la page, après son premier état déverrouillé. */
    private void giveDraft() {
        if (draftGiven || state.lock() != PhoneStatePacket.Lock.UNLOCKED) {
            return;
        }
        draftGiven = true;
        PhoneClient.noteSlot(() -> state).get().ifPresent(d -> run(WebScript.call("phone.store",
                StoreBridgeMessages.draft(d, store, dev.oneforallsurvival.phone.PhoneConfig.noteMaxText()))));
    }

    private void onPageMessage(JsonObject message) {
        String a = message.get("a").getAsString();
        switch (a) {
            case "ready" -> {
                textFocus = PhoneKeys.Field.NONE; // page (re)chargée : aucun champ n'a la main
                held.clear();
                typed.clear();
                store.draft.clear(); // aucune note à moitié envoyée par la page d'avant
                store.keeping.clear();
                draftGiven = false;
                echoFull = null; // plus de visionneuse d'Écho ni de vignette voulue
                thumbs.reset();
                render();
                if (call != null && call.here() && call.phase() != PhoneCallStatePacket.Phase.NONE) {
                    // Un appel en cours au chargement de la page : montré tout de suite (sans carnet, l'appli le demande).
                    run(WebScript.call("phone.call", callJson(call, "")));
                }
                // La dernière liste de conversations : la pastille de l'icône, sans attendre une demande.
                PhoneClient.lastMessages().ifPresent(this::showMessage);
                // Page (re)chargée : elle ne montre plus l'appli, le panneau encore ouvert se ferme (revue, mineur 4).
                antennaView = null;
                antenna.ready().ifPresent(this::closeAntennaPanel);
            }
            case "layout" -> rects = PhoneBridgeMessages.layout(message);
            case "textFocus" -> PhoneBridgeMessages.textFocus(message).ifPresent(on -> textFocus = on);
            case "close" -> onClose();
            default -> {
                if (AntennaBridgeMessages.isAntenna(a)) {
                    onAntennaMessage(message);
                } else if (EchoBridgeMessages.isEcho(a)) {
                    // Lot T5, tâche 10 : Écho ; le serveur rejoue tout, au numéro de session de cet écran.
                    onEchoMessage(message);
                } else if (ShadowBridgeMessages.isShadow(a)) {
                    // Lot T5, tâche 11 : Ombre ; le serveur rejoue tout, au numéro de session de cet écran.
                    ShadowBridgeMessages.toAction(message, state.session(), shadow).ifPresent(this::sendToServer);
                } else if (StoreBridgeMessages.isDraft(a)) {
                    // Le brouillon d'une note reste chez le client : rien n'en part au serveur.
                    StoreBridgeMessages.toDraft(message, store)
                            .ifPresent(k -> PhoneClient.noteSlot(() -> state).keep(k.draft()));
                } else if (TownBridgeMessages.isTown(a)) {
                    // Lot Maire M4 : l'appli Mairie ; le serveur juge chaque geste.
                    if (TownBridgeMessages.handle(message, town)) {
                        pushTown();
                    }
                } else if (StoreBridgeMessages.isStore(a)) {
                    // Lot T5, tâche 12 : App Store, Annonces, Carte, Notes ; le serveur rejoue tout.
                    StoreBridgeMessages.toActions(message, state.session(), store).forEach(this::sendToServer);
                } else if (MediaBridgeMessages.isMedia(a)) {
                    // Lot T4, tâche 6 : Photos et Appareil photo ; le serveur juge le droit de voir et de supprimer.
                    onMediaMessage(message);
                } else if (VoiceBridgeMessages.isVoice(a)) {
                    // Bouton « + » de Messages : micro, lecture des vocaux, image du PC.
                    onVoiceMessage(message);
                } else if (MessageBridgeMessages.isMessage(a)) {
                    // Lot T3, tâche 10 : la messagerie ; le serveur rejoue tout, au numéro de session de cet écran.
                    MessageBridgeMessages.toAction(message, state.session()).ifPresent(PhoneClient::sendMessage);
                } else if ("callWorld".equals(a)) {
                    // Réglage de ce client seulement : rien ne part au serveur.
                    CallBridgeMessages.worldChoice(message).ifPresent(on -> {
                        PhoneClientPrefs.instance().setCallWorld(on);
                        if (call != null && isReady()) {
                            pushCall(call);
                        }
                    });
                } else if (CallBridgeMessages.isCall(a)) {
                    // Le numéro de l'appel visé vient du dernier état reçu ici, jamais de la page.
                    CallBridgeMessages.toAction(message, state.session(), call).ifPresent(this::sendToServer);
                } else {
                    PhoneBridgeMessages.toAction(message, state.session()).ifPresent(p -> {
                        if (p.action() == dev.oneforallsurvival.phone.PhoneActionPacket.Action.OPEN_OPERATOR_APP) {
                            antenna.appRequested();
                        }
                        PhoneClient.send(p);
                    });
                }
            }
        }
    }

    /** Un geste de l'appli, relu ; {@code opClose} ferme le panneau montré, ou le prochain s'il n'est pas encore là. */
    private void onAntennaMessage(JsonObject message) {
        java.util.Optional<OperatorActionPacket> relu = AntennaBridgeMessages.toAction(message, antenna.session());
        if (relu.isEmpty()) {
            return;
        }
        if (relu.get().action() == OperatorActionPacket.Action.CLOSE) {
            antennaView = null;
            antenna.pageClose().ifPresent(this::closeAntennaPanel);
        } else if (antenna.session() >= 0) {
            sendAntenna(relu.get());
        }
    }

    /** Ferme côté serveur le panneau de ce numéro ; une vue de ce numéro en route ne le rouvre pas. */
    private void closeAntennaPanel(int number) {
        PhoneClient.antennaClosed(number);
        sendAntenna(new OperatorActionPacket(number, OperatorActionPacket.Action.CLOSE, "", 0L));
    }

    private void sendAntenna(OperatorActionPacket packet) {
        sendToServer(packet);
    }

    private void sendToServer(Object packet) {
        if (minecraft != null && minecraft.getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    private static final class Bridge implements WebBridge {
        private PhoneWebScreen screen;

        @Override
        public void onMessage(JsonObject message) {
            if (screen != null) {
                screen.onPageMessage(message);
            }
        }
    }
}
