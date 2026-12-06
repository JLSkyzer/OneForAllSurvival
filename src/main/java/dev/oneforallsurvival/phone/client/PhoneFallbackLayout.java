package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;

/**
 * La mise en page de l'écran de repli du téléphone, en coordonnées d'interface, sans Minecraft (testable) : la zone
 * utile dans le cadre, le clavier du code et les lignes des Réglages, avec un libellé au-dessus de chacun des trois
 * champs de code. Tout tient dans la zone utile de l'interface de 320 × 240 à la plus grande.
 */
public final class PhoneFallbackLayout {

    /** Les lignes des Réglages, de haut en bas. */
    public static final List<String> SETTINGS_ROWS = List.of("sim", "airplane", "wallpaper", "faceid", "old", "new",
            "confirm", "change", "lock", "erase", "back");
    /** Les lignes qui portent un libellé au-dessus d'elles (les champs de code). */
    public static final List<String> LABELLED = List.of("old", "new", "confirm");
    static final int KEY_GAP = 3;
    static final int ROW_GAP = 2;
    static final int MIN_ROW = 10;
    static final int MAX_ROW = 20;
    /** La hauteur des boutons de l'accueil. */
    static final int HOME_BUTTON = 20;
    /** Les lignes de texte au-dessus de « Retirer » dans la feuille « Carte SIM » : numéro, titulaire, message (deux). */
    public static final int SIM_TEXT_LINES = 4;
    /** En dessous de cette échelle, le texte d'Effacer cède la place à une flèche (le libellé reste lu et en bulle). */
    static final float SYMBOL_BELOW = 0.75f;

    private PhoneFallbackLayout() {}

    /** Les Réglages : le haut des deux lignes de texte (propriétaire, message), les lignes et le haut des libellés. */
    public record Settings(int textTop, Map<String, Rect> rows, Map<String, Integer> labelTops) {}

    /** La zone utile : le cadre moins une marge de 6 % (3 px au moins) et la barre d'état en haut. */
    public static Rect inner(Rect frame, int lineHeight) {
        int pad = Math.max(3, Math.round(frame.width() * 0.06f));
        int status = statusHeight(lineHeight);
        return new Rect(frame.x() + pad, frame.y() + pad + status, frame.width() - 2 * pad,
                frame.height() - 2 * pad - status);
    }

    public static int statusHeight(int lineHeight) {
        return lineHeight + 4;
    }

    /**
     * Les onze touches du clavier, dans le bas de la zone : indices 0 à 8 pour 1 à 9 (trois colonnes), 9 pour Effacer,
     * 10 pour 0.
     */
    public static List<Rect> keypad(Rect inner) {
        int bw = (inner.width() - 2 * KEY_GAP) / 3;
        int bh = clamp((inner.height() / 2 - 3 * KEY_GAP) / 4);
        int top = inner.y() + inner.height() - 4 * bh - 3 * KEY_GAP;
        List<Rect> keys = new ArrayList<>(11);
        for (int i = 0; i < 9; i++) {
            keys.add(new Rect(inner.x() + (i % 3) * (bw + KEY_GAP), top + (i / 3) * (bh + KEY_GAP), bw, bh));
        }
        int last = top + 3 * (bh + KEY_GAP);
        keys.add(new Rect(inner.x(), last, bw, bh));
        keys.add(new Rect(inner.x() + bw + KEY_GAP, last, bw, bh));
        return Collections.unmodifiableList(keys);
    }

    /**
     * Le texte de l'écran du code, de haut en bas : titre, points ({@code dot} px de côté), puis {@code lines} lignes de
     * message (une ; {@link #LOCKOUT_LINES} pendant un blocage : « bloqué » et le décompte), espacées de 2 px.
     * {@code bottom} est le premier y libre sous le texte. {@code PhoneFallbackScreen.drawCode} dessine à ces positions.
     */
    public record CodeText(int titleY, int dotsY, int dot, int messageY, int lineStep, int bottom) {}

    /** Le côté des points du code : 1/20 de la largeur utile, de 3 à 6 px. */
    public static int codeDot(Rect inner) {
        return Math.max(3, Math.min(6, inner.width() / 20));
    }

    public static CodeText codeText(Rect inner, int lineHeight, int lines) {
        int dot = codeDot(inner);
        int titleY = inner.y() + 6;
        int dotsY = titleY + lineHeight + 6;
        int messageY = dotsY + dot + 6;
        int lineStep = lineHeight + 2;
        return new CodeText(titleY, dotsY, dot, messageY, lineStep, messageY + lines * lineStep);
    }

