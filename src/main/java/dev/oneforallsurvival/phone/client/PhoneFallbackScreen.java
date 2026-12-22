package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneActionPacket.Action;
import dev.oneforallsurvival.phone.PhoneCode;
import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.Lock;
import dev.oneforallsurvival.phone.PhoneStatePacket.Result;
import dev.oneforallsurvival.phone.PhoneWallpapers;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import dev.oneforallsurvival.phone.photo.client.PhotoClient;
import dev.oneforallsurvival.phone.photo.client.PhotoFetcher;
import dev.oneforallsurvival.phone.photo.client.PhotoTexture;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Le téléphone en interface Minecraft classique, quand le navigateur du jeu ne sert pas : même cadre que la page, mêmes
 * gestes ({@link PhoneActionPacket}), mêmes états. Écran du code (clavier 0 à 9, Effacer, points ; au choix du code
 * d'un téléphone neuf, un bouton « Fond suivant » qui fait défiler les fonds avant le code, envoyés ensemble par
 * {@link Action#SETUP} ; pas d'animation de bienvenue ici), accueil (Réglages),
 * Réglages (carte SIM, mode avion, fond suivant, changement du code par trois champs de chiffres, verrouillage,
 * effacement). Lot T2 : barre d'état avec l'opérateur (ou l'état de la carte) et quatre barres, « Mode avion » à leur
 * place ; feuille « Carte SIM » (la carte logée, « Retirer », une ligne par carte de l'inventaire, « Demander une
 * carte » et sa liste, qui défile à la molette) ; bouton « Antenne » à l'accueil du fondateur, grisé quand le serveur
 * ne l'ouvrirait pas (il reste touchable : le serveur répond « Pas de réseau »). Mêmes gestes que la page
 * ({@code INSERT_SIM}, {@code REMOVE_SIM}, {@code REQUEST_SIM}, {@code OPEN_OPERATOR_APP}). Le serveur juge tout ;
 * l'écran ne garde un code saisi que le temps de l'envoyer et ne l'écrit nulle part. Échap ferme et prévient le serveur.
 */
public final class PhoneFallbackScreen extends Screen implements PhoneClient.Shown {

    private static final String KEY = "screen.oneforallsurvival.phone.";
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT = 0xFFD8DCE4;
    private static final int RED = 0xFFFF6B6B;

    enum Page { CODE, HOME, SETTINGS, SIM, DIAL, SOS, MESSAGES, THREAD, NEWMSG, PHOTOS, APP }

    /** Les chiffres au plus du clavier de l'appli « Téléphone » (comme {@code DIAL_MAX} de la page). */
    static final int DIAL_MAX = 15;
    /** Un mot de la messagerie (issue d'un envoi) reste lisible ce temps (ms). */
    static final long NOTE_MS = 4000L;
    /** « X écrit… » reste ce temps après le dernier signal (ms) ; le serveur en relaie un toutes les deux secondes. */
    static final long TYPING_MS = 3500L;
    /** Au plus un signal « j'écris » toutes les 2 s (ms), comme le frein du serveur. */
    static final long TYPING_EVERY_MS = 2000L;

    private PhoneStatePacket state;
    /** Le dernier état d'appel reçu (lot T3). */
    @Nullable private dev.oneforallsurvival.phone.call.PhoneCallStatePacket call;
    /** Ce que l'écran d'appel montre (lot T3, tâche 7). */
    private final PhoneFallbackCall calls = new PhoneFallbackCall();
    /** Le mode d'appel montré par la dernière construction des boutons. */
    private PhoneFallbackCall.Mode shownCall = PhoneFallbackCall.Mode.NONE;
    /** Le numéro en cours de composition de l'appli « Téléphone » ; jamais écrit ailleurs qu'à l'écran. */
    private final StringBuilder dialed = new StringBuilder();
    private long receivedAt = Util.getMillis();
    private long lockoutEnd;
    private Page page;
    private final StringBuilder entry = new StringBuilder();
    @Nullable private String setupFirst;
    /** Le fond choisi au choix du code, envoyé avec lui ; affiché tout de suite. */
    private String setupWallpaper;
    private Component message = Component.empty();
    /** Le message vient d'un appel refusé (une urgence pendant un blocage) : dessiné même pendant le blocage. */
    private boolean messageFromCall;
    private boolean messageAlert;
    private boolean eraseArmed;
    private boolean byServer;
    private Rect frame = new Rect(0, 0, 0, 0);
    private Rect inner = new Rect(0, 0, 0, 0);
    @Nullable private PhoneFallbackLayout.Settings settingsLayout;
    private final Map<String, AbstractWidget> named = new LinkedHashMap<>();
    private EditBox oldBox;
    private EditBox newBox;
    private EditBox confirmBox;
    private boolean lockedOutShown;
    /** Feuille « Carte SIM » : la liste des demandes dépliée, et le défilement de la liste (px d'interface). */
    private boolean requestsOpen;
    private int simScroll;
    @Nullable private PhoneFallbackLayout.SimSheet simLayout;
    /** La hauteur d'abonnement pour laquelle la feuille « Carte SIM » est construite. */
    private int simBlock;
    // --- Messages (lot T3, tâche 10) ---------------------------------------------------------------------------------
    /** Les conversations reçues du serveur (la plus récente d'abord) ; le total des non lus fait la pastille de l'accueil. */
    private List<PhoneMessageStatePacket.Chat> chats = PhoneClient.lastMessages()
            .map(PhoneMessageStatePacket::chats).orElse(List.of());
    /** La conversation ouverte : son numéro (dix chiffres), son nom du carnet, ses messages, ses bulles mises à la ligne. */
    private String threadNumber = "";
    private String threadName = "";
    private List<PhoneMessageStatePacket.Line> threadLines = List.of();
    private List<PhoneFallbackMessages.Bubble> bubbles = List.of();
    /** Le texte en cours de saisie (gardé d'une reconstruction à l'autre) ; jamais écrit ailleurs qu'à l'écran. */
    private String msgInput = "";
    private int msgListScroll;
    /** Le défilement du fil : 0 montre les messages les plus récents. */
    private int threadScroll;
    @Nullable private PhoneFallbackLayout.SimSheet msgLayout;
    @Nullable private PhoneFallbackLayout.ThreadScreen threadLayout;
    private Component msgNote = Component.empty();
    private boolean msgNoteAlert;
    private long msgNoteUntil;
    private String typingName = "";
    private long typingUntil;
    private long typingSentAt;
    private boolean deleteArmed;
    private EditBox inputBox;
    private EditBox numberBox;
    /** Le champ de saisie avait la main avant la reconstruction : il la garde. */
    private boolean inputFocused;
    /** Le numéro en cours de saisie de « Nouvelle conversation ». */
    private String newNumber = "";
    /** Les contacts du carnet de la carte, demandés à l'ouverture de « Nouvelle conversation » (comme la page). */
    private List<dev.oneforallsurvival.phone.call.Contact> contacts = List.of();
    private int newScroll;
    @Nullable private PhoneFallbackLayout.NewMessage newLayout;
    // --- Photos (lot T4, tâche 6) ------------------------------------------------------------------------------------
    /** La galerie du téléphone (la plus récente d'abord), et la photo regardée. */
    private List<PhotoRef> photos = List.of();
    private boolean photosLoaded;
    private int photoIndex;
    private boolean photoDeleteArmed;
    private final PhotoFetcher fetcher = new PhotoFetcher();
    /** La texture de la photo montrée (décodée en mémoire, libérée en la quittant) et l'identifiant qu'elle montre. */
    @Nullable private PhotoTexture photoTexture;
    @Nullable private UUID photoTextureOf;
    @Nullable private PhoneFallbackLayout.PhotosScreen photosLayout;
    /**
     * Lot T4, tâche 7 : la photo d'un fil regardée seule (nulle : la galerie), sa date et si l'équipe l'a retirée ;
     * {@code sharePhoto} : la photo de la galerie à envoyer, que la prochaine conversation choisie reçoit.
     */
    @Nullable private UUID threadPhoto;
    private long threadPhotoAt;
    private boolean threadPhotoGone;
    @Nullable private UUID sharePhoto;
    /** Les bulles photo montrées à la dernière image : ce qu'un toucher ouvre. */
    private final List<PhotoHit> photoHits = new ArrayList<>();

    private record PhotoHit(Rect rect, PhoneFallbackMessages.Bubble bubble) {}

    // --- Applis de l'App Store, Écho et Ombre (lot T5, tâche 13) --------------------------------------------------------
    /** Les applis déjà ouvertes sur cet écran (leurs saisies y restent), par nom de page. */
    private final Map<String, PhoneFallbackApp> apps = new LinkedHashMap<>();
    /** Le nom de page de l'appli ouverte ({@code store}, {@code notes}, {@code ads}, {@code map}). */
    private String appName = "";
    @Nullable private PhoneFallbackSheet.Layout appLayout;
    private int appScroll;
    /** La distance à la fin à garder à la prochaine mise en page d'une appli ; négative : le défilement reste. */
    private int appFromEnd = -1;
    /** La feuille de l'appli a changé : elle se reconstruit à la fin du geste en cours. */
    private boolean appDirty;
    /** Le champ qui avait la main avant la reconstruction. */
    private String appFocus = "";
    /** L'état du réseau vu en dernier ({@code plane}, {@code on}, {@code none}) : un changement se redemande. */
    private String reach = "";

    /** Le viseur de l'appareil photo prend la suite : la session du téléphone reste ouverte (tâche 5). */
    private boolean toCamera;
    /** L'appli « Antenne » (panneau Minecraft) passe par-dessus : la session du téléphone reste ouverte. */
    private boolean toAntenna;

    public PhoneFallbackScreen(PhoneStatePacket state) {
        super(Component.translatable("item.oneforallsurvival.phone"));
        this.state = state;
        this.page = state.lock() == Lock.UNLOCKED ? Page.HOME : Page.CODE;
        this.setupWallpaper = shownWallpaper(state.wallpaper());
        this.reach = reachOf(state);
        noteLockout();
        if (state.lock() == Lock.UNLOCKED) {
            sendMessage(PhoneMessageActionPacket.Action.LIST, "", "");
        }
        // Face ID se joue à l'ouverture : l'issue arrive avec l'OPEN (déverrouillé par le visage, ou visage couvert).
        result(state);
    }

    // --- PhoneClient.Shown -----------------------------------------------------------------------------------------

    @Override
    public int session() {
        return state.session();
    }

    @Override
    public void show(PhoneStatePacket next) {
        Lock before = state.lock();
        // Un état qui ne change que la batterie ou l'heure ne reconstruit rien : le champ en cours garde le focus.
        boolean widgetsChange = next.lock() != before || next.airplane() != state.airplane()
                || !next.wallpaper().equals(state.wallpaper()) || next.lockoutSeconds() > 0 || lockedOutShown
                || next.last() != Result.NONE || !next.net().equals(state.net())
                || !next.home().equals(state.home());
        state = next;
        receivedAt = Util.getMillis();
        noteLockout();
        if (next.lock() != before) {
            entry.setLength(0);
            setupFirst = null;
            eraseArmed = false;
            requestsOpen = false;
            simScroll = 0;
            message = Component.empty();
            page = next.lock() == Lock.UNLOCKED ? Page.HOME : Page.CODE;
            apps.values().forEach(PhoneFallbackApp::leave);
            apps.clear();
            dropAppPictures();
            appName = "";
            if (next.lock() == Lock.UNLOCKED) {
                sendMessage(PhoneMessageActionPacket.Action.LIST, "", "");
            }
            if (next.lock() == Lock.SETUP) {
                setupWallpaper = shownWallpaper(next.wallpaper());
            }
        }
        result(next);
        appView(next);
        if (widgetsChange) {
            rebuild();
        }
    }

    @Override
    public void closedByServer() {
        byServer = true;
    }

    /**
     * Lot T3, tâche 7 : l'état d'appel. Un appel d'ici prend tout l'écran (entrant, sortant, en cours, puis la fin deux
     * secondes) ; un message hors appel (appel composé refusé) s'écrit comme l'issue d'un geste.
     */
    @Override
    public void showCall(dev.oneforallsurvival.phone.call.PhoneCallStatePacket next) {
        call = next;
        if (next.book() != null) {
            contacts = next.book().contacts();
        }
        String text = next.message() == null ? "" : next.message().getString();
        String outside = calls.accept(next, text, Util.getMillis());
        if (!outside.isEmpty()) {
            alert(Component.literal(outside));
            messageFromCall = true;
        }
        rebuild();
    }

    /**
     * Lot T3, tâche 10 : un état de la messagerie. La liste met à jour l'accueil et la liste des conversations (et
     * ouvre le fil affiché s'il a reçu un message : il le marque lu) ; le fil ouvert remplace le fil montré ; l'issue d'un
     * envoi s'écrit comme un mot (le champ se vide quand le message est rangé) ; « X écrit… » dure quelques secondes.
     */
    @Override
    public void showMessage(PhoneMessageStatePacket next) {
        switch (next.kind()) {
            case LIST -> {
                chats = next.chats();
                if (page == Page.THREAD) {
                    PhoneMessageStatePacket.Chat open = chatOf(threadNumber);
                    if (open != null && open.unread() > 0) {
                        sendMessage(PhoneMessageActionPacket.Action.OPEN, threadNumber, "");
                    }
                }
                if (page == Page.HOME || page == Page.MESSAGES) {
                    rebuild();
                }
            }
            case THREAD -> {
                if (page == Page.THREAD && next.number().equals(threadNumber)) {
                    List<PhoneMessageStatePacket.Line> lines = next.lines();
                    if (lines.size() > threadLines.size() && !lines.get(lines.size() - 1).out()) {
                        typingUntil = 0L; // l'autre vient d'écrire : « écrit… » s'efface devant son message
                    }
                    threadName = next.name();
                    threadLines = lines;
                    rebuild();
                }
            }
            case OUTCOME -> {
                boolean stored = next.outcome() == MessageService.Outcome.DELIVERED
                        || next.outcome() == MessageService.Outcome.UNDELIVERED;
                msgNote = next.message();
                msgNoteAlert = next.outcome() != MessageService.Outcome.DELIVERED;
                msgNoteUntil = Util.getMillis() + NOTE_MS;
                if (stored && page == Page.THREAD && next.number().equals(threadNumber)) {
                    msgInput = "";
                    if (inputBox != null) {
                        inputBox.setValue("");
                    }
                }
            }
            case TYPING -> {
                if (page == Page.THREAD && next.number().equals(threadNumber)) {
                    typingName = PhoneFallbackMessages.title(next.name(), next.number());
                    typingUntil = Util.getMillis() + TYPING_MS;
                }
            }
        }
    }

    /** Le dernier état d'appel reçu par cet écran (nul avant le premier). */
    @Nullable
    public dev.oneforallsurvival.phone.call.PhoneCallStatePacket call() {
        return call;
    }

    // --- Lu par un automate (tâche 11) -----------------------------------------------------------------------------

    /** Le dernier état montré. */
    public PhoneStatePacket state() {
        return state;
    }

    /** La page affichée. */
    public String page() {
        return page.name();
    }

    /**
     * Les commandes de l'écran par nom : {@code key-0} à {@code key-9}, {@code key-clear}, {@code setup-wallpaper}
     * (choix du code d'un téléphone neuf) ; {@code settings}, {@code app-antenna} (fondateur, grisée ou non) ;
     * {@code sim}, {@code airplane}, {@code wallpaper}, {@code old}, {@code new}, {@code confirm}, {@code change},
     * {@code lock}, {@code erase}, {@code back} ; feuille « Carte SIM » : {@code sim-remove},
     * {@code sim-choice-<case>}, {@code sim-request}, {@code request-<id>}, {@code back} (lignes visibles seulement).
     * Lot T3 : {@code app-phone} (accueil) ; appli « Téléphone » : {@code key-0} à {@code key-9}, {@code key-clear},
     * {@code dial-call}, {@code dial-17}, {@code dial-15}, {@code back} ; écran verrouillé : {@code lock-sos}, puis
     * {@code sos-17}, {@code sos-15}, {@code sos-cancel} ; appel : {@code call-decline}, {@code call-answer} ou
     * {@code call-mute}, {@code call-speaker}, {@code call-hangup}.
     */
    public Map<String, AbstractWidget> widgets() {
        return Collections.unmodifiableMap(named);
    }

    /** Le cadre de l'écran du téléphone, en coordonnées d'interface. */
    public Rect frameRect() {
        return frame;
    }

    // --- Screen ----------------------------------------------------------------------------------------------------

    /**
     * L'appli « Antenne » (lot T2, tâche 10) : la vue de source {@code PHONE} ouvre le panneau Minecraft de la tâche 9
     * par-dessus cet écran (mêmes boutons, mêmes droits) ; Échap y revient, sur le dernier état, sans fermer la session.
     */
    void openAntenna(dev.oneforallsurvival.phone.net.OperatorView view) {
        if (minecraft == null) {
            return;
        }
        toAntenna = true;
        minecraft.setScreen(new dev.oneforallsurvival.phone.net.client.OperatorPanelScreen(view, this));
    }

    /**
     * Le panneau de l'appli posé par-dessus est retiré par un autre écran que le retour d'Échap : la session du
     * téléphone, que cet écran caché n'a pas fermée, l'est maintenant (sauf si le serveur l'a déjà fermée).
     */
    public void closedUnderPanel() {
        toAntenna = false;
        if (!byServer) {
            byServer = true;
            PhoneClient.sendClose(state.session());
        }
    }

    @Override
    protected void init() {
        toAntenna = false;
        frame = PhoneFrameLayout.fit(width, height);
        inner = PhoneFallbackLayout.inner(frame, font.lineHeight);
        rebuild();
    }

    private void rebuild() {
        if (font == null) {
            return; // pas encore ouvert : init() le fera
        }
        String keptOld = oldBox == null ? "" : oldBox.getValue();
        String keptNew = newBox == null ? "" : newBox.getValue();
        String keptConfirm = confirmBox == null ? "" : confirmBox.getValue();
        keepAppFocus();
        clearWidgets();
        named.clear();
        inputFocused = inputBox != null && inputBox.isFocused();
        oldBox = newBox = confirmBox = null;
        inputBox = numberBox = null;
        settingsLayout = null;
        simLayout = null;
        msgLayout = null;
        newLayout = null;
        threadLayout = null;
        photosLayout = null;
        appLayout = null;
        appDirty = false;
        lockedOutShown = false;
        shownCall = calls.mode(Util.getMillis());
        if (shownCall != PhoneFallbackCall.Mode.NONE) {
            buildCall();
            return;
        }
        switch (page) {
            case CODE -> buildKeypad();
            case HOME -> buildHome();
            case SETTINGS -> buildSettings(keptOld, keptNew, keptConfirm);
            case SIM -> buildSim();
            case DIAL -> buildDial();
            case SOS -> buildSos();
            case MESSAGES -> buildMessages();
            case THREAD -> buildThread();
            case NEWMSG -> buildNewMessage();
            case PHOTOS -> buildPhotos();
            case APP -> buildApp();
        }
    }

    // --- Photos (lot T4, tâche 6) ------------------------------------------------------------------------------------

    /** Un état des photos, déjà rangé par {@code PhotoClient} : la galerie, ou l'image attendue, introuvable, retirée. */
    @Override
    public void showMedia(PhoneMediaStatePacket media, PhotoClient.Event event) {
        switch (event) {
            case GALLERY -> {
                photos = PhotoClient.gallery();
                photosLoaded = true;
                photoIndex = PhoneFallbackPhotos.clamp(photoIndex, photos.size());
                photoDeleteArmed = false;
                if (page == Page.PHOTOS) {
                    rebuild();
                }
            }
            case IMAGE_REQUESTED, IMAGE_PUSHED, MISSING, REMOVED -> {
                fetcher.done(media.photo());
                if (event == PhotoClient.Event.REMOVED) {
                    thumbFetcher.done(media.photo());
                }
            }
            case THUMB, THUMB_MISSING -> thumbFetcher.done(media.photo());
            default -> {
            }
        }
        if (event == PhotoClient.Event.REMOVED && page == Page.THREAD) {
            rebuild(); // « [Photo retirée] » à la place de « [Photo] »
        }
        pumpPhotos();
        if (page == Page.APP) {
            if (event == PhotoClient.Event.GALLERY) {
                appDirty = true;
                flushApp();
            }
            pumpEcho();
        }
    }

    @Nullable
    private PhotoRef currentPhoto() {
        if (threadPhoto != null) {
            return new PhotoRef(threadPhoto, threadPhotoAt, false);
        }
        return photoIndex >= 0 && photoIndex < photos.size() ? photos.get(photoIndex) : null;
    }

    /** Demande au serveur l'image regardée et la suivante (trois en route au plus), si elles ne sont pas déjà là. */
    private void pumpPhotos() {
        if (page != Page.PHOTOS) {
            return;
        }
        List<UUID> wanted = new ArrayList<>();
        PhotoRef now = currentPhoto();
        if (now != null && !(threadPhoto != null && threadPhotoGone)) {
            wanted.add(now.id());
            if (threadPhoto == null && PhoneFallbackPhotos.hasNext(photoIndex, photos.size())) {
                wanted.add(photos.get(photoIndex + 1).id());
            }
        }
        fetcher.want(wanted);
        for (UUID photo : fetcher.next(p -> PhotoClient.image(p) != null || PhotoClient.missing(p)
                || PhotoClient.removed(p), System.currentTimeMillis())) {
            if (PhotoClient.request(photo)) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.fetch(state.session(), photo));
            } else {
                fetcher.done(photo);
            }
        }
    }

    private void openCamera() {
        if (state.lock() != Lock.UNLOCKED || minecraft == null) {
            return;
        }
        toCamera = true;
        int session = state.session();
        minecraft.setScreen(null);
        dev.oneforallsurvival.phone.client.camera.CameraClient.enter(session, false);
    }

    private void closePhotoTexture() {
        if (photoTexture != null) {
            photoTexture.close();
            photoTexture = null;
            photoTextureOf = null;
        }
    }

    private void stepPhoto(int delta) {
        int next = PhoneFallbackPhotos.step(photoIndex, delta, photos.size());
        if (next != photoIndex) {
            photoIndex = next;
            photoDeleteArmed = false;
            closePhotoTexture();
            rebuild();
        }
    }

    /** « Précédente », « Suivante », « Supprimer » (confirmé par un second toucher) et « Retour ». */
    private void buildPhotos() {
        PhoneFallbackLayout.PhotosScreen layout = PhoneFallbackLayout.photos(inner, font.lineHeight);
        photosLayout = layout;
        photoIndex = PhoneFallbackPhotos.clamp(photoIndex, photos.size());
        if (threadPhoto != null) {
            buildThreadPhoto(layout);
            return;
        }
        PhoneFallbackLayout.Pair step = pair(layout.previous(), layout.next(), "photos.previous", "photos.more");
        FitButton previous = new FitButton(step.left(), Component.translatable(KEY + "photos.previous"),
                b -> stepPhoto(-1), null);
        previous.dimmed = !PhoneFallbackPhotos.hasPrevious(photoIndex, photos.size());
        add("photo-prev", previous);
        FitButton next = new FitButton(step.right(), Component.translatable(KEY + "photos.more"), b -> stepPhoto(1),
                null);
        next.dimmed = !PhoneFallbackPhotos.hasNext(photoIndex, photos.size());
        add("photo-next", next);
        String deleteKey = photoDeleteArmed ? "photos.confirm" : "photos.delete";
        PhoneFallbackLayout.Pair last = pair(layout.delete(), layout.back(), deleteKey, "back");
        FitButton delete = new FitButton(last.left(), Component.translatable(KEY + deleteKey), b -> {
                    PhotoRef photo = currentPhoto();
                    if (photo == null) {
                        return;
                    }
                    if (!photoDeleteArmed) {
                        photoDeleteArmed = true;
                        rebuild();
                    } else {
                        photoDeleteArmed = false;
                        closePhotoTexture();
                        PhoneClient.sendMedia(PhoneMediaUploadPacket.delete(state.session(), photo.id()));
                    }
                }, null);
        delete.dimmed = currentPhoto() == null;
        delete.lit = photoDeleteArmed;
        add("photo-delete", delete);
        FitButton share = new FitButton(layout.share(), Component.translatable(KEY + "photos.share"), b -> {
            PhotoRef photo = currentPhoto();
            if (photo == null || PhotoClient.removed(photo.id())) {
                return;
            }
            // Messages s'ouvre sur la liste des conversations : la prochaine choisie reçoit la photo.
            sharePhoto = photo.id();
            photoDeleteArmed = false;
            fetcher.reset();
            closePhotoTexture();
            page = Page.MESSAGES;
            msgListScroll = 0;
            msgNote = Component.empty();
            sendMessage(PhoneMessageActionPacket.Action.LIST, "", "");
            rebuild();
        }, null);
        share.dimmed = currentPhoto() == null;
        Rect half = layout.share();
        int wide = (half.width() - PhoneFallbackLayout.ROW_GAP) / 2;
        share.setWidth(wide);
        add("photo-share", share);
        // « Publier sur Écho », comme la visionneuse de la page : la rédaction s'ouvre, la photo jointe.
        Component publish = PhoneFallbackApp.tr("echo.publish_photo");
        FitButton echo = new FitButton(new Rect(half.x() + wide + PhoneFallbackLayout.ROW_GAP, half.y(),
                half.width() - wide - PhoneFallbackLayout.ROW_GAP, half.height()),
                PhoneFallbackApp.tr("echo.on_echo"), b -> {
                    PhotoRef photo = currentPhoto();
                    if (photo == null || PhotoClient.removed(photo.id())) {
                        return;
                    }
                    photoDeleteArmed = false;
                    fetcher.reset();
                    closePhotoTexture();
                    openApp("echo");
                    ((PhoneFallbackEcho) app("echo")).publish(photo.id());
                    rebuild();
                }, publish);
        echo.setTooltip(Tooltip.create(publish));
        echo.dimmed = currentPhoto() == null;
        add("photo-echo", echo);
        add("photo-back", new FitButton(last.right(), Component.translatable(KEY + "back"), b -> {
            page = Page.HOME;
            photoDeleteArmed = false;
            fetcher.reset();
            closePhotoTexture();
            rebuild();
        }, null));
        pumpPhotos();
    }

    /**
     * Une photo regardée depuis un fil (lot T4, tâche 7) : « Enregistrer » (dans la galerie de ce téléphone, sans nouveau
     * fichier ; grisé quand elle y est déjà) et « Retour » au fil.
     */
    /** Deux boutons d'une rangée, partagés selon les libellés de la langue du jeu ({@link PhoneFallbackLayout#pair}). */
    private PhoneFallbackLayout.Pair pair(Rect left, Rect right, String leftKey, String rightKey) {
        return PhoneFallbackLayout.pair(left, right, font.width(Component.translatable(KEY + leftKey)),
                font.width(Component.translatable(KEY + rightKey)));
    }

    private void buildThreadPhoto(PhoneFallbackLayout.PhotosScreen layout) {
        boolean saved = threadPhoto != null && photos.stream().anyMatch(p -> p.id().equals(threadPhoto));
        String saveKey = saved ? "photos.saved" : "photos.save";
        PhoneFallbackLayout.Pair last = pair(layout.delete(), layout.back(), saveKey, "back");
        FitButton save = new FitButton(last.left(), Component.translatable(KEY + saveKey), b -> {
                    if (threadPhoto != null && !threadPhotoGone && !PhotoClient.removed(threadPhoto)) {
                        PhoneClient.sendMedia(PhoneMediaUploadPacket.save(state.session(), threadPhoto));
                    }
                }, null);
        save.dimmed = saved || threadPhotoGone;
        add("photo-save", save);
        add("photo-back", new FitButton(last.right(), Component.translatable(KEY + "back"), b -> {
            threadPhoto = null;
            fetcher.reset();
            closePhotoTexture();
            page = Page.THREAD;
            rebuild();
        }, null));
        pumpPhotos();
    }

    /** Une photo d'un fil s'ouvre en grand : la galerie est redemandée pour savoir si elle y est déjà. */
    private void openThreadPhoto(PhoneFallbackMessages.Bubble bubble) {
        if (!bubble.openable()) {
            return;
        }
        threadPhoto = bubble.photo();
        threadPhotoAt = bubble.atMillis();
        threadPhotoGone = bubble.photoGone();
        photoDeleteArmed = false;
        fetcher.reset();
        closePhotoTexture();
        page = Page.PHOTOS;
        PhoneClient.sendMedia(PhoneMediaUploadPacket.list(state.session()));
        rebuild();
    }

    /**
     * Le centre de la première bulle photo touchable montrée à la dernière image (essais réels : un clic y ouvre la photo),
     * ou nul s'il n'y en a pas.
     */
    @Nullable
    public double[] photoBubbleCenter() {
        if (photoHits.isEmpty()) {
            return null;
        }
        Rect r = photoHits.get(0).rect();
        return new double[] {r.x() + r.width() / 2.0, r.y() + r.height() / 2.0};
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && page == Page.THREAD && shownCall == PhoneFallbackCall.Mode.NONE) {
            for (PhotoHit hit : photoHits) {
                Rect r = hit.rect();
                if (mouseX >= r.x() && mouseX < r.x() + r.width() && mouseY >= r.y() && mouseY < r.y() + r.height()) {
                    openThreadPhoto(hit.bubble());
                    return true;
                }
            }
        }
        boolean taken = super.mouseClicked(mouseX, mouseY, button);
        // Après le jeu, qui rend la main au bouton touché : la feuille changée se reconstruit et choisit son champ.
        if (appDirty && page == Page.APP) {
            setFocused(null);
            flushApp();
        }
        return taken;
    }

    /** La ligne du titre (rang et date), la photo en grand, ou ce qui en tient lieu (chargement, introuvable, retirée). */
    private void drawPhotos(GuiGraphics g) {
        PhoneFallbackLayout.PhotosScreen layout = photosLayout;
        if (layout == null) {
            return;
        }
        int cx = inner.x() + inner.width() / 2;
        PhotoRef photo = currentPhoto();
        if (!photosLoaded && threadPhoto == null) {
            drawNote(g, Component.translatable(KEY + "photos.loading").getString(), layout.titleY(), SOFT);
            return;
        }
        if (photo == null) {
            drawNote(g, Component.translatable(KEY + "photos.empty").getString(), layout.titleY(), SOFT);
            return;
        }
        String caption = threadPhoto != null ? whenText(photo.atMillis())
                : (photoIndex + 1) + " / " + photos.size()
                + (photo.selfie() ? " · " + Component.translatable(KEY + "photos.selfie").getString() : "")
                + " · " + whenText(photo.atMillis());
        drawNote(g, caption, layout.titleY(), WHITE);
        Rect area = layout.image();
        g.fill(area.x(), area.y(), area.x() + area.width(), area.y() + area.height(), 0x66000000);
        byte[] image = PhotoClient.image(photo.id());
        if (image == null) {
            closePhotoTexture();
            String text;
            int color = SOFT;
            if (PhotoClient.removed(photo.id()) || (threadPhoto != null && threadPhotoGone)) {
                text = Component.translatable(KEY + "photos.removed").getString();
                color = RED;
            } else if (PhotoClient.missing(photo.id())) {
                text = Component.translatable(KEY + "photos.missing").getString();
                color = RED;
            } else {
                text = Component.translatable(KEY + "photos.loading").getString();
            }
            PhoneFallbackLayout.StatusLine l = PhoneFallbackLayout.statusLine("", text, area.width(), font::width);
            drawScaled(g, l, cx - Math.round(font.width(l.text()) * l.scale()) / 2,
                    area.y() + (area.height() - font.lineHeight) / 2, color);
            return;
        }
        if (photoTexture == null || !photo.id().equals(photoTextureOf)) {
            closePhotoTexture();
            photoTexture = PhotoTexture.of(image).orElse(null);
            photoTextureOf = photo.id();
        }
        if (photoTexture != null) {
            Rect r = PhoneFallbackPhotos.fit(area, photoTexture.width(), photoTexture.height());
            photoTexture.draw(g, r.x(), r.y(), r.width(), r.height());
        } else {
            drawNote(g, Component.translatable(KEY + "photos.missing").getString(), area.y() + area.height() / 2, RED);
        }
    }

    /** La date d'une photo à l'heure locale du serveur (celle que montre la page) : {@code jj/mm hh:mm}. */
    private String whenText(long atMillis) {
        ZonedDateTime t = Instant.ofEpochMilli(atMillis).atZone(ZoneOffset.ofTotalSeconds(state.zoneOffsetSeconds()));
        return String.format(Locale.ROOT, "%02d/%02d %02d:%02d", t.getDayOfMonth(), t.getMonthValue(), t.getHour(),
                t.getMinute());
    }

    // --- Appels (lot T3, tâche 7) ----------------------------------------------------------------------------------

    /** L'écran d'appel : Refuser et Répondre, ou Silence, Haut-parleur et Raccrocher ; rien pendant la fin. */
    private void buildCall() {
        PhoneFallbackLayout.CallScreen layout = PhoneFallbackLayout.callScreen(inner, font.lineHeight);
        dev.oneforallsurvival.phone.call.PhoneCallStatePacket live = calls.live();
        boolean unlocked = state.lock() == Lock.UNLOCKED;
        for (String id : PhoneFallbackCall.buttons(shownCall)) {
            if (live == null) {
                break;
            }
            String callId = Integer.toString(live.callId());
            FitButton b = switch (id) {
                case "call-decline" -> new FitButton(layout.decline(), callText("decline"),
                        btn -> sendCall(PhoneCallActionPacket.Action.DECLINE, callId), null);
                case "call-answer" -> new FitButton(layout.answer(), callText("answer"),
                        btn -> sendCall(PhoneCallActionPacket.Action.ANSWER, callId), null);
                case "call-camera" -> toggle(layout.camera(), "camera", live.cameraMine(),
                        btn -> sendCall(live.cameraMine() ? PhoneCallActionPacket.Action.CAMERA_OFF
                                : PhoneCallActionPacket.Action.CAMERA_ON, callId));
                case "call-mute" -> toggle(layout.mute(), "mute", live.muted(),
                        btn -> sendCall(PhoneCallActionPacket.Action.MUTE, live.muted() ? "off" : "on"));
                case "call-speaker" -> toggle(layout.speaker(), "speaker", live.speaker(),
                        btn -> sendCall(PhoneCallActionPacket.Action.SPEAKER, live.speaker() ? "off" : "on"));
                default -> new FitButton(layout.hangup(), callText("hangup"),
                        btn -> sendCall(PhoneCallActionPacket.Action.HANGUP, callId), null);
            };
            // Verrouillé, le serveur refuse le silence et le haut-parleur : grisés, comme dans la page.
            b.active = PhoneFallbackCall.active(id, unlocked);
            add(id, b);
        }
    }

    private static Component callText(String name) {
        return Component.translatable(PhoneFallbackCall.KEY + name);
    }

    /** Silence ou Haut-parleur : en service, le bouton est entouré d'un trait clair ({@link FitButton#lit}). */
    private static FitButton toggle(Rect r, String name, boolean on, Button.OnPress press) {
        FitButton b = new FitButton(r, callText(name), press, null);
        b.lit = on;
        return b;
    }

    private static Component text(PhoneFallbackCall.Text t) {
        return t.key() == null ? Component.literal(t.literal())
                : Component.translatable(t.key()).append(t.literal());
    }

    private void sendCall(PhoneCallActionPacket.Action action, String first) {
        PhoneClient.sendCall(new PhoneCallActionPacket(state.session(), action, first,
                ""));
    }

    private void dial(String number) {
        if (!number.isEmpty()) {
            sendCall(PhoneCallActionPacket.Action.DIAL, number);
        }
    }

    /** L'appli « Téléphone » : clavier, Effacer, Appeler ; « Police 17 », « Secours 15 » ; « Retour » à l'accueil. */
    private void buildDial() {
        PhoneFallbackLayout.Dial layout = PhoneFallbackLayout.dial(inner, font.lineHeight);
        List<Rect> keys = layout.keys();
        for (int d = 1; d <= 9; d++) {
            dialKey(String.valueOf(d), keys.get(d - 1));
        }
        dialKey("0", keys.get(10));
        Component word = Component.translatable(KEY + "clear");
        Rect r = keys.get(9);
        boolean symbol = PhoneFallbackLayout.clearAsSymbol(font.width(word), r.width());
        FitButton clear = new FitButton(r, symbol ? Component.literal("←") : word, b -> {
            if (dialed.length() > 0) {
                dialed.setLength(dialed.length() - 1);
            }
        }, word);
        if (symbol) {
            clear.setTooltip(Tooltip.create(word));
        }
        add("key-clear", clear);
        add("dial-call", new FitButton(layout.call(), callText("dial"), b -> {
            String number = dialed.toString();
            message = Component.empty();
            dial(number);
        }, null));
        add("dial-facetime", new FitButton(layout.facetime(), callText("facetime"), b -> {
            String number = dialed.toString();
            message = Component.empty();
            if (!number.isEmpty()) {
                sendCall(PhoneCallActionPacket.Action.DIAL_FACETIME, number);
            }
        }, null));
        add("dial-17", new FitButton(layout.police(), callText("sos_police"), b -> dial("17"), null));
        add("dial-15", new FitButton(layout.medical(), callText("sos_medical"), b -> dial("15"), null));
        add("back", new FitButton(layout.back(), Component.translatable(KEY + "back"), b -> {
            page = Page.HOME;
            dialed.setLength(0);
            message = Component.empty();
            rebuild();
        }, null));
    }

    private void dialKey(String digit, Rect r) {
        add("key-" + digit, new FitButton(r, Component.literal(digit), b -> dialDigit(digit.charAt(0)), null));
    }

    private void dialDigit(char d) {
        if (dialed.length() < DIAL_MAX) {
            dialed.append(d);
        }
    }

    /** Le panneau « Urgence » de l'écran verrouillé : les deux numéros composent, « Annuler » revient au code. */
    private void buildSos() {
        PhoneFallbackLayout.Sos layout = PhoneFallbackLayout.sos(inner, font.lineHeight);
        add("sos-17", new FitButton(layout.police(), callText("sos_police"), b -> sosDial("17"), null));
        add("sos-15", new FitButton(layout.medical(), callText("sos_medical"), b -> sosDial("15"), null));
        add("sos-cancel", new FitButton(layout.cancel(), callText("cancel"), b -> {
            page = Page.CODE;
            rebuild();
        }, null));
    }

    private void sosDial(String number) {
        page = Page.CODE;
        message = Component.empty();
        dial(number);
        rebuild();
    }

    /** Le clavier : trois colonnes 1-9, puis Effacer et 0, dans le bas de l'écran ({@link PhoneFallbackLayout#keypad}). */
    private void buildKeypad() {
        List<Rect> keys = PhoneFallbackLayout.keypad(inner);
        boolean active = !lockedOut();
        for (int d = 1; d <= 9; d++) {
            key(String.valueOf(d), keys.get(d - 1), active);
        }
        // « Effacer » rétréci devient illisible dans une petite touche : une flèche, avec le mot en bulle et à la lecture.
        Component word = Component.translatable(KEY + "clear");
        Rect r = keys.get(9);
        boolean symbol = PhoneFallbackLayout.clearAsSymbol(font.width(word), r.width());
        FitButton clear = new FitButton(r, symbol ? Component.literal("\u2190") : word, b -> backspace(), word);
        if (symbol) {
            clear.setTooltip(Tooltip.create(word));
        }
        clear.active = active;
        add("key-clear", clear);
        key("0", keys.get(10), active);
        lockedOutShown = !active;
        if (state.lock() == Lock.SETUP) {
            add("setup-wallpaper", new FitButton(PhoneFallbackLayout.setupWallpaper(inner, font.lineHeight),
                    Component.translatable(KEY + "wallpaper",
                            Component.translatable(KEY + "wallpaper." + setupWallpaper)),
                    b -> {
                        setupWallpaper = nextWallpaper(setupWallpaper);
                        rebuild();
                    }, null));
        }
        if (state.lock() == Lock.LOCKED) {
            // « Urgence » : 17 et 15 sans le code, même pendant un blocage (comme la page).
            add("lock-sos", new FitButton(PhoneFallbackLayout.lockSos(inner, font.lineHeight), callText("sos"), b -> {
                page = Page.SOS;
                rebuild();
            }, null));
        }
    }

    private void key(String digit, Rect r, boolean active) {
        FitButton b = new FitButton(r, Component.literal(digit), btn -> digit(digit.charAt(0)), null);
        b.active = active;
        add("key-" + digit, b);
    }

    private void buildHome() {
        PhoneFallbackLayout.Home home = PhoneFallbackLayout.home(inner, font.lineHeight, net().founderApp(),
                net().founderAppAvailable(), tiles());
        home.tiles().forEach(this::buildTile);
        add("settings", new FitButton(home.settings(), Component.translatable(KEY + "settings"), b -> {
            page = Page.SETTINGS;
            message = Component.empty();
            rebuild();
        }, null));
        add("app-phone", new FitButton(home.phone(), callText("app"), b -> {
            page = Page.DIAL;
            dialed.setLength(0);
            message = Component.empty();
            rebuild();
        }, null));
        int unread = chats.stream().mapToInt(PhoneMessageStatePacket.Chat::unread).sum();
        add("app-messages", new FitButton(home.messages(), unread > 0
                ? Component.translatable(KEY + "messages.app_unread", unread)
                : Component.translatable(KEY + "messages.app"), b -> {
                    page = Page.MESSAGES;
                    msgListScroll = 0;
                    message = Component.empty();
                    msgNote = Component.empty();
                    sendMessage(PhoneMessageActionPacket.Action.LIST, "", "");
                    rebuild();
                }, null));
        PhoneFallbackLayout.Pair media = pair(home.camera(), home.photos(), "camera.app", "photos.app");
        add("app-camera", new FitButton(media.left(), Component.translatable(KEY + "camera.app"), b -> openCamera(),
                null));
        add("app-photos", new FitButton(media.right(), Component.translatable(KEY + "photos.app"), b -> {
            page = Page.PHOTOS;
            photoIndex = 0;
            photosLoaded = false;
            photoDeleteArmed = false;
            message = Component.empty();
            PhoneClient.sendMedia(PhoneMediaUploadPacket.list(state.session()));
            rebuild();
        }, null));
        if (home.antenna() != null) {
            // L'appli « Antenne » : le geste part ; la vue du serveur ouvre le panneau Minecraft par-dessus (tâche 10).
            // Grisée, elle part quand même : le serveur répond par son refus (tâche 13b).
            FitButton antenna = new FitButton(home.antenna(), Component.translatable(KEY + "antenna_app"),
                    b -> send(Action.OPEN_OPERATOR_APP, "", "", false), null);
            antenna.dimmed = home.antennaDimmed();
            add("app-antenna", antenna);
        }
    }

    // --- Applis de l'App Store, Écho et Ombre (lot T5, tâche 13) --------------------------------------------------------

    /** Les applis de l'accueil : l'App Store, puis celles que le serveur dit installées. */
    private List<String> tiles() {
        List<String> out = new ArrayList<>();
        out.add("store");
        out.add("echo");
        out.add("shadow");
        for (StoreApp app : StoreApp.values()) {
            if (state.home().apps().contains(app)) {
                out.add(PhoneFallbackStore.page(app));
            }
        }
        return out;
    }

    private void buildTile(String name, Rect r) {
        int unseen = name.equals("echo") ? state.home().echoUnread() : 0;
        Component label = unseen > 0
                ? PhoneFallbackApp.tr("echo.tile_unread", unseen > 99 ? "99+" : String.valueOf(unseen))
                : name.equals("shadow") && state.home().shadowNew() ? PhoneFallbackApp.tr("shadow.tile_new")
                : PhoneFallbackApp.tr(name + ".title");
        add("app-" + name, new FitButton(r, label, b -> openApp(name), null));
    }

    private void openApp(String name) {
        PhoneFallbackApp before = apps.get(appName);
        if (page == Page.APP && before != null && !appName.equals(name)) {
            before.leave();
            dropAppPictures();
        }
        appName = name;
        page = Page.APP;
        appScroll = 0;
        appFocus = "";
        message = Component.empty();
        app(name).enter();
        appDirty = true;
    }

    private PhoneFallbackApp app(String name) {
        return apps.computeIfAbsent(name, n -> switch (n) {
            case "notes" -> new PhoneFallbackNotes(appHost(), PhoneClient::sendStore, PhoneConfig::noteMaxText,
                    PhoneClient.noteSlot(() -> state));
            case "ads" -> new PhoneFallbackAds(appHost(), PhoneClient::sendStore, PhoneConfig::adsActivePerPlayer,
                    PhoneConfig::adsKeepDays);
            case "map" -> new PhoneFallbackMap(appHost(), PhoneClient::sendStore);
            case "mairie" -> new PhoneFallbackTown(appHost(), PhoneClient::sendTown,
                    (key, args) -> net.minecraft.client.resources.language.I18n.get(key, args),
                    amount -> CoinMath.format(amount).getString(),
                    dev.oneforallsurvival.economy.EconomyConfig::treasuryReasonMax);
            case "echo" -> new PhoneFallbackEcho(appHost(), PhoneClient::sendEcho, pictures(), PhoneConfig::echoMaxText);
            case "shadow" -> new PhoneFallbackShadow(appHost(), PhoneClient::sendShadow, PhoneConfig::shadowMaxText,
                    PhoneConfig::shadowKeepHours);
            default -> new PhoneFallbackStore(appHost(), PhoneClient::sendStore,
                    amount -> CoinMath.format(amount).getString());
        });
    }

    private PhoneFallbackApp.Host appHost() {
        return new PhoneFallbackApp.Host() {
            @Override
            public int session() {
                return state.session();
            }

            @Override
            public long millis() {
                return Util.getMillis();
            }

            @Override
            public long serverNow() {
                return state.serverMillis() + (Util.getMillis() - receivedAt);
            }

            @Override
            public int zoneOffsetSeconds() {
                return state.zoneOffsetSeconds();
            }

            @Override
            public void changed() {
                appDirty = true;
            }

            @Override
            public void top() {
                appScroll = 0;
                appFromEnd = -1;
                appFocus = "";
                appDirty = true;
            }

            @Override
            public void bottom() {
                appScroll = Integer.MAX_VALUE; // ramené dans ses bornes à la mise en page
                appDirty = true;
            }

            @Override
            public boolean atBottom() {
                return appLayout == null || appScroll >= appLayout.maxScroll();
            }

            @Override
            public void keepFromEnd() {
                if (appLayout != null) {
                    appFromEnd = Math.max(0, appLayout.maxScroll() - appScroll);
                    appDirty = true;
                }
            }

            @Override
            public void home() {
                closeApp();
            }

            @Override
            public List<String> installed() {
                return state.home().apps().stream().map(StoreApp::id).toList();
            }

            @Override
            public boolean mayorApp() {
                return state.home().mayorApp();
            }

            @Override
            public void open(String name) {
                openApp(name);
            }

            @Override
            public void write(String number) {
                closeApp();
                PhoneMessageStatePacket.Chat known = chatOf(number);
                openThread(number, known == null ? "" : known.name());
            }
        };
    }

    private void closeApp() {
        PhoneFallbackApp open = apps.get(appName);
        if (open != null) {
            open.leave();
        }
        dropAppPictures();
        appName = "";
        page = Page.HOME;
        appDirty = false;
        rebuild();
    }

    private static String reachOf(PhoneStatePacket s) {
        return s.lock() != Lock.UNLOCKED ? "" : s.airplane() ? "plane" : s.net().bars() > 0 ? "on" : "none";
    }

    /** Le dernier grade vu dans la vue (lot Maire M4). */
    private boolean mayorSeen;

    /** Un nouvel état du téléphone : le réseau qui change se redemande, une appli désinstallée se ferme. */
    private void appView(PhoneStatePacket next) {
        String now = reachOf(next);
        boolean graded = next.home().mayorApp() != mayorSeen;
        mayorSeen = next.home().mayorApp();
        boolean changed = !now.isEmpty() && !reach.isEmpty() && !now.equals(reach);
        reach = now;
        PhoneFallbackApp open = page == Page.APP ? apps.get(appName) : null;
        if (open == null) {
            return;
        }
        for (StoreApp app : StoreApp.values()) {
            if (PhoneFallbackStore.page(app).equals(appName) && !next.home().apps().contains(app)) {
                closeApp();
                return;
            }
        }
        // Nommé ou démis, l'appli Mairie restée ouverte redemande ce qu'elle a le droit de montrer.
        if (changed || graded && open instanceof PhoneFallbackTown) {
            open.reach();
            appDirty = true;
        }
    }

    /** Reconstruit la feuille de l'appli si un geste ou un état l'a changée. */
    private void flushApp() {
        if (appDirty && page == Page.APP) {
            rebuild();
        }
        appDirty = false;
    }

    private void buildApp() {
        PhoneFallbackApp open = apps.get(appName);
        if (open == null) {
            page = Page.HOME;
            buildHome();
            return;
        }
        PhoneFallbackSheet sheet = open.sheet();
        PhoneFallbackSheet.Layout layout = appFromEnd < 0
                ? sheet.place(inner, font.lineHeight, font::width, appScroll)
                : sheet.placeFromEnd(inner, font.lineHeight, font::width, appFromEnd);
        appFromEnd = -1;
        appLayout = layout;
        appScroll = layout.scroll();
        for (PhoneFallbackSheet.Placed placed : layout.placed()) {
            if (placed instanceof PhoneFallbackSheet.Press p) {
                addSheetButton(p.rect(), p.button());
            } else if (placed instanceof PhoneFallbackSheet.Input i) {
                addSheetField(i.rect(), i.field());
            } else if (placed instanceof PhoneFallbackSheet.Picture p && p.art().press() != null) {
                Runnable press = p.art().press();
                add(p.art().id(), new FitButton(p.rect(), Component.empty(), b -> {
                    press.run();
                    appDirty = true;
                }, null));
            }
        }
    }

    private void addSheetButton(Rect r, PhoneFallbackSheet.Btn button) {
        Component full = button.label();
        Component shown = button.data() ? fitted(full, r.width()) : full;
        FitButton b = new FitButton(r, shown, w -> {
            button.press().run();
            appDirty = true;
        }, full);
        if (!shown.getString().equals(full.getString())) {
            b.setTooltip(Tooltip.create(full));
        }
        b.active = button.active();
        b.lit = button.lit();
        add(button.id(), b);
    }

    private void addSheetField(Rect r, PhoneFallbackSheet.Field field) {
        AbstractWidget box;
        if (field.area()) {
            MultiLineEditBox area = new MultiLineEditBox(font, r.x(), r.y(), r.width(), r.height(), field.hint(),
                    field.hint());
            area.setCharacterLimit(field.max());
            area.setValue(field.value());
            area.setValueListener(field.change());
            box = area;
        } else {
            EditBox line = new EditBox(font, r.x() + 1, r.y() + 1, r.width() - 2, r.height() - 2, field.hint());
            line.setMaxLength(field.max());
            line.setValue(field.value());
            line.setResponder(field.change());
            box = line;
        }
        add(field.id(), box);
        if (field.id().equals(appFocus) || appFocus.isEmpty() && field.focus()) {
            appFocus = field.id();
            setFocused(box);
        }
    }

    /** Entrée dans le champ d'une ligne qui a la main : le geste de son bouton. */
    private boolean submitAppField() {
        PhoneFallbackApp open = apps.get(appName);
        if (open == null) {
            return false;
        }
        for (Map.Entry<String, AbstractWidget> e : named.entrySet()) {
            if (e.getValue() == getFocused() && e.getValue() instanceof EditBox && open.submit(e.getKey())) {
                appDirty = true;
                flushApp();
                return true;
            }
        }
        return false;
    }

    /** Le nom du champ qui a la main, retenu avant une reconstruction. */
    private void keepAppFocus() {
        if (page != Page.APP) {
            return;
        }
        for (Map.Entry<String, AbstractWidget> e : named.entrySet()) {
            if (e.getValue() == getFocused()) {
                appFocus = e.getValue() instanceof EditBox || e.getValue() instanceof MultiLineEditBox ? e.getKey() : "";
                return;
            }
        }
    }

    /** Le texte, les dessins et la barre de défilement de la feuille de l'appli. */
    private void drawApp(GuiGraphics g) {
        PhoneFallbackSheet.Layout layout = appLayout;
        if (layout == null) {
            return;
        }
        for (PhoneFallbackSheet.Placed placed : layout.placed()) {
            if (placed instanceof PhoneFallbackSheet.Line l) {
                Rect r = l.rect();
                int x = l.centered() ? r.x() + (r.width() - font.width(l.text())) / 2 : r.x();
                g.drawString(font, l.text(), x, r.y(), l.color(), true);
            }
        }
        if (layout.track() != null && layout.thumb() != null) {
            Rect t = layout.track();
            Rect c = layout.thumb();
            g.fill(t.x(), t.y(), t.x() + t.width(), t.y() + t.height(), dev.oneforallsurvival.bench.client.BenchTheme.WELL);
            g.fill(c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), dev.oneforallsurvival.bench.client.BenchTheme.BRASS);
        }
    }

    /** Les dessins de la feuille, par-dessus les boutons qui les rendent touchables. */
    private void drawAppArt(GuiGraphics g) {
        PhoneFallbackSheet.Layout layout = appLayout;
        if (page != Page.APP || layout == null || shownCall != PhoneFallbackCall.Mode.NONE) {
            return;
        }
        for (PhoneFallbackSheet.Placed placed : layout.placed()) {
            if (!(placed instanceof PhoneFallbackSheet.Picture p)) {
                continue;
            }
            if (apps.get(appName) instanceof PhoneFallbackMap map && map.data() != null) {
                drawMap(g, p.rect(), map.data());
            } else if (apps.get(appName) instanceof PhoneFallbackEcho echo) {
                drawShot(g, p.rect(), echo.shot(p.art().id()));
            }
        }
    }

    // --- Photos d'Écho (vignettes et photo en entier) ----------------------------------------------------------------

    /** Les dernières photos d'Écho décodées ; toutes libérées en quittant l'appli ou l'écran. */
    private final Map<String, Optional<PhotoTexture>> appPictures = new LinkedHashMap<>(16, 0.75f, true);
    private static final int APP_PICTURES = 12;
    private final PhotoFetcher thumbFetcher = new PhotoFetcher();

    private PhoneFallbackEcho.Pictures pictures() {
        return new PhoneFallbackEcho.Pictures() {
            @Override
            public List<PhotoRef> gallery() {
                return PhotoClient.gallery();
            }

            @Override
            public boolean galleryLoaded() {
                return PhotoClient.galleryLoaded();
            }

            @Override
            public void askGallery() {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.list(state.session()));
            }

            @Override
            public boolean hasThumb(UUID photo) {
                return PhotoClient.thumb(photo) != null;
            }

            @Override
            public boolean thumbMissing(UUID photo) {
                return PhotoClient.thumbMissing(photo);
            }

            @Override
            public boolean hasImage(UUID photo) {
                return PhotoClient.image(photo) != null;
            }

            @Override
            public boolean missing(UUID photo) {
                return PhotoClient.missing(photo);
            }

            @Override
            public boolean removed(UUID photo) {
                return PhotoClient.removed(photo);
            }

            @Override
            public void retry(UUID photo) {
                PhotoClient.retry(photo);
            }
        };
    }

    /** Demande les vignettes des publications qu'on voit et l'image regardée ; les deux se partagent la file du serveur. */
    private void pumpEcho() {
        PhoneFallbackSheet.Layout layout = appLayout;
        if (page != Page.APP || layout == null || !(apps.get(appName) instanceof PhoneFallbackEcho echo)) {
            return;
        }
        List<String> shown = new ArrayList<>();
        for (PhoneFallbackSheet.Placed placed : layout.placed()) {
            if (placed instanceof PhoneFallbackSheet.Picture p) {
                shown.add(p.art().id());
            }
        }
        long now = System.currentTimeMillis();
        fetcher.want(echo.imagesWanted());
        for (UUID photo : fetcher.next(p -> PhotoClient.image(p) != null || PhotoClient.missing(p)
                || PhotoClient.removed(p), now)) {
            if (PhotoClient.request(photo)) {
                PhoneClient.sendMedia(PhoneMediaUploadPacket.fetch(state.session(), photo));
            } else {
                fetcher.done(photo);
            }
        }
        thumbFetcher.want(echo.thumbsWanted(shown));
        for (UUID photo : thumbFetcher.next(p -> PhotoClient.thumb(p) != null || PhotoClient.thumbMissing(p)
                || PhotoClient.removed(p), now, fetcher.inFlight())) {
            PhoneClient.sendMedia(PhoneMediaUploadPacket.fetchThumb(state.session(), photo));
        }
    }

    private void drawShot(GuiGraphics g, Rect r, @Nullable PhoneFallbackEcho.Shot shot) {
        if (shot == null) {
            return;
        }
        g.fill(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(), 0x66000000);
        byte[] bytes = shot.note() != null ? null
                : shot.thumb() ? PhotoClient.thumb(shot.photo()) : PhotoClient.image(shot.photo());
        Optional<PhotoTexture> texture = bytes == null ? Optional.empty() : appPicture(shot, bytes);
        if (texture.isPresent()) {
            Rect to = PhoneFallbackPhotos.fit(r, texture.get().width(), texture.get().height());
            texture.get().draw(g, to.x(), to.y(), to.width(), to.height());
            return;
        }
        Component note = shot.note() != null ? shot.note() : PhoneFallbackApp.tr("echo.photo_missing");
        List<String> lines = PhoneFallbackSheet.lines(note.getString(), r.width() - 4, font::width);
        int y = r.y() + (r.height() - lines.size() * (font.lineHeight + 1)) / 2;
        for (String line : lines) {
            g.drawString(font, line, r.x() + (r.width() - font.width(line)) / 2, y, WHITE, true);
            y += font.lineHeight + 1;
        }
    }

    private Optional<PhotoTexture> appPicture(PhoneFallbackEcho.Shot shot, byte[] bytes) {
        String key = (shot.thumb() ? "v" : "i") + shot.photo();
        Optional<PhotoTexture> known = appPictures.get(key);
        if (known != null) {
            return known;
        }
        Optional<PhotoTexture> made = PhotoTexture.of(bytes);
        appPictures.put(key, made);
        if (appPictures.size() > APP_PICTURES) {
            var oldest = appPictures.values().iterator();
            oldest.next().ifPresent(PhotoTexture::close);
            oldest.remove();
        }
        return made;
    }

    /** Libère les photos décodées d'une appli et oublie les demandes en cours. */
    private void dropAppPictures() {
        appPictures.values().forEach(t -> t.ifPresent(PhotoTexture::close));
        appPictures.clear();
        thumbFetcher.reset();
        if (page == Page.APP) {
            fetcher.reset();
        }
    }

    /** Les textes et les libellés de la feuille d'appli montrée (essais réels : ce que l'écran donne à lire). */
    public String appWords() {
        StringBuilder out = new StringBuilder();
        if (page == Page.APP && appLayout != null) {
            for (PhoneFallbackSheet.Placed placed : appLayout.placed()) {
                if (placed instanceof PhoneFallbackSheet.Line l) {
                    out.append(l.text()).append(' ');
                } else if (placed instanceof PhoneFallbackSheet.Press p) {
                    out.append(p.button().label().getString()).append(' ');
                }
            }
        }
        return out.toString();
    }

    /** Les photos d'Écho décodées à l'écran (essais réels : zéro une fois l'appli quittée). */
    public int appPictureCount() {
        return appPictures.size();
    }

    @Override
    public void showShadow(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket next) {
        PhoneFallbackApp open = page == Page.APP ? apps.get(appName) : null;
        if (open instanceof PhoneFallbackShadow shadow) {
            shadow.accept(next.body());
            flushApp();
        }
    }

    @Override
    public void showEcho(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket next) {
        PhoneFallbackApp open = page == Page.APP ? apps.get(appName) : null;
        if (open instanceof PhoneFallbackEcho echo) {
            echo.accept(next.body());
            flushApp();
            pumpEcho();
        }
    }

    /** La carte : le nord en haut, la portée de chaque antenne, son mât, le joueur en blanc. */
    private void drawMap(GuiGraphics g, Rect r, PhoneFallbackMap.Data map) {
        int side = Math.min(r.width(), r.height());
        int left = r.x() + (r.width() - side) / 2;
        g.fill(left, r.y(), left + side, r.y() + side, 0xE010141C);
        PhoneFallbackMap.Square square = PhoneFallbackMap.square(map);
        g.enableScissor(left, r.y(), left + side, r.y() + side);
        for (var a : map.antennas()) {
            disc(g, left + square.across(a.x(), side), r.y() + square.down(a.z(), side),
                    square.length(map.range(), side), PhoneFallbackMap.color(a.state()) & 0x00FFFFFF | 0x30000000);
        }
        for (var a : map.antennas()) {
            int x = left + square.across(a.x(), side);
            int y = r.y() + square.down(a.z(), side);
            g.fill(x - 2, y - 2, x + 2, y + 2, PhoneFallbackMap.color(a.state()));
        }
        int x = left + square.across(map.x(), side);
        int y = r.y() + square.down(map.z(), side);
        g.fill(x - 2, y - 2, x + 3, y + 3, 0xFF000000);
        g.fill(x - 1, y - 1, x + 2, y + 2, WHITE);
        g.disableScissor();
        String north = PhoneFallbackApp.tr("map.north").getString();
        g.drawString(font, north, left + side - font.width(north) - 2, r.y() + 2, WHITE, true);
    }

    private static void disc(GuiGraphics g, int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy < radius; dy++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0.0, (double) radius * radius - (dy + 0.5) * (dy + 0.5))));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    @Override
    public void showTown(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket next) {
        PhoneFallbackApp open = page == Page.APP ? apps.get(appName) : null;
        if (open instanceof PhoneFallbackTown town) {
            town.accept(next);
            flushApp();
        }
    }

    @Override
    public void showStore(PhoneStoreStatePacket next) {
        PhoneFallbackApp open = page == Page.APP ? apps.get(appName) : null;
        if (open instanceof PhoneFallbackStore store) {
            store.accept(next.body());
        } else if (open instanceof PhoneFallbackNotes notes) {
            notes.accept(next.body());
        } else if (open instanceof PhoneFallbackAds ads) {
            ads.accept(next.body());
        } else if (open instanceof PhoneFallbackMap map && next.body() instanceof PhoneStoreStatePacket.MapPart part) {
            map.accept(part);
        }
        flushApp();
    }

    // --- Messages (lot T3, tâche 10) ---------------------------------------------------------------------------------

    private void sendMessage(PhoneMessageActionPacket.Action action, String number, String text) {
        PhoneClient.sendMessage(new PhoneMessageActionPacket(state.session(), action, number, text));
    }

    @Nullable
    private PhoneMessageStatePacket.Chat chatOf(String number) {
        for (PhoneMessageStatePacket.Chat c : chats) {
            if (c.number().equals(number)) {
                return c;
            }
        }
        return null;
    }

    /** La liste des conversations : « Nouveau » en tête, une ligne par conversation (qui défile), « Retour ». */
    private void buildMessages() {
        List<String> ids = new ArrayList<>();
        Map<String, PhoneMessageStatePacket.Chat> byId = new LinkedHashMap<>();
        for (PhoneMessageStatePacket.Chat c : chats) {
            String id = "msg-chat-" + c.number();
            ids.add(id);
            byId.put(id, c);
        }
        PhoneFallbackLayout.SimSheet layout = PhoneFallbackLayout.messageSheet(inner, font.lineHeight, ids,
                msgListScroll);
        msgLayout = layout;
        msgListScroll = layout.scroll();
        add("msg-new", new FitButton(layout.remove(), Component.translatable(KEY + "messages.new"), b -> {
            page = Page.NEWMSG;
            msgNote = Component.empty();
            newScroll = 0;
            sendCall(PhoneCallActionPacket.Action.OPEN_PHONE_APP, ""); // le carnet : les contacts à choisir
            rebuild();
        }, null));
        for (Map.Entry<String, Rect> row : layout.rows().entrySet()) {
            PhoneMessageStatePacket.Chat c = byId.get(row.getKey());
            String who = PhoneFallbackMessages.title(c.name(), c.number());
            String label = (c.undelivered() ? "! " : "") + who + (c.unread() > 0 ? " (" + c.unread() + ")" : "");
            Component full = Component.literal(label);
            Component shown = fitted(full, row.getValue().width());
            FitButton b = new FitButton(row.getValue(), shown, btn -> openThread(c.number(), c.name()), full);
            String preview = c.photo() ? Component.translatable(KEY + "messages.photo").getString()
                    + (c.preview().isEmpty() ? "" : " " + c.preview()) : c.preview();
            b.setTooltip(Tooltip.create(Component.literal(who + " : " + preview)));
            add(row.getKey(), b);
        }
        add("back", new FitButton(layout.back(), Component.translatable(KEY + "back"), b -> {
            if (sharePhoto != null) {
                // Partage abandonné : retour à la galerie, sur la même photo.
                sharePhoto = null;
                page = Page.PHOTOS;
            } else {
                page = Page.HOME;
            }
            rebuild();
        }, null));
    }

    private void openThread(String number, String name) {
        threadNumber = number;
        threadName = name;
        threadLines = List.of();
        threadScroll = 0;
        msgInput = "";
        msgNote = Component.empty();
        typingUntil = 0L;
        deleteArmed = false;
        inputFocused = true;
        page = Page.THREAD;
        sendMessage(PhoneMessageActionPacket.Action.OPEN, number, "");
        PhoneClient.sendMedia(PhoneMediaUploadPacket.list(state.session())); // « Enregistrer » : la galerie à jour
        if (sharePhoto != null) {
            // La photo choisie dans la galerie part dans cette conversation (le serveur juge le droit et le frein).
            UUID shared = sharePhoto;
            sharePhoto = null;
            PhoneClient.sendMessage(new PhoneMessageActionPacket(state.session(),
                    PhoneMessageActionPacket.Action.SEND_PHOTO, number, "", shared));
        }
        rebuild();
    }

    /** Un fil : ses bulles (dessinées), le champ de saisie, « Envoyer » (et « Renvoyer »), « Retour », « Supprimer ». */
    private void buildThread() {
        PhoneMessageStatePacket.Line undelivered = null;
        for (PhoneMessageStatePacket.Line l : threadLines) {
            if (l.out() && l.undelivered()) {
                undelivered = l;
            }
        }
        PhoneFallbackLayout.ThreadScreen layout = PhoneFallbackLayout.thread(inner, font.lineHeight,
                undelivered != null);
        threadLayout = layout;
        List<PhoneMessageStatePacket.Line> shown = new ArrayList<>(threadLines.size());
        for (PhoneMessageStatePacket.Line l : threadLines) {
            boolean gone = l.photo() != null && !l.photoGone() && PhotoClient.removed(l.photo());
            shown.add(gone ? new PhoneMessageStatePacket.Line(l.id(), l.out(), l.text(), l.atMillis(),
                    l.undelivered(), l.photo(), true, l.extra(), l.extraGone()) : l);
        }
        bubbles = PhoneFallbackMessages.bubbles(shown, inner.width(), font::width,
                Component.translatable(KEY + "messages.photo").getString(),
                Component.translatable(KEY + "messages.photo_removed").getString(), this::extraWord);
        threadScroll = PhoneFallbackMessages.clampScroll(threadScroll,
                PhoneFallbackMessages.contentHeight(bubbles, font.lineHeight), layout.bubbles().height());
        Rect r = layout.input();
        EditBox box = new EditBox(font, r.x(), r.y(), r.width(), r.height(),
                Component.translatable(KEY + "messages.placeholder"));
        box.setMaxLength(MessageRules.MAX_TEXT);
        box.setHint(Component.translatable(KEY + "messages.placeholder"));
        box.setValue(PhoneFallbackMessages.limit(msgInput));
        box.setResponder(value -> {
            msgInput = value;
            long now = Util.getMillis();
            if (!value.isEmpty() && now - typingSentAt >= TYPING_EVERY_MS) {
                typingSentAt = now;
                sendMessage(PhoneMessageActionPacket.Action.TYPING, threadNumber, "");
            }
        });
        inputBox = box;
        add("msg-input", box);
        if (inputFocused) {
            setFocused(box);
            box.setFocused(true);
        }
        add("msg-send", new FitButton(layout.send(), Component.translatable(KEY + "messages.send"),
                b -> sendThread(), null));
        if (undelivered != null && layout.resend() != null) {
            UUID id = undelivered.id();
            add("msg-resend", new FitButton(layout.resend(), Component.translatable(KEY + "messages.resend"),
                    b -> sendMessage(PhoneMessageActionPacket.Action.RESEND, threadNumber, id.toString()), null));
        }
        add("back", new FitButton(layout.back(), Component.translatable(KEY + "back"), b -> {
            page = Page.MESSAGES;
            deleteArmed = false;
            rebuild();
        }, null));
        add("msg-delete", new FitButton(layout.delete(), Component.translatable(KEY + "messages."
                + (deleteArmed ? "confirm" : "delete")), b -> {
                    if (!deleteArmed) {
                        deleteArmed = true;
                        rebuild();
                        return;
                    }
                    sendMessage(PhoneMessageActionPacket.Action.DELETE, threadNumber, "");
                    deleteArmed = false;
                    page = Page.MESSAGES;
                    rebuild();
                }, null));
    }

    /** Le mot de la langue d'une bulle position, vocal ou contact. */
    private String extraWord(PhoneMessageStatePacket.Line l) {
        var e = l.extra();
        return switch (e.kind()) {
            case LOCATION -> Component.translatable(KEY + "messages.extra_location", e.x(), e.z()).getString();
            case VOICE -> l.extraGone() ? Component.translatable(KEY + "messages.extra_voice_gone").getString()
                    : Component.translatable(KEY + "messages.extra_voice",
                            PhoneFallbackMessages.duration(e.n())).getString();
            case CONTACT -> Component.translatable(KEY + "messages.extra_contact", e.label(), e.value()).getString();
        };
    }

    private void sendThread() {
        if (PhoneFallbackMessages.canSend(msgInput)) {
            sendMessage(PhoneMessageActionPacket.Action.SEND, threadNumber, msgInput);
        }
    }

    /**
     * « Nouvelle conversation » : le numéro (chiffres), « Écrire » ouvre le fil, la liste des contacts du carnet (un clic
     * ouvre le fil du contact, comme dans la page), « Retour ».
     */
    private void buildNewMessage() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < contacts.size(); i++) {
            ids.add("msg-contact-" + i);
        }
        PhoneFallbackLayout.NewMessage layout = PhoneFallbackLayout.newMessage(inner, font.lineHeight, ids, newScroll);
        newLayout = layout;
        newScroll = layout.scroll();
        Rect r = layout.number();
        EditBox box = new CodeBox(font, r.x(), r.y(), r.width(), r.height(),
                Component.translatable(KEY + "messages.number"));
        box.setMaxLength(DIAL_MAX);
        box.setFilter(t -> t.chars().allMatch(c -> c >= '0' && c <= '9'));
        box.setHint(Component.translatable(KEY + "messages.number"));
        box.setValue(newNumber);
        box.setResponder(value -> newNumber = value);
        numberBox = box;
        add("msg-number", box);
        setFocused(box);
        box.setFocused(true);
        add("msg-write", new FitButton(layout.write(), Component.translatable(KEY + "messages.write"),
                b -> writeToNumber(), null));
        for (Map.Entry<String, Rect> row : layout.rows().entrySet()) {
            dev.oneforallsurvival.phone.call.Contact c = contacts
                    .get(Integer.parseInt(row.getKey().substring("msg-contact-".length())));
            String who = PhoneFallbackMessages.title(c.name(), c.number());
            Component full = Component.literal(who);
            FitButton b = new FitButton(row.getValue(), fitted(full, row.getValue().width()), btn -> {
                newNumber = "";
                openThread(c.number(), c.name());
            }, full);
            b.setTooltip(Tooltip.create(Component.literal(c.number())));
            add(row.getKey(), b);
        }
        add("back", new FitButton(layout.back(), Component.translatable(KEY + "back"), b -> {
            page = Page.MESSAGES;
            rebuild();
        }, null));
    }

    private void writeToNumber() {
        java.util.Optional<String> number = dev.oneforallsurvival.phone.net.SimNumbers.parse(newNumber);
        if (number.isEmpty()) {
            msgNote = Component.translatable(MessageService.MESSAGE + "bad_number");
            msgNoteAlert = true;
            msgNoteUntil = Util.getMillis() + NOTE_MS;
            return;
        }
        PhoneMessageStatePacket.Chat known = chatOf(number.get());
        newNumber = "";
        openThread(number.get(), known == null ? "" : known.name());
    }

    private void buildSettings(String keptOld, String keptNew, String keptConfirm) {
        PhoneFallbackLayout.Settings layout = PhoneFallbackLayout.settings(inner, font.lineHeight);
        settingsLayout = layout;
        Map<String, Rect> rows = layout.rows();
        // « SIM : 06 12 34 56 78 » pour une ligne ; sinon l'état seul (« Aucune carte SIM », « SIM inconnue »…).
        Component simRow = PhoneStatusText.card(net().sim()) == PhoneStatusText.Shown.NUMBER
                ? Component.translatable(KEY + "sim", simShort()) : simShort();
        add("sim", new FitButton(rows.get("sim"), simRow, b -> {
            page = Page.SIM;
            message = Component.empty();
            requestsOpen = false;
            simScroll = 0;
            rebuild();
        }, null));
        add("airplane", new FitButton(rows.get("airplane"), Component.translatable(KEY + "airplane",
                Component.translatable(KEY + (state.airplane() ? "on" : "off"))), b -> send(Action.AIRPLANE, "", "",
                        !state.airplane()), null));
        add("wallpaper", new FitButton(rows.get("wallpaper"), Component.translatable(KEY + "wallpaper",
                Component.translatable(KEY + "wallpaper." + wallpaper())), b -> send(Action.WALLPAPER,
                        nextWallpaper(wallpaper()), "", false), null));
        add("faceid", new FitButton(rows.get("faceid"), Component.translatable(KEY + "face_id",
                Component.translatable(KEY + (state.faceId() ? "on" : "off"))), b -> toggleFaceId(), null));
        oldBox = digits("old", rows.get("old"), keptOld);
        newBox = digits("new", rows.get("new"), keptNew);
        confirmBox = digits("confirm", rows.get("confirm"), keptConfirm);
        add("change", new FitButton(rows.get("change"), Component.translatable(KEY + "change_code"),
                b -> changeCode(), null));
        add("lock", new FitButton(rows.get("lock"), Component.translatable(KEY + "lock"),
                b -> send(Action.LOCK, "", "", false), null));
        add("erase", new FitButton(rows.get("erase"),
                Component.translatable(KEY + (eraseArmed ? "erase_confirm" : "erase")), b -> erase(), null));
        add("back", new FitButton(rows.get("back"), Component.translatable(KEY + "back"), b -> {
            page = Page.HOME;
            eraseArmed = false;
            message = Component.empty();
            rebuild();
        }, null));
    }

    /** La feuille « Carte SIM » : « Retirer », la liste qui défile (cartes, « Demander une carte », opérateurs), « Retour ». */
    private void buildSim() {
        PhoneNetView n = net();
        List<String> ids = new ArrayList<>();
        Map<String, Runnable> actions = new LinkedHashMap<>();
        Map<String, Component> labels = new LinkedHashMap<>();
        Map<String, Boolean> enabled = new LinkedHashMap<>();
        for (PhoneSims.SimChoice c : n.choices()) {
            String id = "sim-choice-" + c.slot();
            ids.add(id);
            labels.put(id, Component.literal(c.number() + " · " + c.operator() + " · ")
                    .append(Component.translatable(KEY + "validity." + c.validity().name().toLowerCase(Locale.ROOT))));
            int slot = c.slot();
            actions.put(id, () -> send(Action.INSERT_SIM, String.valueOf(slot), "", false));
        }
        if (n.plan() != null && n.plan().unpaid() > 0L) {
            ids.add("sim-pay");
            labels.put("sim-pay", Component.translatable(KEY + "sim_pay", CoinMath.format(n.plan().unpaid())));
            actions.put("sim-pay", () -> send(Action.PAY_PLAN, "", "", false));
        }
        if (n.choices().isEmpty()) {
            ids.add("sim-none");
            labels.put("sim-none", Component.translatable(KEY + "no_choices"));
            enabled.put("sim-none", false);
        }
        ids.add("sim-request");
        labels.put("sim-request", Component.literal(requestsOpen ? "\u25be " : "\u25b8 ")
                .append(Component.translatable(KEY + "sim_request")));
        // Ni avec une carte active ni en mode avion : le serveur ne propose alors aucun opérateur (même choix que la page).
        enabled.put("sim-request", PhoneStatusText.requestOffered(n.sim(), state.airplane()));
        actions.put("sim-request", () -> {
            requestsOpen = !requestsOpen;
            rebuild();
        });
        if (requestsOpen && PhoneStatusText.requestOffered(n.sim(), state.airplane())) {
            for (PhoneNetView.OperatorChoice o : n.requestable()) {
                String id = "request-" + o.id();
                ids.add(id);
                labels.put(id, Component.translatable(KEY + "request_row", o.name(), o.bars()));
                String op = o.id();
                actions.put(id, () -> send(Action.REQUEST_SIM, op, "", false));
            }
            if (n.requestable().isEmpty()) {
                ids.add("request-none");
                labels.put("request-none", Component.translatable(KEY + "no_requestable"));
                enabled.put("request-none", false);
            }
        }
        simBlock = planBlock();
        PhoneFallbackLayout.SimSheet layout = PhoneFallbackLayout.simSheet(inner, font.lineHeight, ids, simScroll,
                simBlock);
        simLayout = layout;
        simScroll = layout.scroll();
        FitButton remove = new FitButton(layout.remove(), Component.translatable(KEY + "sim_remove"),
                b -> send(Action.REMOVE_SIM, "", "", false), null);
        remove.active = n.sim() != PhoneSims.Validity.NONE;
        add("sim-remove", remove);
        for (Map.Entry<String, Rect> row : layout.rows().entrySet()) {
            String id = row.getKey();
            Runnable action = actions.get(id);
            // Une donnée libre (carte, opérateur) est coupée par « … » ; un texte fixe est rétréci par son bouton.
            Component label = PhoneFallbackLayout.cutWithEllipsis(id)
                    ? fitted(labels.get(id), row.getValue().width()) : labels.get(id);
            FitButton b = new FitButton(row.getValue(), label,
                    btn -> {
                        if (action != null) {
                            action.run();
                        }
                    }, labels.get(id));
            b.active = enabled.getOrDefault(id, true);
            // Libellé coupé (« 06 12 34 56 78… ») : la bulle donne le texte entier, opérateur et état compris.
            if (!label.getString().equals(labels.get(id).getString())) {
                b.setTooltip(Tooltip.create(labels.get(id)));
            }
            add(id, b);
        }
        add("back", new FitButton(layout.back(), Component.translatable(KEY + "back"), b -> {
            page = Page.SETTINGS;
            message = Component.empty();
            rebuild();
        }, null));
    }

    /** Les lignes de l'abonnement (lot T6, tâche 6), chacune passée à la ligne sans couper un montant. */
    private List<PhoneFallbackLayout.Wrapped> planLines(List<PhonePlanText.Line> lines) {
        return lines.stream()
                .map(l -> PhoneFallbackLayout.whole(l.text().getString(), inner.width(), font::width))
                .toList();
    }

    /** La hauteur de l'abonnement sur la feuille « Carte SIM » ; nulle tant qu'un message tient sa place. */
    private int planBlock() {
        return message.getString().isEmpty() ? PhoneFallbackLayout.height(
                planLines(PhonePlanText.lines(net().plan(), CoinMath::format)), font.lineHeight) : 0;
    }

    /** Un libellé coupé par « … » s'il ne tient pas dans un bouton de cette largeur (jamais rétréci illisible). */
    private Component fitted(Component text, int buttonWidth) {
        String s = text.getString();
        String cut = PhoneFallbackLayout.ellipsize(s, PhoneFallbackLayout.textRoom(buttonWidth), font::width);
        return cut.equals(s) ? text : Component.literal(cut);
    }

    /** Un champ de quatre chiffres, masqué ; son libellé est dessiné au-dessus de lui ({@link #drawSettings}). */
    private EditBox digits(String name, Rect r, String kept) {
        EditBox box = new CodeBox(font, r.x() + 1, r.y() + 1, r.width() - 2, r.height() - 2,
                Component.translatable(KEY + name + "_code"));
        box.setMaxLength(PhoneCode.LENGTH);
        box.setFilter(s -> s.chars().allMatch(c -> c >= '0' && c <= '9'));
        // Un code ne s'affiche jamais en clair : un astérisque par chiffre.
        box.setFormatter((text, start) -> FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
        box.setValue(kept);
        add(name, box);
        return box;
    }

    private void add(String name, AbstractWidget widget) {
        named.put(name, widget);
        addRenderableWidget(widget);
    }

    // --- Gestes ----------------------------------------------------------------------------------------------------

    private void digit(char d) {
        if (page != Page.CODE || lockedOut() || entry.length() >= PhoneCode.LENGTH) {
            return;
        }
        entry.append(d);
        if (entry.length() < PhoneCode.LENGTH) {
            return;
        }
        String code = entry.toString();
        entry.setLength(0);
        if (state.lock() == Lock.SETUP) {
            if (setupFirst == null) {
                setupFirst = code;
                message = Component.empty();
            } else if (setupFirst.equals(code)) {
                setupFirst = null;
                send(Action.SETUP, code, setupWallpaper, false);
            } else {
                setupFirst = null;
                alert(Component.translatable(KEY + "mismatch"));
            }
        } else if (state.lock() == Lock.LOCKED) {
            send(Action.UNLOCK, code, "", false);
        }
    }

    private void backspace() {
        if (entry.length() > 0) {
            entry.setLength(entry.length() - 1);
        }
    }

    private void changeCode() {
        String old = oldBox.getValue();
        String fresh = newBox.getValue();
        String confirm = confirmBox.getValue();
        if (!fresh.equals(confirm)) {
            confirmBox.setValue("");
            alert(Component.translatable(KEY + "mismatch"));
            return;
        }
        if (!PhoneCode.isValid(old) || !PhoneCode.isValid(fresh)) {
            alert(Component.translatable(KEY + "invalid_code"));
            return;
        }
        oldBox.setValue("");
        newBox.setValue("");
        confirmBox.setValue("");
        send(Action.CHANGE_CODE, old, fresh, false);
    }

    /**
     * L'interrupteur Face ID : le couper n'a pas besoin de code ; l'activer prend le code actuel du champ « code actuel »
     * (comme « Effacer »), que le serveur juge comme ailleurs. Seul le propriétaire le règle (le serveur répond sinon).
     */
    private void toggleFaceId() {
        if (state.faceId()) {
            send(Action.FACE_ID, "", "", false);
            return;
        }
        String code = oldBox.getValue();
        if (!PhoneCode.isValid(code)) {
            alert(Component.translatable(KEY + "face_id_needs_code"));
            return;
        }
        oldBox.setValue("");
        send(Action.FACE_ID, code, "", true);
    }

    /** Premier clic : arme (le code actuel doit être saisi) ; second clic : envoie l'effacement. */
    private void erase() {
        String code = oldBox.getValue();
        if (!PhoneCode.isValid(code)) {
            eraseArmed = false;
            alert(Component.translatable(KEY + "erase_needs_code"));
            rebuild();
            return;
        }
        if (!eraseArmed) {
            eraseArmed = true;
            rebuild();
            return;
        }
        eraseArmed = false;
        oldBox.setValue("");
        send(Action.ERASE, code, "", false);
        rebuild();
    }

    private void send(Action action, String first, String second, boolean flag) {
        PhoneClient.send(new PhoneActionPacket(state.session(), action, first, second, flag));
    }

    private void alert(Component text) {
        message = text;
        messageAlert = true;
        messageFromCall = false;
    }

    /** Le message de l'issue du dernier geste ; {@code NONE} laisse le message en place. */
    private void result(PhoneStatePacket s) {
        Result r = s.last();
        switch (r) {
            case NONE -> {
            }
            case WRONG_CODE -> alert(Component.translatable(KEY + "wrong_code", s.attemptsLeft()));
            case LOCKED_OUT -> alert(Component.translatable(KEY + "locked_out"));
            case INVALID_CODE -> alert(Component.translatable(KEY + "invalid_code"));
            case CODE_CHANGED -> {
                message = Component.translatable(KEY + "code_changed");
                messageAlert = false;
            }
            case NOT_OWNER -> alert(Component.translatable(KEY + "not_owner"));
            case ERASED -> alert(Component.translatable(KEY + "erased"));
            // Lot T2 : les textes figés à la tâche 7 (même clé que le nom de l'issue).
            case SIM_INSERTED, SIM_REMOVED, SIM_REQUESTED -> {
                message = Component.translatable(KEY + r.name().toLowerCase(Locale.ROOT));
                messageAlert = false;
            }
            case PLAN_PAID -> {
                message = Component.translatable(KEY + "plan_paid");
                messageAlert = false;
            }
            case PLAN_CANNOT_PAY -> alert(Component.translatable(KEY + "plan_cannot_pay"));
            case SIM_UNKNOWN, INVENTORY_FULL, ALREADY_REQUESTED, NO_NETWORK, REQUESTS_FULL ->
                    alert(Component.translatable(KEY + r.name().toLowerCase(Locale.ROOT)));
            // Retours d'essai du 27/11, Face ID : le repli montre le déverrouillage par le visage et le visage couvert ;
            // l'interrupteur est dans les Réglages, comme dans la page (même clé que le nom de l'issue).
            case FACE_UNLOCKED, FACE_ID_ON, FACE_ID_OFF -> {
                message = Component.translatable(KEY + r.name().toLowerCase(Locale.ROOT));
                messageAlert = false;
            }
            case FACE_NOT_RECOGNIZED -> alert(Component.translatable(KEY + "face_not_recognized"));
        }
    }

    /** La vue réseau montrée : réduite hors {@code UNLOCKED}, même si le paquet en portait plus. */
    private PhoneNetView net() {
        return state.lock() == Lock.UNLOCKED ? state.net() : state.net().locked();
    }

    /**
     * Ce que la barre d'état écrit à la place de l'opérateur : la règle de {@link PhoneStatusText}, la même que celle de
     * la page. Verrouillé, la carte n'y est que « aucune », « non reconnue » ou « présente », et 0 barre s'y lit « Pas de
     * service ».
     */
    private String carrier() {
        PhoneNetView n = net();
        PhoneStatusText.Shown shown = PhoneStatusText.carrier(n.sim(), state.lock() == Lock.UNLOCKED, state.airplane(),
                n.bars(), n.operator());
        return shown == PhoneStatusText.Shown.OPERATOR ? n.operator()
                : Component.translatable(shown.key()).getString();
    }

    /** Les barres se dessinent quand une ligne peut en avoir (carte active, hors mode avion), vides ou pleines. */
    private boolean barsShown() {
        return PhoneStatusText.barsShown(net().sim(), state.lock() == Lock.UNLOCKED, state.airplane());
    }

    /**
     * La carte logée en quelques mots (Réglages, tête de la feuille) : le numéro d'une ligne, sinon son état, lu dans la
     * vue (jamais déduit d'un numéro vide : une carte désactivée n'a pas de numéro sans être « non reconnue »).
     */
    private Component simShort() {
        PhoneNetView n = net();
        PhoneStatusText.Shown shown = PhoneStatusText.card(n.sim());
        if (shown == PhoneStatusText.Shown.NUMBER) {
            return Component.literal(n.number().isEmpty() ? "—" : n.number());
        }
        return Component.translatable(shown.key());
    }

    private void noteLockout() {
        lockoutEnd = state.lockoutSeconds() > 0 ? Util.getMillis() + state.lockoutSeconds() * 1000L : 0L;
    }

    private boolean lockedOut() {
        return Util.getMillis() < lockoutEnd;
    }

    @Override
    public void tick() {
        super.tick();
        if (calls.mode(Util.getMillis()) != shownCall) {
            rebuild(); // fin du message de fin d'appel : la page revient
            return;
        }
        if (page == Page.PHOTOS) {
            pumpPhotos();
        }
        if (page == Page.APP) {
            PhoneFallbackApp open = apps.get(appName);
            if (open != null) {
                open.tick();
            }
            flushApp();
            pumpEcho();
        }
        if (page == Page.CODE && lockedOutShown && !lockedOut()) {
            message = Component.empty();
            rebuild(); // fin du blocage : le clavier revient
        }
        if (page == Page.SIM && simLayout != null && simBlock != planBlock()) {
            rebuild(); // un message effacé ou venu sans reconstruction : « Retirer » suit l'abonnement
        }
    }

    /**
     * Un bouton retiré par {@link #rebuild} ne garde pas le focus : le clic qui reconstruit l'écran le lui remet après
     * {@code onPress}, et Espace ou Entrée l'actionnerait sous le nouvel écran ({@link PhoneFallbackFocus}).
     */
    private void dropStaleFocus() {
        if (getFocused() != null && PhoneFallbackFocus.kept(getFocused(), children()) == null) {
            setFocused(null);
        }
    }

    /**
     * Retours d'essai du 27/11 : les chiffres viennent de la touche ({@link PhoneKeys#key} : rangée du haut avec ou sans
     * Maj, clavier AZERTY compris, et pavé numérique), et non plus du caractère tapé, que la rangée du haut d'un clavier
     * AZERTY sans Maj ne donne pas ; {@link #charTyped} ne compte donc plus les chiffres, qui ne comptent qu'une fois.
     * Les touches « parler » et « chuchoter » du voice chat ne sont pas prises.
     */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (PhoneWebScreen.voiceKey(minecraft, key, scan)) {
            return false;
        }
        dropStaleFocus();
        boolean noCall = shownCall == PhoneFallbackCall.Mode.NONE;
        String k = PhoneKeys.key(key, modifiers);
        if (noCall && page == Page.CODE && k != null && !PhoneKeys.ENTER.equals(k)) {
            if (PhoneKeys.BACK.equals(k)) {
                backspace();
            } else {
                digit(k.charAt(0));
            }
            return true;
        }
        if (noCall && page == Page.THREAD && inputBox != null && inputBox.isFocused()
                && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            sendThread();
            return true;
        }
        if (noCall && page == Page.NEWMSG && numberBox != null && numberBox.isFocused()
                && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            writeToNumber();
            return true;
        }
        if (noCall && page == Page.APP && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
                || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) && submitAppField()) {
            return true;
        }
        if (noCall && page == Page.PHOTOS && threadPhoto == null && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT
                || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT)) {
            stepPhoto(key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (noCall && page == Page.DIAL && k != null && !PhoneKeys.ENTER.equals(k)) {
            if (!PhoneKeys.BACK.equals(k)) {
                dialDigit(k.charAt(0));
            } else if (dialed.length() > 0) {
                dialed.setLength(dialed.length() - 1);
            }
            return true;
        }
        boolean taken = super.keyPressed(key, scan, modifiers);
        if (appDirty && page == Page.APP) {
            flushApp();
        }
        return taken;
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (PhoneWebScreen.voiceKey(minecraft, key, scan)) {
            return false;
        }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (page == Page.APP && shownCall == PhoneFallbackCall.Mode.NONE && appLayout != null) {
            // Un champ à plusieurs lignes sous la souris défile d'abord.
            if (super.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
            int next = Math.max(0, Math.min(appLayout.maxScroll(),
                    appScroll - (int) Math.signum(delta) * appLayout.rowStep()));
            if (next != appScroll) {
                appScroll = next;
                rebuild();
            }
            return true;
        }
        if (page == Page.SIM && simLayout != null && simLayout.maxScroll() > 0) {
            int next = Math.max(0, Math.min(simLayout.maxScroll(),
                    simScroll - (int) Math.signum(delta) * simLayout.rowStep()));
            if (next != simScroll) {
                simScroll = next;
                rebuild();
            }
            return true;
        }
        if (page == Page.MESSAGES && msgLayout != null && msgLayout.maxScroll() > 0) {
            int next = Math.max(0, Math.min(msgLayout.maxScroll(),
                    msgListScroll - (int) Math.signum(delta) * msgLayout.rowStep()));
            if (next != msgListScroll) {
                msgListScroll = next;
                rebuild();
            }
            return true;
        }
        if (page == Page.NEWMSG && newLayout != null && newLayout.maxScroll() > 0) {
            int next = Math.max(0, Math.min(newLayout.maxScroll(),
                    newScroll - (int) Math.signum(delta) * newLayout.rowStep()));
            if (next != newScroll) {
                newScroll = next;
                rebuild();
            }
            return true;
        }
        if (page == Page.THREAD && threadLayout != null) {
            int content = PhoneFallbackMessages.contentHeight(bubbles, font.lineHeight);
            threadScroll = PhoneFallbackMessages.clampScroll(
                    threadScroll + (int) Math.signum(delta) * font.lineHeight * 3, content,
                    threadLayout.bubbles().height());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        dropStaleFocus();
        boolean noCall = shownCall == PhoneFallbackCall.Mode.NONE;
        if (noCall && (page == Page.CODE || page == Page.DIAL) && c >= '0' && c <= '9') {
            return true; // déjà compté par keyPressed
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        entry.setLength(0);
        setupFirst = null;
        closePhotoTexture();
        dropAppPictures();
        if (!toAntenna && !toCamera) {
            apps.values().forEach(PhoneFallbackApp::leave);
        }
        if (!byServer && !toAntenna && !toCamera) {
            PhoneClient.sendClose(state.session());
        }
    }

    // --- Dessin ----------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int[] colors = wallpaperColors(wallpaper());
        g.fillGradient(frame.x(), frame.y(), frame.x() + frame.width(), frame.y() + frame.height(), colors[0],
                colors[1]);
        // Le cadre par-dessus le fond : ses coins arrondis (verre transparent) arrondissent le fond.
        PhoneWebScreen.drawBezel(g, frame);
        drawStatus(g);
        if (shownCall != PhoneFallbackCall.Mode.NONE) {
            drawCall(g);
        } else {
            switch (page) {
                case CODE -> drawCode(g);
                case HOME -> drawHome(g);
                case SETTINGS -> drawSettings(g);
                case SIM -> drawSim(g);
                case DIAL -> drawDial(g);
                case MESSAGES -> drawMessages(g);
                case THREAD -> drawThread(g);
                case NEWMSG -> drawNewMessage(g);
                case PHOTOS -> drawPhotos(g);
                case APP -> drawApp(g);
                case SOS -> drawCentered(g, callText("sos"), inner.x() + inner.width() / 2,
                        PhoneFallbackLayout.sos(inner, font.lineHeight).titleY(), WHITE);
            }
        }
        super.render(g, mouseX, mouseY, partialTick);
        drawAppArt(g);
    }

    /** L'écran d'appel : le titre, puis la ligne d'état (position d'une urgence, durée, message de fin). */
    private void drawCall(GuiGraphics g) {
        PhoneFallbackLayout.CallScreen layout = PhoneFallbackLayout.callScreen(inner, font.lineHeight);
        long now = Util.getMillis();
        int cx = inner.x() + inner.width() / 2;
        String title = text(calls.title(now)).getString();
        PhoneFallbackLayout.StatusLine t = PhoneFallbackLayout.statusLine("", title, inner.width(), font::width);
        drawScaled(g, t, cx - Math.round(font.width(t.text()) * t.scale()) / 2, layout.titleY(), WHITE);
        long serverNow = state.serverMillis() + (now - receivedAt);
        Component sub = text(calls.sub(now, serverNow));
        if (!sub.getString().isEmpty()) {
            drawWrapped(g, sub, cx, layout.subY(), shownCall == PhoneFallbackCall.Mode.ENDED ? RED : SOFT);
        }
        drawFaceTime(g, layout);
    }

    /**
     * Lot T4, tâche 9 : FaceTime dans le repli, le même cadre que la page : le personnage de l'autre bout dessiné par
     * le jeu (ou « caméra coupée » en texte), et sa vignette. Seulement pour un appel décroché porté par ce téléphone.
     */
    private void drawFaceTime(GuiGraphics g, PhoneFallbackLayout.CallScreen layout) {
        dev.oneforallsurvival.phone.call.PhoneCallStatePacket live = calls.live();
        Rect view = layout.view();
        if (live == null || view == null || shownCall != PhoneFallbackCall.Mode.LIVE
                || live.phase() != dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE
                || !(live.cameraMine() || live.cameraTheirs())) {
            return;
        }
        if (live.cameraTheirs()) {
            dev.oneforallsurvival.phone.client.facetime.FaceTimeRenderer.drawOther(g, view,
                    dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view());
        } else {
            g.fill(view.x(), view.y(), view.x() + view.width(), view.y() + view.height(), 0xFF10141C);
            String who = !live.name().isEmpty() ? live.name()
                    : dev.oneforallsurvival.phone.net.SimNumbers.format(live.number());
            drawWrapped(g, Component.translatable(PhoneFallbackCall.KEY + "camera_off", who),
                    view.x() + view.width() / 2, view.y() + view.height() / 2 - font.lineHeight / 2, SOFT);
        }
        if (live.cameraMine()) {
            dev.oneforallsurvival.phone.client.facetime.FaceTimeRenderer.drawSelf(g,
                    dev.oneforallsurvival.phone.client.facetime.FaceTimeLayout.selfRect(view));
        }
    }

    /** L'appli « Téléphone » : le numéro composé (par paires, comme la page) et le message d'un appel refusé. */
    private void drawDial(GuiGraphics g) {
        PhoneFallbackLayout.Dial layout = PhoneFallbackLayout.dial(inner, font.lineHeight);
        int cx = inner.x() + inner.width() / 2;
        String shown = dialed.length() == 0 ? "" : PhoneFallbackCall.pairs(dialed.toString());
        if (!shown.isEmpty()) {
            PhoneFallbackLayout.StatusLine l = PhoneFallbackLayout.statusLine("", shown, inner.width(), font::width);
            drawScaled(g, l, cx - Math.round(font.width(l.text()) * l.scale()) / 2, layout.numberY(), WHITE);
        }
        if (!message.getString().isEmpty()) {
            PhoneFallbackLayout.StatusLine l = PhoneFallbackLayout.statusLine("", message.getString(), inner.width(),
                    font::width);
            drawScaled(g, l, cx - Math.round(font.width(l.text()) * l.scale()) / 2, layout.messageY(),
                    messageAlert ? RED : WHITE);
        }
    }

    // --- Messages : dessin -------------------------------------------------------------------------------------------

    /** Une ligne de mot (issue d'un envoi, « X écrit… ») centrée, rétrécie au plancher puis coupée, jamais plus large. */
    private void drawNote(GuiGraphics g, String text, int y, int color) {
        if (text.isEmpty()) {
            return;
        }
        PhoneFallbackLayout.StatusLine l = PhoneFallbackLayout.statusLine("", text, inner.width(), font::width);
        int cx = inner.x() + inner.width() / 2;
        drawScaled(g, l, cx - Math.round(font.width(l.text()) * l.scale()) / 2, y, color);
    }

    private void drawMessages(GuiGraphics g) {
        boolean note = Util.getMillis() < msgNoteUntil && !msgNote.getString().isEmpty();
        if (note) {
            drawNote(g, msgNote.getString(), inner.y(), msgNoteAlert ? RED : WHITE);
        } else if (sharePhoto != null) {
            drawNote(g, Component.translatable(KEY + "messages.share_hint").getString(), inner.y(), WHITE);
        }
        if (chats.isEmpty() && msgLayout != null) {
            drawCentered(g, Component.translatable(KEY + "messages.none"), inner.x() + inner.width() / 2,
                    msgLayout.list().y() + 4, SOFT);
        }
        if (msgLayout != null && msgLayout.track() != null && msgLayout.thumb() != null) {
            Rect t = msgLayout.track();
            Rect c = msgLayout.thumb();
            g.fill(t.x(), t.y(), t.x() + t.width(), t.y() + t.height(), dev.oneforallsurvival.bench.client.BenchTheme.WELL);
            g.fill(c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), dev.oneforallsurvival.bench.client.BenchTheme.BRASS);
        }
    }

    private void drawNewMessage(GuiGraphics g) {
        PhoneFallbackLayout.NewMessage layout = newLayout != null ? newLayout
                : PhoneFallbackLayout.newMessage(inner, font.lineHeight);
        drawNote(g, Component.translatable(KEY + "messages.title_new").getString(), layout.titleY(), WHITE);
        if (Util.getMillis() < msgNoteUntil) {
            drawNote(g, msgNote.getString(), layout.noteY(), msgNoteAlert ? RED : WHITE);
        }
        if (layout.track() != null && layout.thumb() != null) {
            Rect t = layout.track();
            Rect c = layout.thumb();
            g.fill(t.x(), t.y(), t.x() + t.width(), t.y() + t.height(), dev.oneforallsurvival.bench.client.BenchTheme.WELL);
            g.fill(c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), dev.oneforallsurvival.bench.client.BenchTheme.BRASS);
        }
    }

    /** Un fil : le titre, les bulles (sortantes à droite en bleu, entrantes à gauche en gris, non distribuées en rouge). */
    private void drawThread(GuiGraphics g) {
        PhoneFallbackLayout.ThreadScreen layout = threadLayout;
        if (layout == null) {
            return;
        }
        drawNote(g, PhoneFallbackMessages.title(threadName, threadNumber), layout.titleY(), WHITE);
        Rect area = layout.bubbles();
        int lh = font.lineHeight;
        int content = PhoneFallbackMessages.contentHeight(bubbles, lh);
        int bottom = area.y() + area.height();
        int y = bottom + threadScroll;
        photoHits.clear();
        g.enableScissor(area.x(), area.y(), area.x() + area.width(), bottom);
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            PhoneFallbackMessages.Bubble b = bubbles.get(i);
            int h = b.height(lh);
            y -= h;
            if (y + h > area.y() && y < bottom) {
                Rect box = drawBubble(g, b, area, y, h);
                if (b.openable()) {
                    int top = Math.max(box.y(), area.y());
                    int low = Math.min(box.y() + box.height(), bottom);
                    if (low > top) {
                        photoHits.add(new PhotoHit(new Rect(box.x(), top, box.width(), low - top), b));
                    }
                }
            }
            y -= PhoneFallbackMessages.BUBBLE_GAP;
        }
        g.disableScissor();
        if (content > area.height()) {
            int track = area.height();
            int thumbH = Math.max(6, track * track / content);
            int range = content - area.height();
            int thumbY = area.y() + (int) ((long) (track - thumbH) * (range - threadScroll) / range);
            int tx = inner.x() + inner.width() + PhoneFallbackLayout.SIM_SCROLL_GAP;
            g.fill(tx, area.y(), tx + PhoneFallbackLayout.SIM_SCROLL_W, bottom,
                    dev.oneforallsurvival.bench.client.BenchTheme.WELL);
            g.fill(tx, thumbY, tx + PhoneFallbackLayout.SIM_SCROLL_W, thumbY + thumbH,
                    dev.oneforallsurvival.bench.client.BenchTheme.BRASS);
        }
        long now = Util.getMillis();
        if (now < typingUntil) {
            drawNote(g, Component.translatable(KEY + "messages.typing", typingName).getString(), layout.noteY(), SOFT);
        } else if (now < msgNoteUntil) {
            drawNote(g, msgNote.getString(), layout.noteY(), msgNoteAlert ? RED : WHITE);
        }
    }

    private Rect drawBubble(GuiGraphics g, PhoneFallbackMessages.Bubble b, Rect area, int y, int h) {
        int widest = 0;
        for (String line : b.lines()) {
            widest = Math.max(widest, font.width(line));
        }
        if (b.undelivered()) {
            widest = Math.max(widest, font.width(Component.translatable(KEY + "messages.undelivered")));
        }
        int w = widest + 4;
        int x = b.out() ? area.x() + area.width() - w : area.x();
        int fill = b.undelivered() ? 0xFF7A2E2E : b.out() ? 0xFF2F6FDE : 0xFF4A4D54;
        g.fill(x, y, x + w, y + h, fill);
        if (b.undelivered()) {
            g.renderOutline(x, y, w, h, RED);
        }
        int ty = y + PhoneFallbackMessages.BUBBLE_PAD;
        int first = b.photo() != null ? 0xFFBFE0FF : WHITE; // « [Photo] » se lit comme un lien
        boolean head = b.photo() != null;
        for (String line : b.lines()) {
            g.drawString(font, line, x + 2, ty, head ? first : WHITE, false);
            head = false;
            ty += font.lineHeight;
        }
        if (b.undelivered()) {
            g.drawString(font, Component.translatable(KEY + "messages.undelivered"), x + 2, ty, 0xFFFFB4B4, false);
        }
        return new Rect(x, y, w, h);
    }

    private void drawStatus(GuiGraphics g) {
        int y = frame.y() + Math.max(3, Math.round(frame.width() * 0.06f)) - 1;
        int left = inner.x();
        int right = inner.x() + inner.width();
        String battery = state.battery() + "%";
        boolean airplane = state.lock() == Lock.UNLOCKED && state.airplane();
        Component status = airplane
                ? Component.literal("\u2708 " + battery)
                : Component.literal(battery);
        int statusX = right - font.width(status);
        g.drawString(font, status, statusX, y, state.battery() <= 20 ? RED : WHITE, true);
        // À gauche, l'heure et l'opérateur (ou l'état de la carte) ; verrouillé, l'opérateur seul ; puis les barres.
        // Jamais sous le plancher : l'heure cède d'abord sa place, puis des barres toutes vides ; un nom d'opérateur
        // trop long est enfin coupé par « … » (PhoneFallbackLayout.status).
        int room = PhoneFallbackLayout.statusRoom(inner.width(), font.width(status));
        boolean bars = barsShown();
        PhoneFallbackLayout.Status lead = PhoneFallbackLayout.status(
                state.lock() == Lock.UNLOCKED ? clock() + "  " : "", carrier(),
                bars ? PhoneFallbackLayout.BARS_WIDTH : 0, bars && net().bars() == 0, room, font::width);
        if (lead.bars()) {
            int filled = net().bars();
            int base = y + font.lineHeight - 2;
            for (int i = 0; i < 4; i++) {
                int bx = statusX - 3 - (4 - i) * 3;
                int h = 2 + 2 * i;
                g.fill(bx, base - h, bx + 2, base, i < filled ? WHITE : 0x55FFFFFF);
            }
        }
        drawScaled(g, lead.line(), left, y, state.lock() == Lock.UNLOCKED ? WHITE : SOFT);
    }

    private void drawCode(GuiGraphics g) {
        int cx = inner.x() + inner.width() / 2;
        PhoneFallbackLayout.CodeText text = PhoneFallbackLayout.codeText(inner, font.lineHeight,
                lockedOut() ? PhoneFallbackLayout.LOCKOUT_LINES : 1);
        int y = text.titleY();
        Component title = Component.translatable(KEY + (state.lock() == Lock.SETUP
                ? (setupFirst == null ? "choose" : "confirm")
                : "enter"));
        drawCentered(g, title, cx, y, WHITE);
        y = text.dotsY();
        int dot = text.dot();
        int step = dot * 3;
        int x0 = cx - (step * (PhoneCode.LENGTH - 1) + dot) / 2;
        for (int i = 0; i < PhoneCode.LENGTH; i++) {
            int x = x0 + i * step;
            if (i < entry.length()) {
                g.fill(x, y, x + dot, y + dot, WHITE);
            } else {
                g.renderOutline(x, y, dot, dot, WHITE);
            }
        }
        y = text.messageY();
        if (lockedOut()) {
            // Une urgence refusée pendant le blocage (avion, pas de réseau…) prend la ligne « bloqué » : le décompte
            // dessous dit encore le blocage.
            boolean refusal = messageFromCall && !message.getString().isEmpty();
            drawCentered(g, refusal ? message : Component.translatable(KEY + "locked_out"), cx, y, RED);
            y += text.lineStep();
            PhoneWaitText.Wait wait = PhoneWaitText.of((lockoutEnd - Util.getMillis() + 999) / 1000);
            String duration = Component.translatable(wait.form().key(), wait.arguments()).getString();
            String sentence = Component.translatable(KEY + "retry_in", duration).getString();
            drawLines(g, PhoneFallbackLayout.retryLines(sentence, duration, inner.width(), font::width), cx, y, WHITE);
        } else if (!message.getString().isEmpty()) {
            drawCentered(g, message, cx, y, messageAlert ? RED : WHITE);
        }
    }

    private void drawHome(GuiGraphics g) {
        int cx = inner.x() + inner.width() / 2;
        int y = inner.y() + 10;
        g.pose().pushPose();
        float big = Math.max(1f, Math.min(3f, inner.width() / 45f));
        g.pose().translate(cx, y, 0);
        g.pose().scale(big, big, 1f);
        String time = clock();
        g.drawString(font, time, -font.width(time) / 2, 0, WHITE, true);
        g.pose().popPose();
        y += Math.round(font.lineHeight * big) + 6;
        if (!state.ownerName().isEmpty()) {
            drawCentered(g, Component.translatable(KEY + "owner", state.ownerName()), cx, y, SOFT);
            y += font.lineHeight + 4;
        }
        if (!message.getString().isEmpty()) {
            drawWrapped(g, message, cx, y, messageAlert ? RED : WHITE);
        }
    }

    private void drawSettings(GuiGraphics g) {
        int cx = inner.x() + inner.width() / 2;
        int y = inner.y();
        Component owner = state.ownerName().isEmpty()
                ? Component.translatable(KEY + "settings")
                : Component.translatable(KEY + "owner", state.ownerName());
        drawCentered(g, owner, cx, y, SOFT);
        y += font.lineHeight + 1;
        if (!message.getString().isEmpty()) {
            drawCentered(g, message, cx, y, messageAlert ? RED : WHITE);
        }
        // Le libellé de chaque champ de code, au-dessus de lui : il reste lisible une fois le champ rempli.
        if (settingsLayout != null) {
            for (String name : PhoneFallbackLayout.LABELLED) {
                Integer top = settingsLayout.labelTops().get(name);
                if (top != null) {
                    drawLeft(g, Component.translatable(KEY + name + "_code"), inner.x() + 1, top, SOFT);
                }
            }
        }
    }

    /**
     * La feuille « Carte SIM » : au-dessus de « Retirer », le numéro (ou l'état de la carte), le titulaire (ou « SIM
     * sans nom ») et l'opérateur ou l'état de la ligne, puis le message du dernier geste, sur deux lignes au plus, ou
     * l'abonnement ({@link PhonePlanText}, avertissements en rouge), en entier.
     */
    private void drawSim(GuiGraphics g) {
        PhoneNetView n = net();
        int cx = inner.x() + inner.width() / 2;
        int y = inner.y();
        // L'état vient de la vue, jamais d'un numéro vide : une ligne seulement pour une carte active ou suspendue.
        boolean line = PhoneStatusText.card(n.sim()) == PhoneStatusText.Shown.NUMBER;
        drawCentered(g, simShort(), cx, y, WHITE);
        y += font.lineHeight + 1;
        if (line) {
            String holder = n.holder().isEmpty()
                    ? Component.translatable("tooltip.oneforallsurvival.sim_card.anonymous").getString()
                    : n.holder();
            String lineState = n.sim() == PhoneSims.Validity.SUSPENDED
                    ? Component.translatable(PhoneStatusText.Shown.SUSPENDED.key()).getString()
                    : n.operator();
            PhoneFallbackLayout.StatusLine second = PhoneFallbackLayout.statusLine(holder + " · ", lineState,
                    inner.width(), font::width);
            int w = Math.round(font.width(second.text()) * second.scale());
            drawScaled(g, second, cx - w / 2, y, SOFT);
        }
        y += font.lineHeight + 1;
        // Le message du dernier geste, à la ligne sur deux lignes au plus ; sans message, l'abonnement en entier.
        if (!message.getString().isEmpty()) {
            drawWrapped(g, message, cx, y, messageAlert ? RED : WHITE);
        } else {
            List<PhonePlanText.Line> plan = PhonePlanText.lines(n.plan(), CoinMath::format);
            List<PhoneFallbackLayout.Wrapped> wrapped = planLines(plan);
            for (int i = 0; i < plan.size(); i++) {
                drawLines(g, wrapped.get(i), cx, y, plan.get(i).warn() ? RED : SOFT);
                y += PhoneFallbackLayout.height(List.of(wrapped.get(i)), font.lineHeight);
            }
        }
        // La liste défile : une barre fine et son curseur, comme dans le panneau de l'opérateur (revue de la tâche 12, I2).
        if (simLayout != null && simLayout.track() != null && simLayout.thumb() != null) {
            Rect t = simLayout.track();
            Rect c = simLayout.thumb();
            g.fill(t.x(), t.y(), t.x() + t.width(), t.y() + t.height(), dev.oneforallsurvival.bench.client.BenchTheme.WELL);
            g.fill(c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), dev.oneforallsurvival.bench.client.BenchTheme.BRASS);
        }
    }

    /**
     * Un message centré, passé à la ligne entre les mots sur {@value PhoneFallbackLayout#MAX_TEXT_LINES} lignes au plus
     * ({@link PhoneFallbackLayout#wrap}) : à l'échelle 1, sinon au plancher, jamais plus petit.
     */
    private void drawWrapped(GuiGraphics g, Component text, int cx, int y, int color) {
        drawLines(g, PhoneFallbackLayout.wrap(text.getString(), inner.width(), font::width,
                PhoneFallbackLayout.MAX_TEXT_LINES), cx, y, color);
    }

    /** Les lignes d'un texte déjà passé à la ligne, centrées, à leur échelle, depuis {@code y}. */
    private void drawLines(GuiGraphics g, PhoneFallbackLayout.Wrapped w, int cx, int y, int color) {
        float s = w.scale();
        for (String line : w.lines()) {
            g.pose().pushPose();
            g.pose().translate(cx - font.width(line) * s / 2f, y, 0);
            g.pose().scale(s, s, 1f);
            g.drawString(font, line, 0, 0, color, true);
            g.pose().popPose();
            y += Math.round((font.lineHeight + 1) * s);
        }
    }

    /** Une ligne mise en page par {@link PhoneFallbackLayout#statusLine}, à son échelle, depuis {@code x}. */
    private void drawScaled(GuiGraphics g, PhoneFallbackLayout.StatusLine line, int x, int y, int color) {
        float s = line.scale();
        g.pose().pushPose();
        g.pose().translate(x, y + (1f - s) * font.lineHeight / 2f, 0);
        g.pose().scale(s, s, 1f);
        g.drawString(font, line.text(), 0, 0, color, true);
        g.pose().popPose();
    }

    /** Un texte aligné à gauche, rétréci s'il dépasse la largeur de l'écran. */
    private void drawLeft(GuiGraphics g, Component text, int x, int y, int color) {
        float s = PhoneFallbackLayout.fit(font.width(text), inner.width() - 2, 1f);
        g.pose().pushPose();
        g.pose().translate(x, y + (1f - s) * font.lineHeight / 2f, 0);
        g.pose().scale(s, s, 1f);
        g.drawString(font, text, 0, 0, color, true);
        g.pose().popPose();
    }

    /** Un texte centré, rétréci s'il dépasse la largeur de l'écran. */
    private void drawCentered(GuiGraphics g, Component text, int cx, int y, int color) {
        int w = font.width(text);
        int max = inner.width();
        if (w <= max) {
            g.drawString(font, text, cx - w / 2, y, color, true);
            return;
        }
        float s = max / (float) w;
        g.pose().pushPose();
        g.pose().translate(cx - max / 2f, y, 0);
        g.pose().scale(s, s, 1f);
        g.drawString(font, text, 0, 0, color, true);
        g.pose().popPose();
    }

    private String clock() {
        long millis = state.serverMillis() + state.zoneOffsetSeconds() * 1000L + (Util.getMillis() - receivedAt);
        ZonedDateTime t = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC);
        return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    }

    /** Le fond montré : au choix du code, celui que le joueur est en train de choisir ; sinon celui du serveur. */
    private String wallpaper() {
        return state.lock() == Lock.SETUP ? setupWallpaper : shownWallpaper(state.wallpaper());
    }

    private static String shownWallpaper(String id) {
        return PhoneWallpapers.isValid(id) ? id : PhoneWallpapers.DEFAULT;
    }

    static String nextWallpaper(String current) {
        List<String> ids = PhoneWallpapers.IDS;
        int i = ids.indexOf(current);
        return ids.get((i + 1) % ids.size());
    }

    /** Haut et bas du dégradé de chaque fond (couleurs proches des fonds de la page). */
    private static int[] wallpaperColors(String id) {
        return switch (id) {
            case "lagon" -> new int[] {0xFF2BB8C4, 0xFF0B3F6E};
            case "jungle" -> new int[] {0xFF4C9A3E, 0xFF0E3522};
            case "nuit" -> new int[] {0xFF1D2648, 0xFF04060E};
            default -> new int[] {0xFFF2A26E, 0xFF5E4596};
        };
    }

    /**
     * Un bouton dont le texte, trop large, est rétréci pour tenir (au lieu du défilement de Minecraft), jamais sous le
     * plancher {@link PhoneFallbackLayout#MIN_TEXT_SCALE} : au-delà, coupé par « … ».
     * {@code spoken} remplace le texte lu par le narrateur (la flèche d'Effacer se lit « Effacer »).
     */
    private static final class FitButton extends Button {

        /** Dessiné comme un bouton inactif (grisé) tout en restant touchable. */
        boolean dimmed;
        /** Un interrupteur en service (Silence, Haut-parleur) : entouré d'un trait clair. */
        boolean lit;

        FitButton(Rect r, Component text, OnPress onPress, @Nullable Component spoken) {
            super(r.x(), r.y(), r.width(), r.height(), text, onPress,
                    spoken == null ? DEFAULT_NARRATION : narration -> Component.translatable("gui.narrate.button", spoken));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (!dimmed) {
                super.renderWidget(g, mouseX, mouseY, partialTick);
                if (lit) {
                    g.renderOutline(getX(), getY(), getWidth(), getHeight(), WHITE);
                }
                return;
            }
            // L'apparence d'un bouton inactif (fond et texte gris du jeu), le temps du dessin seulement.
            boolean was = active;
            active = false;
            super.renderWidget(g, mouseX, mouseY, partialTick);
            active = was;
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            int room = PhoneFallbackLayout.textRoom(getWidth());
            if (font.width(getMessage()) <= room) {
                super.renderString(g, font, color);
                return;
            }
            // Rétréci jusqu'au plancher (0,75), puis coupé par « … » : jamais illisible.
            PhoneFallbackLayout.StatusLine l = PhoneFallbackLayout.button(getMessage().getString(), getWidth(),
                    font::width);
            // Coupé au rendu (« ▾ Demander une car… ») : la bulle donne le texte entier, s'il n'en a pas déjà une
            // (relecture de la tâche 12).
            if (l.cut() && getTooltip() == null) {
                setTooltip(Tooltip.create(getMessage()));
            }
            float s = l.scale();
            int w = font.width(l.text());
            g.pose().pushPose();
            g.pose().translate(getX() + getWidth() / 2f, getY() + (getHeight() - font.lineHeight * s) / 2f + s, 0);
            g.pose().scale(s, s, 1f);
            g.drawString(font, l.text(), -w / 2, 0, color, true);
            g.pose().popPose();
        }
    }

    /**
     * Un champ de code : le narrateur n'en lit que le libellé, jamais les chiffres saisis. Retours d'essai du 27/11 : ses
     * chiffres viennent de la touche ({@link PhoneKeys#key}), pas du caractère, comme le clavier de l'écran.
     */
    private static final class CodeBox extends EditBox {

        CodeBox(Font font, int x, int y, int w, int h, Component label) {
            super(font, x, y, w, h, label);
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            String k = PhoneKeys.key(key, modifiers);
            if (canConsumeInput() && k != null && k.length() == 1) {
                insertText(k);
                return true;
            }
            return super.keyPressed(key, scan, modifiers);
        }

        @Override
        public boolean charTyped(char c, int modifiers) {
            if (canConsumeInput() && c >= '0' && c <= '9') {
                return true; // déjà compté par keyPressed
            }
            return super.charTyped(c, modifiers);
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return getMessage().copy();
        }
    }
}
