package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.GOLD;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.WHITE;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.row;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Art;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Écho au repli (lot T5, tâche 13), comme la page : trois fils (« Pour toi », « Mentions », « Moi »), « j’aime »,
 * suppression confirmée des siennes, pages précédentes, rédaction avec une photo de la galerie (et « comme Mairie » pour
 * qui en a le droit), vignettes et photo en entier. Le serveur fait foi : rien n'est compté ni jugé ici. Les
 * identifiants ne paraissent ni dans un libellé ni au nom d'un bouton. Fil principal du client seulement.
 */
public final class PhoneFallbackEcho extends PhoneFallbackApp {

    /** Publications gardées à l'écran, comme la page. */
    static final int MAX_POSTS = 200;
    /** Après une publication avec photo : combien de fois le fil se redemande tant que la vignette n'est pas faite. */
    static final int THUMB_TRIES = 3;
    private static final long THUMB_WAIT_MS = 1500L;
    /** Une vignette : hauteur sur largeur. */
    static final float THUMB_ASPECT = 0.5625f;
    private static final Set<String> OWN = Set.of("empty", "too_long", "too_fast", "suspended", "no_network",
            "not_in_gallery", "not_official", "official_limit", "no_such_post", "refused", "no_session", "locked",
            "no_battery");

    /** Ce que l'écran sait des photos : la galerie, et ce qui est reçu ou refusé. */
    interface Pictures {

        List<PhotoRef> gallery();

        boolean galleryLoaded();

        void askGallery();

        boolean hasThumb(UUID photo);

        boolean thumbMissing(UUID photo);

        boolean hasImage(UUID photo);

        boolean missing(UUID photo);

        boolean removed(UUID photo);

        /** Ce qui était introuvable mérite un nouvel essai. */
        void retry(UUID photo);
    }

    /** Un dessin d'Écho : la photo à montrer, vignette ou entière ; ou, tant qu'on ne l'a pas, le mot à sa place. */
    record Shot(UUID photo, boolean thumb, @Nullable Component note) {}

    private final Consumer<PhoneEchoActionPacket> send;
    private final Pictures pictures;
    private final IntSupplier maxText;

    private EchoService.Feed feed = EchoService.Feed.ALL;
    private final List<PhoneEchoStatePacket.Post> posts = new ArrayList<>();
    private boolean loaded;
    private boolean more;
    private boolean off;
    private boolean silent;
    private boolean mayOfficial;
    private int unread = -1;
    private boolean composing;
    private boolean picking;
    private int picked;
    private String draft = "";
    @Nullable private UUID attached;
    private boolean official;
    private boolean sending;
    /** Les redemandes qui restent pour la vignette de la publication qu'on vient de faire. */
    private int thumbTries;
    private final Map<UUID, Long> asked = new HashMap<>();
    /** La publication dont la photo est ouverte en entier. */
    @Nullable private UUID viewing;
    @Nullable private UUID viewedPhoto;
    private boolean viewedGone;

    PhoneFallbackEcho(Host host, Consumer<PhoneEchoActionPacket> send, Pictures pictures, IntSupplier maxText) {
        super(host);
        this.send = send;
        this.pictures = pictures;
        this.maxText = maxText;
    }

    // --- Ouverture ----------------------------------------------------------------------------------------------

    @Override
    void enter() {
        host.top();
        askPage(null);
    }

    @Override
    void leave() {
        super.leave();
        composing = false;
        picking = false;
        sending = false;
        thumbTries = 0;
        asked.clear();
        closeViewer();
    }

    @Override
    void reach() {
        askPage(null);
    }

    private void askPage(@Nullable UUID before) {
        silent = false;
        send.accept(PhoneEchoActionPacket.page(host.session(), feed, before));
        expect("page", WAIT_MS, () -> silent = true);
    }

    private void showFeed(EchoService.Feed next) {
        if (feed != next) {
            feed = next;
            posts.clear();
            loaded = false;
            more = false;
        }
        host.top();
        askPage(null);
    }

    /** « Publier sur Écho » depuis Photos : la rédaction, la photo jointe. */
    void publish(UUID photo) {
        composing = true;
        picking = false;
        attached = photo;
        pictures.retry(photo);
        host.top();
    }

    // --- Réponses du serveur ------------------------------------------------------------------------------------

