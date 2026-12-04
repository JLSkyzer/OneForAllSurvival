package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * La feuille d'une appli du repli (lot T5, tâche 13), sans écran : une tête fixe, un corps qui défile, un pied fixe
 * (avec, s'il y en a un, un champ d'une ligne juste au-dessus de ses boutons).
 * Une appli ({@link PhoneFallbackApp}) la décrit, {@link PhoneFallbackScreen} en fait des boutons, des champs et du
 * texte aux places que {@link #place} calcule. Rien n'est jamais coupé d'un texte : il passe à la ligne et la feuille
 * défile ; seul le libellé d'un bouton qui porte une donnée libre finit par « … » (texte entier en bulle).
 */
public record PhoneFallbackSheet(List<Block> head, List<Block> body, List<List<Btn>> foot, @Nullable Field pinned) {

    public PhoneFallbackSheet(List<Block> head, List<Block> body, List<List<Btn>> foot) {
        this(head, body, foot, null);
    }

    public static final int WHITE = 0xFFFFFFFF;
    public static final int SOFT = 0xFFD8DCE4;
    public static final int RED = 0xFFFF6B6B;
    public static final int GOLD = 0xFFFFD36B;

    /** La place gardée à droite d'un champ à plusieurs lignes pour sa barre de défilement (elle finit dans la marge). */
    public static final int AREA_BAR = 4;

    /**
     * Un bouton.
     *
     * @param data le libellé porte une donnée libre (un nom, un début de note) : coupé par « … » plutôt que rétréci
     * @param lit l'onglet ou l'interrupteur en service : entouré d'un trait clair
     */
    public record Btn(String id, Component label, boolean active, boolean data, boolean lit, Runnable press) {

        public static Btn of(String id, Component label, Runnable press) {
            return new Btn(id, label, true, false, false, press);
        }

        public static Btn data(String id, Component label, Runnable press) {
            return new Btn(id, label, true, true, false, press);
        }

        public Btn active(boolean on) {
            return new Btn(id, label, on, data, lit, press);
        }

        public Btn lit(boolean on) {
            return new Btn(id, label, active, data, on, press);
        }
    }

    public sealed interface Block permits Words, Buttons, Field, Art {}

    /** Un texte, passé à la ligne (les sauts de ligne d'un texte de joueur sont gardés), centré ou non. */
    public record Words(Component text, int color, boolean centered) implements Block {}

    /** Des boutons côte à côte, à parts égales. */
    public record Buttons(List<Btn> buttons) implements Block {}

    /**
     * Un champ de saisie ; la valeur vit dans l'appli, qui la reçoit à chaque frappe.
     *
     * @param area plusieurs lignes (Entrée passe à la ligne) : le champ prend la place qui reste, {@code minHeight} au
     *     moins
     */
    public record Field(String id, String value, int max, Component hint, boolean area, boolean focus,
            Consumer<String> change) implements Block {}

    /** Un dessin de l'appli (la carte, la vignette) : {@code aspect} = hauteur sur largeur. */
    public record Art(String id, float aspect, @Nullable Runnable press) implements Block {}

    public static Words text(Component text, int color) {
        return new Words(text, color, false);
    }

    public static Words title(Component text) {
        return new Words(text, WHITE, true);
    }

    public static Words centered(Component text, int color) {
        return new Words(text, color, true);
    }

    public static Buttons row(Btn... buttons) {
        return new Buttons(List.of(buttons));
    }

    // --- Mise en page --------------------------------------------------------------------------------------------

    /** Une chose posée : une ligne de texte, un bouton, un champ ou un dessin. */
    public sealed interface Placed permits Line, Press, Input, Picture {

        Rect rect();
    }

    public record Line(Rect rect, String text, int color, boolean centered) implements Placed {}

    public record Press(Rect rect, Btn button) implements Placed {}

    public record Input(Rect rect, Field field) implements Placed {}

    public record Picture(Rect rect, Art art) implements Placed {}

    /**
     * @param body la zone qui défile
     * @param rowStep le pas d'un cran de molette
     */
    public record Layout(List<Placed> placed, Rect body, int scroll, int maxScroll, int rowStep, @Nullable Rect track,
            @Nullable Rect thumb) {}

    /** La feuille posée avec son corps à {@code fromEnd} de sa fin. */
    public Layout placeFromEnd(Rect inner, int lineHeight, ToIntFunction<String> width, int fromEnd) {
        int end = place(inner, lineHeight, width, Integer.MAX_VALUE).maxScroll();
        return place(inner, lineHeight, width, end - fromEnd);
    }

    /**
     * La feuille posée dans {@code inner} : la tête en haut, le pied en bas, le corps entre les deux, défilé de
     * {@code scroll} (ramené dans ses bornes). Une chose du corps qui ne tient pas entière dans la zone n'est pas posée.
     */
    public Layout place(Rect inner, int lineHeight, ToIntFunction<String> width, int scroll) {
        int rh = PhoneFallbackLayout.simRow(lineHeight);
        int gap = PhoneFallbackLayout.ROW_GAP;
        List<Placed> out = new ArrayList<>();
        int footHeight = (foot.size() + (pinned == null ? 0 : 1)) * (rh + gap);
        int bottom = inner.y() + inner.height();
        int y = bottom - footHeight + gap;
        if (pinned != null) {
            out.add(new Input(new Rect(inner.x(), y, inner.width(), rh), pinned));
            y += rh + gap;
        }
        for (List<Btn> buttons : foot) {
            side(out, buttons, inner, y, rh);
            y += rh + gap;
        }
        int top = inner.y();
        for (Block block : head) {
            List<Placed> pieces = pieces(block, inner, lineHeight, rh, width, 0);
            for (Placed p : pieces) {
                out.add(moved(p, top));
            }
            top += height(pieces) + gap;
        }
        int areaHeight = Math.max(0, bottom - footHeight - top);
        Rect area = new Rect(inner.x(), top, inner.width(), areaHeight);
        // Le corps d'abord à plat, depuis 0 ; un champ à plusieurs lignes prend ce que les autres lui laissent.
        int fixed = 0;
        for (Block block : body) {
            if (!(block instanceof Field f && f.area())) {
                fixed += height(pieces(block, inner, lineHeight, rh, width, areaHeight)) + gap;
            } else {
                fixed += gap + counter(lineHeight);
            }
        }
        int room = areaHeight - fixed;
        List<Placed> flat = new ArrayList<>();
        int at = 0;
        for (Block block : body) {
            List<Placed> pieces = block instanceof Field f && f.area()
                    ? List.of(new Input(new Rect(inner.x(), 0, inner.width() - AREA_BAR,
                            Math.min(areaHeight - counter(lineHeight), Math.max(3 * rh, room))), f))
                    : pieces(block, inner, lineHeight, rh, width, areaHeight);
            for (Placed p : pieces) {
                flat.add(moved(p, at));
            }
            at += height(pieces) + under(block, lineHeight) + gap;
        }
        int total = Math.max(0, at - gap);
        int maxScroll = Math.max(0, total - areaHeight);
        int shown = Math.max(0, Math.min(maxScroll, scroll));
        for (Placed p : flat) {
            Rect r = p.rect();
            int below = p instanceof Input i && i.field().area() ? counter(lineHeight) : 0;
            if (r.y() - shown >= 0 && r.y() - shown + r.height() + below <= areaHeight) {
                out.add(moved(p, top - shown));
            }
        }
        Rect track = null;
        Rect thumb = null;
        if (maxScroll > 0 && areaHeight > 0) {
            track = new Rect(inner.x() + inner.width() + PhoneFallbackLayout.SIM_SCROLL_GAP, top,
                    PhoneFallbackLayout.SIM_SCROLL_W, areaHeight);
            int thumbHeight = Math.min(areaHeight, Math.max(6, areaHeight * areaHeight / (areaHeight + maxScroll)));
            thumb = new Rect(track.x(), top + (int) ((long) (areaHeight - thumbHeight) * shown / maxScroll),
                    track.width(), thumbHeight);
        }
        return new Layout(Collections.unmodifiableList(out), area, shown, maxScroll, rh + gap, track, thumb);
    }

    /** La place, sous un champ à plusieurs lignes, du compte de caractères que le jeu y écrit. */
    static int counter(int lineHeight) {
        return lineHeight + 4;
    }

    private static int under(Block block, int lineHeight) {
        return block instanceof Field f && f.area() ? counter(lineHeight) : 0;
    }

    /** Les choses d'un bloc, à partir de y = 0. */
    private static List<Placed> pieces(Block block, Rect inner, int lineHeight, int rh, ToIntFunction<String> width,
            int areaHeight) {
        List<Placed> out = new ArrayList<>();
        if (block instanceof Words w) {
            int y = 0;
            for (String line : lines(w.text().getString(), inner.width(), width)) {
                out.add(new Line(new Rect(inner.x(), y, inner.width(), lineHeight), line, w.color(), w.centered()));
                y += lineHeight + 1;
            }
        } else if (block instanceof Buttons b) {
            side(out, b.buttons(), inner, 0, rh);
        } else if (block instanceof Field f) {
            int h = f.area() ? 3 * rh : rh;
            out.add(new Input(new Rect(inner.x(), 0, f.area() ? inner.width() - AREA_BAR : inner.width(), h), f));
        } else if (block instanceof Art a) {
            int h = Math.round(inner.width() * a.aspect());
            if (areaHeight > 0) {
                h = Math.min(h, areaHeight);
            }
            out.add(new Picture(new Rect(inner.x(), 0, inner.width(), h), a));
        }
        return out;
    }

    private static void side(List<Placed> out, List<Btn> buttons, Rect inner, int y, int rh) {
        int n = buttons.size();
        if (n == 0) {
            return;
        }
        int gap = PhoneFallbackLayout.ROW_GAP;
        int each = (inner.width() - (n - 1) * gap) / n;
        for (int i = 0; i < n; i++) {
            int x = inner.x() + i * (each + gap);
            int w = i == n - 1 ? inner.x() + inner.width() - x : each;
            out.add(new Press(new Rect(x, y, w, rh), buttons.get(i)));
        }
    }

    private static int height(List<Placed> pieces) {
        int h = 0;
        for (Placed p : pieces) {
            h = Math.max(h, p.rect().y() + p.rect().height());
        }
        return h;
    }

    private static Placed moved(Placed p, int dy) {
        Rect r = p.rect();
        Rect to = new Rect(r.x(), r.y() + dy, r.width(), r.height());
        if (p instanceof Line l) {
            return new Line(to, l.text(), l.color(), l.centered());
        }
        if (p instanceof Press b) {
            return new Press(to, b.button());
        }
        if (p instanceof Input i) {
            return new Input(to, i.field());
        }
        return new Picture(to, ((Picture) p).art());
    }

    /**
     * Un texte entier passé à la ligne : les sauts de ligne gardés, coupé entre les mots, un mot plus long qu'une ligne
     * coupé entre deux caractères. Rien n'est perdu ni remplacé par « … ».
     */
    public static List<String> lines(String text, int room, ToIntFunction<String> width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : (text == null ? "" : text).split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                if (word.isEmpty()) {
                    continue;
                }
                if (line.length() > 0 && width.applyAsInt(line + " " + word) <= room) {
                    line.append(' ').append(word);
                    continue;
                }
                if (line.length() > 0) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                int from = 0;
                while (from < word.length()) {
                    int next = word.offsetByCodePoints(from, 1);
                    if (line.length() > 0 && width.applyAsInt(line + word.substring(from, next)) > room) {
                        out.add(line.toString());
                        line.setLength(0);
                    }
                    line.append(word, from, next);
                    from = next;
                }
            }
            out.add(line.toString());
        }
        return out;
    }
}