    /**
     * Le bouton « Fond suivant » du choix du code (téléphone neuf) : toute la largeur, centré dans l'espace entre le
     * texte du code ({@link #codeText} avec une ligne de message : un téléphone neuf ne peut pas être bloqué) et le
     * haut du clavier, de {@value #MIN_ROW} à {@value #MAX_ROW} px de haut.
     */
    public static Rect setupWallpaper(Rect inner, int lineHeight) {
        int text = codeText(inner, lineHeight, 1).bottom();
        int keypadTop = keypad(inner).get(0).y();
        int room = keypadTop - text - 2 * KEY_GAP;
        int h = clamp(room);
        int y = text + KEY_GAP + Math.max(0, (room - h) / 2);
        return new Rect(inner.x(), y, inner.width(), h);
    }

    /**
     * L'accueil : « Réglages » en bas et, au-dessus, le bouton de l'appli « Antenne » ({@code antenna}, nul s'il ne se
     * montre pas), dessiné grisé ({@code antennaDimmed}) quand le serveur refuserait de l'ouvrir.
     */
    public record Home(Rect settings, Rect phone, Rect messages, @Nullable Rect antenna, boolean antennaDimmed,
            Rect camera, Rect photos, Map<String, Rect> tiles) {}

    /**
     * L'accueil, de bas en haut : « Réglages », « Téléphone » (lot T3, tâche 7), « Messages » (lot T3, tâche 10), une
     * rangée « Appareil photo » et « Photos » côte à côte (lot T4, tâche 6), puis l'appli « Antenne ».
     */
    public static Home home(Rect inner, boolean founderApp, boolean founderAppAvailable) {
        return home(inner, 9, founderApp, founderAppAvailable, List.of());
    }

    /**
     * Lot T5, tâche 13 : le même accueil avec les applis du téléphone ({@code tiles} : App Store, Écho, Ombre et les
     * applis installées), deux par rangée au-dessus de « Appareil photo », la première en haut. Les rangées se serrent
     * alors pour laisser au-dessus d'elles l'heure, le propriétaire et un message de deux lignes.
     */
    public static Home home(Rect inner, int lineHeight, boolean founderApp, boolean founderAppAvailable,
            List<String> tiles) {
        int tileRows = (tiles.size() + 1) / 2;
        int rows = 4 + tileRows + (founderApp ? 1 : 0);
        int gap = tiles.isEmpty() ? 4 : ROW_GAP;
        int h = tiles.isEmpty() ? HOME_BUTTON : Math.max(MIN_ROW, Math.min(HOME_BUTTON,
                (inner.height() - homeText(inner, lineHeight) - gap - (rows - 1) * gap) / rows));
        int y = inner.y() + inner.height() - h - gap;
        Rect settings = new Rect(inner.x(), y, inner.width(), h);
        Rect phone = new Rect(inner.x(), y - h - gap, inner.width(), h);
        Rect messages = new Rect(inner.x(), phone.y() - h - gap, inner.width(), h);
        int half = (inner.width() - ROW_GAP) / 2;
        int mediaY = messages.y() - h - gap;
        Rect camera = new Rect(inner.x(), mediaY, half, h);
        Rect photos = new Rect(inner.x() + half + ROW_GAP, mediaY, inner.width() - half - ROW_GAP, h);
        int top = mediaY - tileRows * (h + gap);
        Map<String, Rect> placed = new LinkedHashMap<>();
        for (int i = 0; i < tiles.size(); i++) {
            int rowY = top + (i / 2) * (h + gap);
            placed.put(tiles.get(i), i % 2 == 0 ? new Rect(inner.x(), rowY, half, h)
                    : new Rect(inner.x() + half + ROW_GAP, rowY, inner.width() - half - ROW_GAP, h));
        }
        Rect antenna = founderApp ? new Rect(inner.x(), top - h - gap, inner.width(), h) : null;
        return new Home(settings, phone, messages, antenna, founderApp && !founderAppAvailable, camera, photos,
                Collections.unmodifiableMap(placed));
    }

    /** La hauteur prise par le haut de l'accueil : l'heure en grand, le propriétaire, un message de deux lignes. */
    static int homeText(Rect inner, int lineHeight) {
        float big = Math.max(1f, Math.min(3f, inner.width() / 45f));
        return 10 + Math.round(lineHeight * big) + 6 + lineHeight + 4 + 2 * (lineHeight + 1);
    }

    /**
     * L'appli « Photos » du repli (lot T4, tâche 6) : une ligne de titre (rang, date), la photo en grand (le plus grand
     * 16:9 qui tient dans {@code image}), puis trois rangées de boutons : « Partager » (tâche 7, pleine largeur),
     * « Précédente » et « Suivante », « Supprimer » et « Retour ». Une photo regardée depuis un fil n'utilise que
     * {@code delete} (« Enregistrer ») et {@code back}.
     */
    public record PhotosScreen(int titleY, Rect image, Rect previous, Rect next, Rect delete, Rect back, Rect share) {}

