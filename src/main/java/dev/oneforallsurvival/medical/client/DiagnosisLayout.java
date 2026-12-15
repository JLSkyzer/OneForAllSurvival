package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Row;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;

/**
 * Le texte de la fiche du stéthoscope (lot M2, tâche 7), pur : le nom d'un effet avec son niveau et son temps, et la
 * liste des effets rangée en lignes qui tiennent dans une largeur donnée (testée sans le jeu, {@code DiagnosisLayoutTest}).
 * La silhouette et les lignes des parties sont celles de {@link CareScreenLayout}.
 */
public final class DiagnosisLayout {

    public static final String KEY_TITLE = "screen.oneforallsurvival.diagnosis.title";
    public static final String KEY_PATIENT = "screen.oneforallsurvival.diagnosis.patient";
    public static final String KEY_SELF = "screen.oneforallsurvival.diagnosis.self";
    public static final String KEY_DOWNED = "screen.oneforallsurvival.diagnosis.state.downed";
    public static final String KEY_WOUNDED = "screen.oneforallsurvival.diagnosis.state.wounded";
    public static final String KEY_FINE = "screen.oneforallsurvival.diagnosis.state.fine";
    public static final String KEY_INJURED = "screen.oneforallsurvival.diagnosis.state.injured";
    public static final String KEY_CONVALESCENCE = "screen.oneforallsurvival.diagnosis.convalescence";
    public static final String KEY_NO_CONVALESCENCE = "screen.oneforallsurvival.diagnosis.no_convalescence";
    public static final String KEY_EFFECTS = "screen.oneforallsurvival.diagnosis.effects";
    public static final String KEY_NO_EFFECTS = "screen.oneforallsurvival.diagnosis.no_effects";
    public static final String KEY_CLOSE = "screen.oneforallsurvival.diagnosis.close";

    /** « Dernier coup : tranchante (3:05) » : la nature du dernier coup reçu (lot P4). */
    public static final String KEY_BLOW = "screen.oneforallsurvival.diagnosis.blow";
    public static final String NATURE = "oneforallsurvival.wound_nature.";
    public static final String KEY_HOVER = "screen.oneforallsurvival.diagnosis.hover";
    /** Racine des libellés courts (dans la ligne) et longs (dans l'infobulle) d'une blessure. */
    public static final String SHORT = "screen.oneforallsurvival.diagnosis.wound.";
    public static final String LONG = "screen.oneforallsurvival.diagnosis.detail.";

    /** Largeur de la vie en cœurs, et écart avant les blessures. */
    public static final int HEARTS_WIDTH = 34;
    /** Écart entre l'icône et son texte, puis entre deux blessures d'une ligne. */
    public static final int ICON_GAP = 2;
    public static final int WOUND_GAP = 5;

    private static final String SEPARATOR = ", ";

    /** L'état d'un patient debout : « Blessé » (l'effet), des blessures à soigner, ou rien. */
    public static String stateKey(boolean wounded, boolean hasWounds) {
        return wounded ? KEY_WOUNDED : hasWounds ? KEY_INJURED : KEY_FINE;
    }

    /** La vie en cœurs : à la place de la barre (la silhouette dit déjà la vie par sa couleur). */
    public static Box hearts(Row row) {
        return new Box(row.bar().x(), row.status().y(), HEARTS_WIDTH, row.status().h());
    }

    /** La place des blessures : le reste de la ligne. */
    public static Box wounds(Row row) {
        int x = row.bar().x() + HEARTS_WIDTH + 2;
        return new Box(x, row.status().y(), row.zone().x() + row.zone().w() - 2 - x, row.status().h());
    }

    /** Vrai si les blessures d'une partie tiennent avec leurs mots ; sinon la ligne n'en montre que les icônes. */
    public static boolean fits(List<Integer> labelWidths, int iconWidth, int width) {
        int total = labelWidths.stream().mapToInt(w -> iconWidth + ICON_GAP + w).sum()
                + Math.max(0, labelWidths.size() - 1) * WOUND_GAP;
        return total <= width;
    }

    /** Fracture que l'œil ne voit pas, pas encore immobilisée : le médecin la lit « à confirmer » (cahier, 40). */
    public static boolean suspected(WoundLine w) {
        return w.kind() == WoundKind.FRACTURE && (w.state() & FractureRules.HIDDEN) != 0
                && (w.state() & (FractureRules.SPLINTED | FractureRules.CAST)) == 0;
    }

    private static boolean tourniquet(WoundLine w) {
        return (w.state() & BleedingRules.TOURNIQUET) != 0;
    }

    private static InfectionRules.Stage stage(WoundLine w) {
        InfectionRules.Stage[] stages = InfectionRules.Stage.values();
        return stages[Math.min(w.state(), stages.length - 1)];
    }

    /** Le mot de la ligne, à côté de l'icône. */
    public static Component shortLabel(WoundLine w) {
        return switch (w.kind()) {
            case BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL -> Component.translatable(SHORT
                    + (tourniquet(w) ? "tourniquet" : w.kind().name().toLowerCase(Locale.ROOT)));
            case FRACTURE -> {
                if ((w.state() & FractureRules.CAST) != 0) {
                    yield Component.translatable(SHORT + "cast", clock(w.seconds()));
                }
                String key = (w.state() & FractureRules.SPLINTED) != 0 ? "splint"
                        : (w.state() & FractureRules.OPEN) != 0 ? "open"
                                : suspected(w) ? "suspected" : "fracture";
                yield Component.translatable(SHORT + key);
            }
            case INFECTION -> Component.translatable(SHORT + "infection_" + stage(w).name().toLowerCase(Locale.ROOT));
        };
    }