    void accept(PhoneEchoStatePacket.Body body) {
        if (body instanceof PhoneEchoStatePacket.Page p) {
            page(p);
        } else if (body instanceof PhoneEchoStatePacket.Outcome o) {
            outcome(o);
        } else if (body instanceof PhoneEchoStatePacket.Badge b) {
            unread = b.unread();
            if (feed == EchoService.Feed.MENTIONS && unread > 0 && viewing == null && !composing) {
                askPage(null); // la mention arrive sous les yeux : montrée, donc vue
            }
        } else if (body instanceof PhoneEchoStatePacket.Removed r) {
            drop(r.post());
        } else if (body instanceof PhoneEchoStatePacket.PhotoRemoved r) {
            int i = indexOf(r.post());
            if (i >= 0) {
                PhoneEchoStatePacket.Post p = posts.get(i);
                posts.set(i, new PhoneEchoStatePacket.Post(p.id(), p.name(), p.verified(), p.text(), null, false,
                        p.atMinute(), p.likes(), p.likedByMe(), p.mine()));
            }
            if (r.post().equals(viewing)) {
                viewedGone = true;
            }
        }
        host.changed();
    }

    private void page(PhoneEchoStatePacket.Page p) {
        mayOfficial = p.mayOfficial();
        unread = p.unread();
        if (p.feed() != feed) {
            return; // la réponse d'un onglet quitté
        }
        done("page");
        silent = false;
        loaded = true;
        if (p.issue() != PhoneEchoStatePacket.Issue.OK) {
            off = p.issue() == PhoneEchoStatePacket.Issue.NO_NETWORK;
            if (!off) {
                toast(refused(p.issue()));
            }
            return;
        }
        off = false;
        for (PhoneEchoStatePacket.Post post : p.posts()) {
            if (post.photo() != null) {
                pictures.retry(post.photo());
            }
        }
        if (p.before() != null) {
            for (PhoneEchoStatePacket.Post post : p.posts()) {
                if (indexOf(post.id()) < 0 && posts.size() < MAX_POSTS) {
                    posts.add(post);
                }
            }
        } else {
            posts.clear();
            posts.addAll(p.posts());
        }
        more = p.posts().size() >= EchoService.PAGE_MAX && posts.size() < MAX_POSTS;
        if (viewing != null && indexOf(viewing) < 0) {
            closeViewer();
        }
        awaitThumb(p.before() != null);
    }

    /**
     * Le serveur répond à une publication avant d'avoir fait sa vignette : tant que la mienne la plus récente avec photo
     * n'en a pas, le fil se redemande, {@value #THUMB_TRIES} fois au plus. Lire plus ancien y met fin.
     */
    private void awaitThumb(boolean older) {
        if (thumbTries <= 0) {
            return;
        }
        if (older || posts.stream().filter(p -> p.mine() && p.photo() != null).findFirst().map(p -> p.thumb())
                .orElse(true)) {
            thumbTries = 0;
            done("thumb");
            return;
        }
        expect("thumb", THUMB_WAIT_MS, () -> {
            thumbTries--;
            askPage(null);
        });
    }

    private void outcome(PhoneEchoStatePacket.Outcome o) {
        PhoneEchoStatePacket.Issue issue = o.issue();
        if (issue == PhoneEchoStatePacket.Issue.NO_NETWORK) {
            off = true;
        }
        UUID target = o.post();
        switch (o.action()) {
            case POST -> {
                if (!sending) {
                    return;
                }
                sending = false;
                done("post");
                if (issue == PhoneEchoStatePacket.Issue.OK) {
                    thumbTries = attached == null ? 0 : THUMB_TRIES;
                    clearDraft();
                    composing = false;
                    picking = false;
                    toast(tr("echo.posted"));
                    host.top();
                    askPage(null);
                } else {
                    // Le brouillon reste : rien n'est perdu, on peut réessayer.
                    alert(tr("echo.refused_title"), refused(issue));
                }
            }
            case LIKE, UNLIKE -> {
                if (target != null) {
                    asked.remove(target);
                    int i = indexOf(target);
                    if (i >= 0 && !o.view().isEmpty() && o.view().get(0).id().equals(target)) {
                        posts.set(i, o.view().get(0));
                    } else if (issue == PhoneEchoStatePacket.Issue.NO_SUCH_POST) {
                        drop(target);
                    }
                }
                if (issue != PhoneEchoStatePacket.Issue.OK && issue != PhoneEchoStatePacket.Issue.UNCHANGED) {
                    toast(refused(issue));
                }
            }
            case DELETE -> {
                if ((issue == PhoneEchoStatePacket.Issue.OK || issue == PhoneEchoStatePacket.Issue.NO_SUCH_POST)
                        && target != null) {
                    drop(target);
                    toast(issue == PhoneEchoStatePacket.Issue.OK ? tr("echo.deleted") : refused(issue));
                } else {
                    toast(refused(issue));
                }
            }
            default -> {
            }
        }
    }