    public static PhotosScreen photos(Rect inner, int lineHeight) {
        int rh = simRow(lineHeight);
        int bottom = inner.y() + inner.height();
        int half = (inner.width() - ROW_GAP) / 2;
        int rowLast = bottom - rh;
        Rect delete = new Rect(inner.x(), rowLast, half, rh);
        Rect back = new Rect(inner.x() + half + ROW_GAP, rowLast, inner.width() - half - ROW_GAP, rh);
        int rowPrev = rowLast - ROW_GAP - rh;
        Rect previous = new Rect(inner.x(), rowPrev, half, rh);
        Rect next = new Rect(inner.x() + half + ROW_GAP, rowPrev, inner.width() - half - ROW_GAP, rh);
        int top = inner.y() + lineHeight + 3;
        int rowShare = rowPrev - ROW_GAP - rh;
        Rect share = new Rect(inner.x(), rowShare, inner.width(), rh);
        Rect image = new Rect(inner.x(), top, inner.width(), Math.max(0, rowShare - ROW_GAP - top));
        return new PhotosScreen(inner.y(), image, previous, next, delete, back, share);
    }

    // ---------------------------------------------------------------------------------------------
    // Lot T3, tâche 7 : appels et urgences
    // ---------------------------------------------------------------------------------------------

    /**
     * L'écran d'appel : le titre (nom, numéro ou service), dessous une ligne d'état sur {@value #MAX_TEXT_LINES} lignes
     * au plus (« Appel entrant », la durée, la position d'une urgence, le message de fin) ; en bas, toute la largeur,
     * « Répondre » au-dessus de « Refuser » (appel entrant), ou « Silence », « Haut-parleur » et « Raccrocher »
     * (sortant, en cours ; « Raccrocher » à la place de « Refuser »). {@code subBottom} : le premier y libre sous la ligne d'état.
     */
    public record CallScreen(int titleY, int subY, int subBottom, Rect decline, Rect answer, Rect mute, Rect speaker,
            Rect hangup, Rect camera, @javax.annotation.Nullable Rect view) {}

    /** Hauteur sous laquelle le cadre de FaceTime n'est pas dessiné (lot T4, tâche 9) : le bouton Caméra reste. */
    public static final int MIN_FACE_VIEW = 30;

    public static CallScreen callScreen(Rect inner, int lineHeight) {
        int titleY = inner.y() + 8;
        int subY = titleY + lineHeight + 4;
        int subBottom = subY + MAX_TEXT_LINES * (lineHeight + 1);
        int bottom = inner.y() + inner.height() - 4;
        // Toute la largeur : « Haut-parleur » ne tient pas en demi-largeur de 320 × 240 à 480 × 270.
        Rect hangup = new Rect(inner.x(), bottom - HOME_BUTTON, inner.width(), HOME_BUTTON);
        Rect speaker = new Rect(inner.x(), hangup.y() - 4 - HOME_BUTTON, inner.width(), HOME_BUTTON);
        Rect mute = new Rect(inner.x(), speaker.y() - 4 - HOME_BUTTON, inner.width(), HOME_BUTTON);
        Rect decline = hangup;
        Rect answer = speaker;
        // Lot T4, tâche 9 : « Caméra » au-dessus de Silence ; le cadre de FaceTime prend la place qui reste au-dessus.
        Rect camera = new Rect(inner.x(), mute.y() - 4 - HOME_BUTTON, inner.width(), HOME_BUTTON);
        int viewTop = subBottom + 2;
        int viewHeight = camera.y() - 4 - viewTop;
        Rect view = viewHeight >= MIN_FACE_VIEW ? new Rect(inner.x(), viewTop, inner.width(), viewHeight) : null;
        return new CallScreen(titleY, subY, subBottom, decline, answer, mute, speaker, hangup, camera, view);
    }

    /**
     * L'appli « Téléphone » du repli : le numéro composé en haut, « Police 17 », « Secours 15 », « Retour »
     * et « Appeler » côte à côte, puis le clavier ({@link #keypad} : 1 à 9, Effacer, 0 ; « Appeler » ne tient pas dans
     * une touche à 320 × 240). {@code messageY} : une ligne pour le message d'un appel refusé, sous le numéro.
     */
    public record Dial(int numberY, int messageY, Rect police, Rect medical, Rect back, List<Rect> keys, Rect call,
            Rect facetime) {}

