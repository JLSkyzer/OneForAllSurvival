package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.client.BenchTheme;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * La saisie d'un geste du bureau : un à trois champs (nom d'un joueur avec propositions, nombre, texte), une ligne qui
 * redit en clair ce qui est saisi, puis « Confirmer » ou « Annuler ». Le serveur revérifie tout : ici on ne fait que
 * griser « Confirmer ».
 */
public final class DeskFormScreen extends DeskDialog {

    enum Kind { NAME, NUMBER, TEXT }

    record Field(String id, Component label, Kind kind, int maxLength, String initial) {}

    private static final int FIELD_H = 14;
    private static final int ROW = 28;
    private static final int SUGGESTIONS = 4;
    private static final int SUGGESTION_H = 13;
    private static final int SUGGESTIONS_ROW = 2 * (SUGGESTION_H + 2) + 2;

    private final List<Field> fields;
    @Nullable
    private final Function<Map<String, String>, Component> preview;
    private final Predicate<Map<String, String>> ready;
    private final Consumer<Map<String, String>> onConfirm;
    private final Map<String, EditBox> boxes = new LinkedHashMap<>();
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, Integer> fieldY = new LinkedHashMap<>();
    @Nullable
    private String asked;
    private int previewY;

    DeskFormScreen(TownHallScreen parent, Component title, List<Field> fields,
            @Nullable Function<Map<String, String>, Component> preview, Predicate<Map<String, String>> ready,
            Consumer<Map<String, String>> onConfirm) {
        super(parent, title);
        this.fields = fields;
        this.preview = preview;
        this.ready = ready;
        this.onConfirm = onConfirm;
        fields.forEach(f -> values.put(f.id(), f.initial()));
    }

    @Override
    protected void init() {
        int height = 24;
        for (Field field : fields) {
            height += ROW + (field.kind() == Kind.NAME ? SUGGESTIONS_ROW : 0);
        }
        height += (preview == null ? 0 : 12) + 6 + 16 + PAD;
        place(height);
        boxes.clear();
        int y = top + 24;
        EditBox first = null;
        for (Field field : fields) {
            fieldY.put(field.id(), y);
            EditBox box = new EditBox(font, left + PAD + 4, y + 14, PANEL_W - 2 * PAD - 8, FIELD_H - 5, field.label());
            box.setBordered(false);
            box.setTextColor(BenchTheme.TEXT);
            box.setMaxLength(field.maxLength());
            box.setFilter(text -> field.kind() == Kind.NUMBER ? text.chars().allMatch(c -> c >= '0' && c <= '9')
                    : text.chars().noneMatch(c -> Character.isISOControl(c) || c == '§'));
            box.setValue(values.get(field.id()));
            box.setResponder(text -> values.put(field.id(), text));
            boxes.put(field.id(), box);
            addRenderableWidget(box);
            first = first == null ? box : first;
            y += ROW + (field.kind() == Kind.NAME ? SUGGESTIONS_ROW : 0);
        }
        previewY = y + 1;
        if (first != null) {
            setInitialFocus(first);
        }
    }

    @Override
    public void tick() {
        boxes.values().forEach(EditBox::tick);
        for (Field field : fields) {
            if (field.kind() == Kind.NAME && !values.get(field.id()).equals(asked)) {
                asked = values.get(field.id());
                parent.askNames(asked);
            }
        }
        super.tick();
    }

    @Override
    protected boolean valid() {
        return ready.test(values);
    }

    @Override
    protected void accept() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
        onConfirm.accept(Map.copyOf(values));
    }

    /** Les propositions du champ nom : au plus quatre, sans le nom déjà écrit en entier. */
    private List<String> suggestions(Field field) {
        String typed = values.get(field.id()).strip();
        List<String> out = new ArrayList<>();
        for (String name : parent.knownNames()) {
            if (name.regionMatches(true, 0, typed, 0, typed.length()) && !name.equals(typed)
                    && out.size() < SUGGESTIONS) {
                out.add(name);
            }
        }
        return out;
    }

    private DeskLayout.Box suggestionBox(Field field, int index) {
        int width = (PANEL_W - 2 * PAD - 2) / 2;
        return new DeskLayout.Box("name." + index, left + PAD + (index % 2) * (width + 2),
                fieldY.get(field.id()) + ROW - 1 + (index / 2) * (SUGGESTION_H + 2), width, SUGGESTION_H);
    }

    /** Écrit dans un champ, pour les essais. */
    public void write(String id, String text) {
        EditBox box = boxes.get(id);
        if (box != null) {
            box.setValue(text);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (Field field : fields) {
                if (field.kind() != Kind.NAME) {
                    continue;
                }
                List<String> names = suggestions(field);
                for (int i = 0; i < names.size(); i++) {
                    if (suggestionBox(field, i).contains(mx, my)) {
                        click();
                        boxes.get(field.id()).setValue(names.get(i));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected void renderBody(GuiGraphics g, int mx, int my) {
        for (Field field : fields) {
            int y = fieldY.get(field.id());
            DeskDraw.fitted(g, font, field.label(), left + PAD, y + 1, PANEL_W - 2 * PAD, BenchTheme.TEXT_DIM);
            BenchTheme.well(g, left + PAD, y + 10, PANEL_W - 2 * PAD, FIELD_H);
            if (field.kind() == Kind.NAME) {
                List<String> names = suggestions(field);
                for (int i = 0; i < names.size(); i++) {
                    DeskLayout.Box box = suggestionBox(field, i);
                    DeskDraw.button(g, font, box, Component.literal(names.get(i)), box.contains(mx, my), true, false);
                }
            }
        }
        if (preview != null) {
            DeskDraw.fitted(g, font, preview.apply(values), left + PAD, previewY, PANEL_W - 2 * PAD,
                    BenchTheme.BRASS_LIGHT);
        }
    }
}