    private static Component refused(PhoneEchoStatePacket.Issue issue) {
        Component said = refusal("echo", OWN, issue);
        return OWN.contains(issue.name().toLowerCase(Locale.ROOT)) ? said : tr("echo.refused");
    }

    private int indexOf(UUID post) {
        for (int i = 0; i < posts.size(); i++) {
            if (posts.get(i).id().equals(post)) {
                return i;
            }
        }
        return -1;
    }

    private void drop(UUID post) {
        int i = indexOf(post);
        if (i >= 0) {
            posts.remove(i);
        }
        if (post.equals(viewing)) {
            closeViewer();
            toast(refused(PhoneEchoStatePacket.Issue.NO_SUCH_POST));
        }
    }

    // --- Gestes -------------------------------------------------------------------------------------------------

    private void like(PhoneEchoStatePacket.Post post) {
        Long since = asked.get(post.id());
        if (since != null && host.millis() - since < WAIT_MS) {
            return; // un « j'aime » est en route
        }
        asked.put(post.id(), host.millis());
        send.accept(post.likedByMe() ? PhoneEchoActionPacket.unlike(host.session(), post.id())
                : PhoneEchoActionPacket.like(host.session(), post.id()));
    }

    private void delete(UUID post) {
        ask(tr("echo.delete_title"), tr("echo.delete_text"), new Choice(tr("cancel"), null),
                new Choice(tr("echo.delete"), () -> send.accept(PhoneEchoActionPacket.delete(host.session(), post))));
    }

    private void open(PhoneEchoStatePacket.Post post) {
        if (post.photo() == null) {
            return;
        }
        viewing = post.id();
        viewedPhoto = post.photo();
        viewedGone = false;
        pictures.retry(post.photo());
        host.top();
    }

    private void closeViewer() {
        viewing = null;
        viewedPhoto = null;
        viewedGone = false;
    }

    private void clearDraft() {
        draft = "";
        attached = null;
        official = false;
    }

    private int limit() {
        return Math.max(1, maxText.getAsInt());
    }

    private void post() {
        if (sending) {
            return;
        }
        if (draft.length() > limit()) {
            toast(refused(PhoneEchoStatePacket.Issue.TOO_LONG));
            return;
        }
        if (draft.isBlank() && attached == null) {
            toast(refused(PhoneEchoStatePacket.Issue.EMPTY));
            return;
        }
        sending = true;
        send.accept(PhoneEchoActionPacket.post(host.session(), draft, attached, mayOfficial && official));
        expect("post", WAIT_MS, () -> {
            sending = false;
            toast(tr("echo.no_reply"));
        });
    }

    private void openPicker() {
        picking = true;
        picked = 0;
        pictures.askGallery();
        host.top();
    }

    private void closePicker() {
        picking = false;
        host.top();
    }

    // --- Photos voulues -----------------------------------------------------------------------------------------

    private static final String THUMB = "ec-photo-";

    /** Les vignettes à demander parmi les dessins posés à l'écran. */
    List<UUID> thumbsWanted(Collection<String> shown) {
        List<UUID> out = new ArrayList<>();
        for (String id : shown) {
            Shot shot = id.startsWith(THUMB) ? shot(id) : null;
            if (shot != null && shot.thumb() && !pictures.hasThumb(shot.photo())
                    && !pictures.thumbMissing(shot.photo()) && hasMadeThumb(shot.photo())) {
                out.add(shot.photo());
            }
        }
        return out;
    }

    private boolean hasMadeThumb(UUID photo) {
        return posts.stream().anyMatch(p -> photo.equals(p.photo()) && p.thumb());
    }