    public static Dial dial(Rect inner, int lineHeight) {
        List<Rect> keys = keypad(inner);
        int numberY = inner.y() + 2;
        int messageY = numberY + lineHeight + 2;
        int top = messageY + lineHeight + 3;
        int rh = clamp((keys.get(0).y() - top - 5 * KEY_GAP) / 4);
        int half = (inner.width() - KEY_GAP) / 2;
        // « Secours 15 » ne tient pas en demi-largeur à 320 × 240 : les urgences ont chacune leur ligne.
        Rect police = new Rect(inner.x(), top, inner.width(), rh);
        Rect medical = new Rect(inner.x(), top + rh + KEY_GAP, inner.width(), rh);
        // Lot T4, tâche 9 : « Appeler » et « FaceTime » côte à côte, « Retour » dessous (quatre rangées en tout).
        Rect call = new Rect(inner.x(), medical.y() + rh + KEY_GAP, half, rh);
        Rect facetime = new Rect(inner.x() + inner.width() - half, call.y(), half, rh);
        Rect back = new Rect(inner.x(), call.y() + rh + KEY_GAP, inner.width(), rh);
        return new Dial(numberY, messageY, police, medical, back, keys, call, facetime);
    }

    /**
     * Le bouton « Urgence » de l'écran verrouillé : entre le texte du code (avec les lignes d'un blocage : il reste
     * touchable pendant un blocage) et le haut du clavier, toute la largeur.
     */
    public static Rect lockSos(Rect inner, int lineHeight) {
        int text = codeText(inner, lineHeight, LOCKOUT_LINES).bottom();
        int keypadTop = keypad(inner).get(0).y();
        int room = keypadTop - text - 2 * KEY_GAP;
        int h = clamp(room);
        int y = text + KEY_GAP + Math.max(0, (room - h) / 2);
        return new Rect(inner.x(), y, inner.width(), h);
    }

    /** Le panneau « Urgence » de l'écran verrouillé : « Police 17 », « Secours 15 » et « Annuler », l'un sous l'autre. */
    public record Sos(int titleY, Rect police, Rect medical, Rect cancel) {}

    public static Sos sos(Rect inner, int lineHeight) {
        int titleY = inner.y() + 8;
        int y = titleY + lineHeight + 8;
        Rect police = new Rect(inner.x(), y, inner.width(), HOME_BUTTON);
        Rect medical = new Rect(inner.x(), y + HOME_BUTTON + 4, inner.width(), HOME_BUTTON);
        Rect cancel = new Rect(inner.x(), inner.y() + inner.height() - HOME_BUTTON - 4, inner.width(), HOME_BUTTON);
        return new Sos(titleY, police, medical, cancel);
    }

    /** Les Réglages : deux lignes de texte, puis onze lignes (« Carte SIM » en tête) ; un libellé d'une ligne au-dessus de chaque champ de code. */
    public static Settings settings(Rect inner, int lineHeight) {
        int text = 2 * (lineHeight + 1);
        int label = lineHeight + 1;
        int n = SETTINGS_ROWS.size();
        int rh = clamp((inner.height() - text - LABELLED.size() * label - (n - 1) * ROW_GAP) / n);
        Map<String, Rect> rows = new LinkedHashMap<>();
        Map<String, Integer> labels = new LinkedHashMap<>();
        int y = inner.y() + text;
        for (String name : SETTINGS_ROWS) {
            if (LABELLED.contains(name)) {
                labels.put(name, y);
                y += label;
            }
            rows.put(name, new Rect(inner.x(), y, inner.width(), rh));
            y += rh + ROW_GAP;
        }
        return new Settings(inner.y(), Collections.unmodifiableMap(rows), Collections.unmodifiableMap(labels));
    }

    /**
     * La feuille « Carte SIM » (lot T2) : {@value #SIM_TEXT_LINES} lignes de texte (la carte logée, le message du
     * dernier geste), « Retirer » dessous, « Retour » en bas,
     * et entre eux une liste qui défile (une ligne par carte de l'inventaire, « Demander une carte », puis un opérateur
     * par ligne). {@code rows} ne garde que les lignes entièrement visibles au défilement {@code scroll} (ramené entre 0
     * et {@code maxScroll}) ; {@code rowStep} est le pas d'une ligne (hauteur et écart). Quand la liste défile, une barre
     * fine ({@code track}, {@value #SIM_SCROLL_W} px) et son curseur ({@code thumb}) l'annoncent, dans la marge droite du
     * cadre, {@value #SIM_SCROLL_GAP} px après la liste (la marge fait 3 px au moins) : les lignes gardent toute la largeur
     * de la liste ; sinon les deux sont nuls (revue de la tâche 12, I2, et sa relecture).
     */
    public record SimSheet(int textTop, Rect remove, Rect list, Map<String, Rect> rows, int scroll, int maxScroll,
            int rowStep, Rect back, @Nullable Rect track, @Nullable Rect thumb) {}

    /** La largeur de la barre de défilement de la feuille « Carte SIM ». */
    public static final int SIM_SCROLL_W = 2;
    /** L'écart entre la liste et la barre de défilement, dans la marge du cadre. */
    public static final int SIM_SCROLL_GAP = 1;

    /** Les lignes de la feuille « Carte SIM », de {@value #MIN_ROW} à {@value #MAX_ROW} px : une ligne de texte et 5 px. */
    public static int simRow(int lineHeight) {
        return clamp(lineHeight + 5);
    }