    /** Les phrases de l'infobulle : ce qu'est la blessure, ce qui la tient, les doses comptées. */
    public static List<Component> longLabels(WoundLine w) {
        List<Component> out = new ArrayList<>();
        switch (w.kind()) {
            case BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL -> {
                out.add(Component.translatable(LONG + w.kind().name().toLowerCase(Locale.ROOT)));
                if (tourniquet(w)) {
                    out.add(Component.translatable(LONG + "tourniquet"));
                } else if ((w.state() & BleedingRules.SLOWED) != 0) {
                    out.add(Component.translatable(LONG + "slowed"));
                }
            }
            case FRACTURE -> {
                boolean open = (w.state() & FractureRules.OPEN) != 0;
                out.add(Component.translatable(LONG + (open ? "fracture_open"
                        : (w.state() & FractureRules.HIDDEN) != 0 ? "fracture_suspected" : "fracture")));
                if ((w.state() & FractureRules.CAST) != 0) {
                    out.add(Component.translatable(LONG + "cast", clock(w.seconds())));
                } else if ((w.state() & FractureRules.SPLINTED) != 0) {
                    out.add(Component.translatable(LONG + "splint"));
                }
                if (w.doses() > 0) {
                    out.add(Component.translatable(LONG + "corticoid", w.doses()));
                }
            }
            case INFECTION -> {
                out.add(Component.translatable(LONG + "infection_" + stage(w).name().toLowerCase(Locale.ROOT)));
                if (stage(w) != InfectionRules.Stage.SEVERE) {
                    out.add(Component.translatable(LONG + "antibiotic", w.doses(), w.needed()));
                }
            }
        }
        return out;
    }

    private DiagnosisLayout() {}

    /** Un temps en secondes : « m:ss » (comme le temps de l'écran à terre). */
    public static String clock(int seconds) {
        int s = Math.max(0, seconds);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    /** « Vitesse 2 (1:30) » : le niveau n'est dit qu'à partir du deuxième, la durée seulement si l'effet a une fin. */
    public static String effect(String name, EffectLine line) {
        StringBuilder out = new StringBuilder(name);
        if (line.amplifier() > 0) {
            out.append(' ').append(line.amplifier() + 1);
        }
        if (line.seconds() >= 0) {
            out.append(" (").append(clock(line.seconds())).append(')');
        }
        return out.toString();
    }

    /**
     * Les effets rangés en {@code maxLines} lignes de {@code width} pixels au plus ; la première commence par
     * {@code prefix}. Ce qui ne tient pas est remplacé par « +N » en fin de dernière ligne (jamais coupé en deux).
     */
    public static List<String> effectLines(String prefix, List<String> entries, int width, int maxLines,
            ToIntFunction<String> font) {
        List<String> lines = new ArrayList<>();
        List<String> current = new ArrayList<>();
        int used = 0;
        for (String entry : entries) {
            String candidate = join(prefix, lines.isEmpty(), current, entry);
            if (font.applyAsInt(candidate) <= width || current.isEmpty() && lines.size() == maxLines - 1) {
                current.add(entry);
                used++;
                continue;
            }
            if (lines.size() == maxLines - 1) {
                break;
            }
            if (current.isEmpty()) {
                // Un seul effet plus large que la ligne : coupé par « … » au lieu de rester illisible.
                current.add(CareScreenLayout.cut(entry, width - prefixWidth(prefix, lines.isEmpty(), font), font));
                used++;
                lines.add(join(prefix, lines.isEmpty(), current, null));
                current = new ArrayList<>();
                continue;
            }
            lines.add(join(prefix, lines.isEmpty(), current, null));
            current = new ArrayList<>();
            current.add(entry);
            used++;
        }
        int rest = entries.size() - used;
        if (rest > 0) {
            String more = " +" + rest;
            while (current.size() > 1 && font.applyAsInt(join(prefix, lines.isEmpty(), current, null) + more) > width) {
                current.remove(current.size() - 1);
                rest++;
                more = " +" + rest;
            }
            lines.add(join(prefix, lines.isEmpty(), current, null) + more);
        } else if (!current.isEmpty() || lines.isEmpty()) {
            lines.add(join(prefix, lines.isEmpty(), current, null));
        }
        return lines;
    }

    private static int prefixWidth(String prefix, boolean first, ToIntFunction<String> font) {
        return first ? font.applyAsInt(prefix) : 0;
    }

    private static String join(String prefix, boolean first, List<String> current, String extra) {
        StringBuilder out = new StringBuilder(first ? prefix : "");
        boolean any = false;
        for (String e : current) {
            out.append(any ? SEPARATOR : "").append(e);
            any = true;
        }
        if (extra != null) {
            out.append(any ? SEPARATOR : "").append(extra);
        }
        return out.toString();
    }
}