    /** L'image entière à demander : celle de la visionneuse, du choix en cours ou de la photo jointe. */
    List<UUID> imagesWanted() {
        UUID photo = null;
        if (viewing != null) {
            photo = viewedGone ? null : viewedPhoto;
        } else if (picking) {
            photo = candidate() == null ? null : candidate().id();
        } else if (composing) {
            photo = attached;
        }
        if (photo == null || pictures.hasImage(photo) || pictures.missing(photo) || pictures.removed(photo)) {
            return List.of();
        }
        return List.of(photo);
    }

    @Nullable
    private PhotoRef candidate() {
        List<PhotoRef> gallery = pictures.gallery();
        if (gallery.isEmpty()) {
            return null;
        }
        picked = Math.max(0, Math.min(gallery.size() - 1, picked));
        return gallery.get(picked);
    }

    /** Ce que montre ce dessin de la feuille, ou nul. */
    @Nullable
    Shot shot(String art) {
        if (art.equals("ec-full")) {
            if (viewedPhoto == null) {
                return null;
            }
            return viewedGone ? new Shot(viewedPhoto, false, tr("echo.photo_removed")) : whole(viewedPhoto);
        }
        if (art.equals("ec-pick-image")) {
            PhotoRef c = candidate();
            return c == null ? null : whole(c.id());
        }
        if (art.equals("ec-attached")) {
            return attached == null ? null : whole(attached);
        }
        if (!art.startsWith(THUMB)) {
            return null;
        }
        int i;
        try {
            i = Integer.parseInt(art.substring(THUMB.length()));
        } catch (NumberFormatException e) {
            return null;
        }
        if (i < 0 || i >= posts.size() || posts.get(i).photo() == null) {
            return null;
        }
        UUID photo = posts.get(i).photo();
        if (pictures.hasThumb(photo)) {
            return new Shot(photo, true, null);
        }
        // La vignette arrive ; sans elle (pas encore faite, ou refusée), la photo entière se demande au toucher.
        return new Shot(photo, true, posts.get(i).thumb() && !pictures.thumbMissing(photo) ? tr("loading")
                : tr("echo.photo_tap"));
    }

    private Shot whole(UUID photo) {
        if (pictures.removed(photo) || pictures.missing(photo)) {
            return new Shot(photo, false, tr("echo.photo_missing"));
        }
        return new Shot(photo, false, pictures.hasImage(photo) ? null : tr("loading"));
    }

    // --- Pages --------------------------------------------------------------------------------------------------

    @Override
    PhoneFallbackSheet page() {
        if (viewing != null) {
            return viewer();
        }
        if (composing) {
            return picking ? picker() : compose();
        }
        return feedPage();
    }

    private PhoneFallbackSheet viewer() {
        List<Block> body = new ArrayList<>();
        body.add(new Art("ec-full", 1f, null));
        return new PhoneFallbackSheet(List.of(title(tr("echo.title"))), body, List.of(List.of(
                Btn.of("ec-vback", tr("echo.back"), () -> {
                    closeViewer();
                    host.top();
                }))));
    }

    private PhoneFallbackSheet picker() {
        List<Block> body = new ArrayList<>();
        PhotoRef c = candidate();
        List<List<Btn>> foot = new ArrayList<>();
        if (!pictures.galleryLoaded()) {
            body.add(centered(tr("loading"), SOFT));
        } else if (c == null) {
            body.add(centered(tr("echo.no_photo"), SOFT));
        } else {
            int count = pictures.gallery().size();
            body.add(centered(Component.literal((picked + 1) + " / " + count + " · " + when(c.atMillis())), SOFT));
            body.add(new Art("ec-pick-image", 0.75f, null));
            foot.add(List.of(Btn.of("ec-pick-prev", tr("echo.prev"), () -> picked--).active(picked > 0),
                    Btn.of("ec-pick-next", tr("echo.next"), () -> picked++).active(picked < count - 1)));
            foot.add(List.of(Btn.of("ec-pick-use", tr("echo.use"), () -> {
                attached = c.id();
                closePicker();
            })));
        }
        foot.add(List.of(Btn.of("ec-pick-cancel", tr("cancel"), this::closePicker)));
        return new PhoneFallbackSheet(List.of(title(tr("echo.pick"))), body, foot);
    }