    public static SimSheet simSheet(Rect inner, int lineHeight, List<String> ids, int scroll) {
        return simSheet(inner, lineHeight, ids, scroll, 0);
    }

    /**
     * La même feuille avec, sous la carte logée, un bloc de texte de {@code block} px ({@link #height}) : l'abonnement
     * (lot T6, tâche 6). « Retirer » descend sous lui, jamais plus haut qu'avec {@value #SIM_TEXT_LINES} lignes.
     */
    public static SimSheet simSheet(Rect inner, int lineHeight, List<String> ids, int scroll, int block) {
        return sheet(inner, lineHeight, ids, scroll,
                Math.max(SIM_TEXT_LINES * (lineHeight + 1), 2 * (lineHeight + 1) + block));
    }

    /** Les lignes du haut au-dessus du premier bouton de la liste des conversations (le mot du dernier geste). */
    public static final int MESSAGE_TEXT_LINES = 1;

    /**
     * La liste des conversations de l'appli « Messages » (lot T3, tâche 10) : même feuille que « Carte SIM » ({@code remove}
     * est le bouton « Nouveau », en tête), une ligne de texte au-dessus, la liste qui défile, « Retour » en bas.
     */
    public static SimSheet messageSheet(Rect inner, int lineHeight, List<String> ids, int scroll) {
        return sheet(inner, lineHeight, ids, scroll, MESSAGE_TEXT_LINES * (lineHeight + 1));
    }

    private static SimSheet sheet(Rect inner, int lineHeight, List<String> ids, int scroll, int text) {
        int rh = simRow(lineHeight);
        int step = rh + ROW_GAP;
        Rect remove = new Rect(inner.x(), inner.y() + text, inner.width(), rh);
        Rect back = new Rect(inner.x(), inner.y() + inner.height() - rh, inner.width(), rh);
        int listTop = remove.y() + rh + ROW_GAP;
        int listHeight = Math.max(0, back.y() - ROW_GAP - listTop);
        Rect list = new Rect(inner.x(), listTop, inner.width(), listHeight);
        ScrollRows sr = scrollRows(inner, listTop, listHeight, rh, ids, scroll);
        return new SimSheet(inner.y(), remove, list, sr.rows(), sr.scroll(), sr.maxScroll(), step, back,
                sr.track(), sr.thumb());
    }

    /** Les lignes d'une liste qui défile, la barre et son curseur ({@code null} quand tout tient). */
    private record ScrollRows(Map<String, Rect> rows, int scroll, int maxScroll, @Nullable Rect track,
            @Nullable Rect thumb) {}

    private static ScrollRows scrollRows(Rect inner, int listTop, int listHeight, int rh, List<String> ids,
            int scroll) {
        int step = rh + ROW_GAP;
        int total = ids.isEmpty() ? 0 : ids.size() * step - ROW_GAP;
        int maxScroll = Math.max(0, total - listHeight);
        int shown = Math.max(0, Math.min(maxScroll, scroll));
        Rect track = null;
        Rect thumb = null;
        if (maxScroll > 0) {
            track = new Rect(inner.x() + inner.width() + SIM_SCROLL_GAP, listTop, SIM_SCROLL_W, listHeight);
            int thumbH = Math.min(listHeight, Math.max(6, listHeight * listHeight / (listHeight + maxScroll)));
            int thumbY = listTop + (int) ((long) (listHeight - thumbH) * shown / maxScroll);
            thumb = new Rect(track.x(), thumbY, SIM_SCROLL_W, thumbH);
        }
        Map<String, Rect> rows = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            int y = listTop + i * step - shown;
            if (y >= listTop && y + rh <= listTop + listHeight) {
                rows.put(ids.get(i), new Rect(inner.x(), y, inner.width(), rh));
            }
        }
        return new ScrollRows(Collections.unmodifiableMap(rows), shown, maxScroll, track, thumb);
    }

    /**
     * Le texte tel qu'il tient dans {@code room} px (largeurs mesurées par {@code width}, la police du jeu à l'écran) :
     * entier s'il tient, sinon coupé entre deux caractères et fini par « … » ; vide si même « … » ne tient pas.
     */
    public static String ellipsize(String text, int room, ToIntFunction<String> width) {
        if (text == null || text.isEmpty() || width.applyAsInt(text) <= room) {
            return text == null ? "" : text;
        }
        String dots = "…";
        if (width.applyAsInt(dots) > room) {
            return "";
        }
        int end = text.length();
        while (end > 0) {
            end = text.offsetByCodePoints(end, -1);
            String cut = text.substring(0, end).stripTrailing() + dots;
            if (width.applyAsInt(cut) <= room) {
                return cut;
            }
        }
        return dots;
    }

    /**
     * Plancher de l'échelle de tout texte de l'écran de repli : en dessous, il ne se lit plus sans effort. Un texte plus
     * long passe à la ligne ({@link #wrap}), ou, sur une seule ligne (barre d'état, bouton), est coupé par « … » (revue de
     * la tâche 8, tour 2).
     */
    public static final float MIN_TEXT_SCALE = 0.75f;
    /** La barre d'état suit le même plancher. */
    public static final float MIN_STATUS_SCALE = MIN_TEXT_SCALE;
    /** Un message ou un texte d'état tient sur deux lignes au plus. */
    public static final int MAX_TEXT_LINES = 2;

    /** Le texte de la barre d'état du repli et l'échelle à laquelle il se dessine ; {@code cut} : coupé par « … ». */
    public record StatusLine(String text, float scale, boolean cut) {}

    /**
     * Une ligne : {@code prefix} puis {@code carrier}, rétrécis pour tenir dans {@code room} px, jamais sous
     * {@link #MIN_STATUS_SCALE} ; s'il le faut encore, {@code carrier} est coupé par « … ».
     */
    public static StatusLine statusLine(String prefix, String carrier, int room, ToIntFunction<String> width) {
        String full = prefix + carrier;
        float scale = fit(width.applyAsInt(full), room, 1f);
        if (scale >= MIN_STATUS_SCALE) {
            return new StatusLine(full, scale, false);
        }
        int textRoom = (int) Math.floor(room / MIN_STATUS_SCALE) - width.applyAsInt(prefix);
        return new StatusLine(prefix + ellipsize(carrier, Math.max(0, textRoom), width), MIN_STATUS_SCALE, true);
    }

    /** La largeur des quatre barres de signal de la barre d'état, écart compris. */
    public static final int BARS_WIDTH = 14;

    /** La place du texte de la barre d'état, à gauche de la batterie (et des barres, qui se retirent de cette place). */
    public static int statusRoom(int innerWidth, int batteryWidth) {
        return innerWidth - batteryWidth - 4;
    }

    /** La barre d'état mise en page : sa ligne, et si les barres se dessinent. */
    public record Status(StatusLine line, boolean bars) {}

    /**
     * La barre d'état du repli, à gauche de la batterie : l'heure ({@code clock}, vide verrouillé) puis l'opérateur ou
     * l'état de la carte, et les barres ({@code barsWidth} px, 0 sans barres) à droite. Si le texte ne tient pas au
     * plancher, l'heure cède d'abord sa place (l'accueil la montre en grand), puis des barres toutes vides
     * ({@code barsOptional} : elles ne disent rien de plus que « Pas de service ») ; un nom d'opérateur trop long est
     * enfin coupé par « … ». {@code room} : la place sans les barres.
     */
    public static Status status(String clock, String carrier, int barsWidth, boolean barsOptional, int room,
            ToIntFunction<String> width) {
        boolean bars = barsWidth > 0;
        int withBars = room - barsWidth;
        StatusLine line = statusLine(clock, carrier, withBars, width);
        if (line.cut() && !clock.isEmpty()) {
            line = statusLine("", carrier, withBars, width);
        }
        if (line.cut() && bars && barsOptional) {
            bars = false;
            line = statusLine("", carrier, room, width);
        }
        return new Status(line, bars);
    }

    /** Un texte passé à la ligne : ses lignes, leur échelle commune, et s'il a fallu couper par « … ». */
    public record Wrapped(List<String> lines, float scale, boolean cut) {}

    /**
     * Le texte passé à la ligne entre les mots pour tenir dans {@code room} px, en {@code maxLines} lignes au plus :
     * à l'échelle 1 si c'est possible, sinon au plancher {@link #MIN_TEXT_SCALE} ; si cela ne suffit pas, la dernière
     * ligne est coupée par « … » (un mot plus long qu'une ligne aussi). Jamais rétréci sous le plancher.
     */
    public static Wrapped wrap(String text, int room, ToIntFunction<String> width, int maxLines) {
        String s = text == null ? "" : text.strip();
        for (float scale : new float[] {1f, MIN_TEXT_SCALE}) {
            int lineRoom = (int) Math.floor(room / scale);
            List<String> lines = words(s, lineRoom, width);
            if (lines.size() <= maxLines && lines.stream().allMatch(l -> width.applyAsInt(l) <= lineRoom)) {
                return new Wrapped(Collections.unmodifiableList(lines), scale, false);
            }
        }
        int lineRoom = (int) Math.floor(room / MIN_TEXT_SCALE);
        List<String> lines = words(s, lineRoom, width);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(maxLines - 1, lines.size()); i++) {
            String l = lines.get(i);
            out.add(width.applyAsInt(l) <= lineRoom ? l : ellipsize(l, lineRoom, width));
        }
        String rest = String.join(" ", lines.subList(Math.min(maxLines - 1, lines.size()), lines.size()));
        out.add(ellipsize(rest, lineRoom, width));
        return new Wrapped(Collections.unmodifiableList(out), MIN_TEXT_SCALE, true);
    }

    /**
     * Un texte qui doit se lire en entier (un montant de l'abonnement, lot T6, tâche 6) : sur
     * {@value #MAX_TEXT_LINES} lignes si elles suffisent, sinon sur autant qu'il en faut. Coupé seulement si un mot est
     * plus long qu'une ligne au plancher.
     */
    public static Wrapped whole(String text, int room, ToIntFunction<String> width) {
        Wrapped w = wrap(text, room, width, MAX_TEXT_LINES);
        for (int lines = MAX_TEXT_LINES + 1; w.cut() && lines <= WHOLE_LINES; lines++) {
            w = wrap(text, room, width, lines);
        }
        return w;
    }

    /** Le plus de lignes qu'un texte entier ({@link #whole}) peut prendre. */
    private static final int WHOLE_LINES = 8;

    /** La hauteur de ces textes passés à la ligne, empilés, chacun à son échelle. */
    public static int height(List<Wrapped> texts, int lineHeight) {
        int h = 0;
        for (Wrapped w : texts) {
            h += w.lines().size() * Math.round((lineHeight + 1) * w.scale());
        }
        return h;
    }

    /** Les lignes d'un passage à la ligne glouton entre les mots ; un mot trop long reste seul sur sa ligne. */
    private static List<String> words(String text, int lineRoom, ToIntFunction<String> width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" +")) {
            if (word.isEmpty()) {
                continue;
            }
            String tried = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && width.applyAsInt(tried) > lineRoom) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(tried);
            }
        }
        if (line.length() > 0 || lines.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    /** Les lignes de message d'un blocage : « Téléphone bloqué », puis le décompte sur deux lignes au plus. */
    public static final int LOCKOUT_LINES = 1 + MAX_TEXT_LINES;

    /** L'espace insécable, qui colle les mots d'une durée le temps du passage à la ligne. */
    private static final char NO_BREAK = 160;

    /**
     * Le décompte d'un blocage ({@code sentence}, qui contient {@code duration}) passé à la ligne par {@link #wrap},
     * sans jamais couper la durée en deux (« 59 min » en bout de ligne et « 59 s » dessous se lit mal).
     */
    public static Wrapped retryLines(String sentence, String duration, int room, ToIntFunction<String> width) {
        String glued = sentence.replace(duration, duration.replace(' ', NO_BREAK));
        Wrapped wrapped = wrap(glued, room, s -> width.applyAsInt(s.replace(NO_BREAK, ' ')), MAX_TEXT_LINES);
        return new Wrapped(wrapped.lines().stream().map(l -> l.replace(NO_BREAK, ' ')).toList(), wrapped.scale(),
                wrapped.cut());
    }

    /** Le libellé d'un bouton de cette largeur et son échelle : rétréci jusqu'au plancher, puis coupé par « … ». */
    public static StatusLine button(String text, int buttonWidth, ToIntFunction<String> width) {
        return statusLine("", text, textRoom(buttonWidth), width);
    }

    /**
     * Une ligne de la feuille « Carte SIM » qui porte une donnée libre (une carte {@code sim-choice-*}, un opérateur
     * {@code request-<id>}) : coupée par « … » si elle ne tient pas. Un texte fixe, lui, est rétréci par son bouton.
     */
    public static boolean cutWithEllipsis(String id) {
        return id.startsWith("sim-choice-") || (id.startsWith("request-") && !id.equals("request-none"));
    }

    /** L'échelle (au plus {@code max}) qui fait tenir un texte de {@code textWidth} dans {@code available}. */
    public static float fit(int textWidth, int available, float max) {
        if (textWidth <= 0 || available <= 0) {
            return max;
        }
        return Math.min(max, available / (float) textWidth);
    }

    /** Le texte d'un bouton se lit sur sa largeur moins 2 px de chaque côté. */
    public static int textRoom(int buttonWidth) {
        return Math.max(1, buttonWidth - 4);
    }

    /** Deux boutons côte à côte. */
    public record Pair(Rect left, Rect right) {}

    /**
     * La même rangée, partagée selon ses libellés quand deux moitiés en couperaient un (à 320 × 240 : « Appareil photo »
     * à côté de « Photos », « Précédente » à côté de « Suivante ») : chacun reçoit au moins la place de son texte au
     * plancher {@link #MIN_TEXT_SCALE}, quitte à resserrer l'écart à 1 px. Les moitiés restent quand elles suffisent, ou
     * quand même le partage ne suffirait pas.
     */
    public static Pair pair(Rect left, Rect right, int leftText, int rightText) {
        int needLeft = buttonFor(leftText);
        int needRight = buttonFor(rightText);
        if (needLeft <= left.width() && needRight <= right.width()) {
            return new Pair(left, right);
        }
        int total = right.x() + right.width() - left.x();
        int usual = right.x() - left.x() - left.width();
        for (int gap : new int[] {usual, 1}) {
            int spare = total - gap - needLeft - needRight;
            if (spare >= 0) {
                int wide = needLeft + spare / 2;
                return new Pair(new Rect(left.x(), left.y(), wide, left.height()),
                        new Rect(left.x() + wide + gap, right.y(), total - gap - wide, right.height()));
            }
        }
        return new Pair(left, right);
    }

    /** La largeur de bouton où un texte de {@code textWidth} tient entier, rétréci au plus. */
    private static int buttonFor(int textWidth) {
        return (int) Math.ceil(textWidth * (double) MIN_TEXT_SCALE) + 4;
    }

    /** Vrai si le libellé d'Effacer, rétréci pour tenir dans sa touche, deviendrait trop petit pour être lu. */
    public static boolean clearAsSymbol(int textWidth, int buttonWidth) {
        return fit(textWidth, textRoom(buttonWidth), 1f) < SYMBOL_BELOW;
    }

    /**
     * Le fil d'une conversation (lot T3, tâche 10), de bas en haut : « Retour » et « Supprimer » côte à côte, « Envoyer »
     * (et « Renvoyer » à sa droite quand un message est non distribué), le champ de saisie, une ligne de mot (issue d'un
     * envoi, « X écrit… »), puis la zone des bulles sous le titre.
     */
    public record ThreadScreen(int titleY, Rect bubbles, int noteY, Rect input, Rect send, @Nullable Rect resend, Rect back,
            Rect delete) {}

    public static ThreadScreen thread(Rect inner, int lineHeight, boolean resend) {
        int rh = simRow(lineHeight);
        int bottom = inner.y() + inner.height();
        int half = (inner.width() - ROW_GAP) / 2;
        int rowBack = bottom - rh;
        Rect back = new Rect(inner.x(), rowBack, half, rh);
        Rect delete = new Rect(inner.x() + half + ROW_GAP, rowBack, inner.width() - half - ROW_GAP, rh);
        int rowSend = rowBack - ROW_GAP - rh;
        Rect send = resend ? new Rect(inner.x(), rowSend, half, rh) : new Rect(inner.x(), rowSend, inner.width(), rh);
        Rect again = resend ? new Rect(inner.x() + half + ROW_GAP, rowSend, inner.width() - half - ROW_GAP, rh) : null;
        Rect input = new Rect(inner.x(), rowSend - ROW_GAP - rh, inner.width(), rh);
        int noteY = input.y() - 1 - lineHeight;
        int top = inner.y() + lineHeight + 2;
        Rect bubbles = new Rect(inner.x(), top, inner.width(), Math.max(0, noteY - 1 - top));
        return new ThreadScreen(inner.y(), bubbles, noteY, input, send, again, back, delete);
    }

    /**
     * « Nouvelle conversation » : le titre, le champ du numéro, « Écrire », le mot de l'issue, puis la liste des contacts
     * du carnet (qui défile, comme celle des conversations) et « Retour » en bas.
     */
    public record NewMessage(int titleY, Rect number, Rect write, int noteY, Rect back, Rect list,
            Map<String, Rect> rows, int scroll, int maxScroll, int rowStep, @Nullable Rect track,
            @Nullable Rect thumb) {}

    /** Sans contact : le champ du numéro seul. */
    public static NewMessage newMessage(Rect inner, int lineHeight) {
        return newMessage(inner, lineHeight, List.of(), 0);
    }

    /** {@code ids} : un identifiant par contact, dans l'ordre du carnet ; {@code scroll} ramené dans la liste. */
    public static NewMessage newMessage(Rect inner, int lineHeight, List<String> ids, int scroll) {
        int rh = simRow(lineHeight);
        int number = inner.y() + lineHeight + 3;
        Rect box = new Rect(inner.x(), number, inner.width(), rh);
        Rect write = new Rect(inner.x(), number + rh + ROW_GAP, inner.width(), rh);
        Rect back = new Rect(inner.x(), inner.y() + inner.height() - rh, inner.width(), rh);
        int noteY = write.y() + rh + 3;
        int listTop = noteY + lineHeight + 2;
        int listHeight = Math.max(0, back.y() - ROW_GAP - listTop);
        Rect list = new Rect(inner.x(), listTop, inner.width(), listHeight);
        ScrollRows sr = scrollRows(inner, listTop, listHeight, rh, ids, scroll);
        return new NewMessage(inner.y(), box, write, noteY, back, list, sr.rows(), sr.scroll(), sr.maxScroll(),
                rh + ROW_GAP, sr.track(), sr.thumb());
    }

    private static int clamp(int rowHeight) {
        return Math.max(MIN_ROW, Math.min(MAX_ROW, rowHeight));
    }
}