    private PhoneFallbackSheet compose() {
        List<Block> body = new ArrayList<>();
        int max = Math.max(limit(), draft.length());
        body.add(new Field("ec-input", draft, max, tr("echo.hint"), true, true, v -> draft = v));
        if (attached != null) {
            body.add(new Art("ec-attached", THUMB_ASPECT, null));
            body.add(row(Btn.of("ec-pick", tr("echo.change_photo"), this::openPicker),
                    Btn.of("ec-unpick", tr("echo.remove_photo"), () -> attached = null)));
        } else {
            body.add(row(Btn.of("ec-pick", tr("echo.add_photo"), this::openPicker)));
        }
        if (mayOfficial) {
            body.add(centered(tr("echo.official"), SOFT));
            body.add(row(Btn.of("ec-official", tr(official ? "yes" : "no"), () -> official = !official)
                    .lit(official)));
        }
        return new PhoneFallbackSheet(List.of(title(tr("echo.compose"))), body, List.of(List.of(
                Btn.of("ec-cancel", tr("cancel"), () -> {
                    done("post");
                    sending = false;
                    clearDraft();
                    composing = false;
                    host.top();
                }),
                Btn.of("ec-send", tr(sending ? "echo.sending" : "echo.send"), this::post).active(!sending))));
    }

    private PhoneFallbackSheet feedPage() {
        List<Block> head = new ArrayList<>();
        head.add(title(tr("echo.title")));
        // Deux par rang au plus : à 320 x 240, trois libellés côte à côte finiraient tous par « … ».
        head.add(row(tab(EchoService.Feed.ALL, tr("echo.tab.all")), tab(EchoService.Feed.MINE, tr("echo.tab.mine"))));
        head.add(row(tab(EchoService.Feed.MENTIONS, unread > 0
                ? tr("echo.tab.mentions_count", unread > 99 ? "99+" : String.valueOf(unread))
                : tr("echo.tab.mentions"))));
        if (off) {
            head.add(centered(tr("issue.no_network"), RED));
        }
        List<Block> body = new ArrayList<>();
        if (silent) {
            body.add(centered(tr("silent"), RED));
        } else if (!loaded) {
            body.add(centered(tr("loading"), SOFT));
        }
        if (loaded && !off && posts.isEmpty()) {
            body.add(centered(tr("echo.none." + feed.name().toLowerCase(Locale.ROOT)), SOFT));
        }
        for (int i = 0; i < posts.size(); i++) {
            PhoneEchoStatePacket.Post p = posts.get(i);
            Component name = p.verified() ? tr("echo.verified", p.name()) : Component.literal(p.name());
            body.add(text(Component.empty().append(name).append(" · ").append(age(p.atMinute())), GOLD));
            if (!p.text().isEmpty()) {
                body.add(text(Component.literal(p.text()), off ? SOFT : WHITE));
            }
            if (p.photo() != null) {
                body.add(new Art(THUMB + i, THUMB_ASPECT, () -> open(p)));
            }
            Btn like = Btn.of("ec-like-" + i, tr("echo.like", p.likes()), () -> like(p)).lit(p.likedByMe());
            body.add(p.mine() ? row(like, Btn.of("ec-del-" + i, tr("echo.delete"), () -> delete(p.id())))
                    : row(like));
        }
        if (more && !off && !posts.isEmpty()) {
            body.add(row(Btn.of("ec-more", tr("echo.more"), () -> askPage(posts.get(posts.size() - 1).id()))));
        }
        return new PhoneFallbackSheet(head, body, List.of(List.of(Btn.of("ec-refresh", tr("echo.refresh"), () -> {
            host.top();
            askPage(null);
        }), Btn.of("ec-new", tr("echo.new"), () -> {
            composing = true;
            host.top();
        })), List.of(Btn.of("ec-close", tr("home"), host::home))));
    }

    private Btn tab(EchoService.Feed which, Component label) {
        return Btn.of("ec-tab-" + which.name().toLowerCase(Locale.ROOT), label, () -> showFeed(which))
                .lit(feed == which);
    }

    /** « à l’instant », « il y a 5 min », puis la date ; l'heure est celle du serveur. */
    private Component age(long atMillis) {
        long age = host.serverNow() - atMillis;
        if (age < 60_000L) {
            return tr("echo.now");
        }
        if (age < 3_600_000L) {
            return tr("echo.minutes", age / 60_000L);
        }
        return Component.literal(when(atMillis));
    }
}
