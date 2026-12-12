package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Ce qu'un cliché de radiographie porte (lot M5, tâche 4) : le nom affiché du patient (vide s'il cachait son visage),
 * le jour du monde et la date réelle, et les marques par partie du corps. Rien d'autre : aucun identifiant de joueur,
 * le cliché se lit sans lui. Tout est dans la pile ({@code stack.getTag()}, clé {@value #ROOT}).
 *
 * @param patientName le nom affiché au moment du cliché ; vide pour un patient masqué
 * @param dayTime     l'heure du monde (le jour s'en déduit)
 * @param epochMillis la date réelle du cliché
 * @param marks       les marques, rangées par partie du corps
 */
public record ClicheData(String patientName, long dayTime, long epochMillis, List<Mark> marks) {

    public static final String ROOT = "cliche";
    /** Plafond de lecture : une pile forgée ne fait pas ramer l'infobulle (huit parties, une marque chacune). */
    static final int MAX_MARKS = 16;

    public ClicheData {
        patientName = patientName == null ? "" : patientName;
        marks = List.copyOf(marks);
    }

    /** Le cliché porté par cette pile, vide pour un cliché vierge ou une pile d'un autre objet. */
    public static Optional<ClicheData> of(ItemStack stack) {
        CompoundTag root = stack.getTag();
        if (root == null || !root.contains(ROOT, Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        CompoundTag tag = root.getCompound(ROOT);
        List<Mark> marks = new ArrayList<>();
        for (Tag raw : tag.getList("marks", Tag.TAG_COMPOUND)) {
            CompoundTag mark = (CompoundTag) raw;
            Kind kind = kindOf(mark.getString("k"));
            if (kind == null || mark.getString("p").isEmpty() || marks.size() >= MAX_MARKS) {
                continue;
            }
            marks.add(new Mark(mark.getString("p"), kind, mark.getBoolean("h")));
        }
        return Optional.of(new ClicheData(tag.getString("name"), tag.getLong("day"), tag.getLong("date"), marks));
    }

    /** Écrit ce cliché dans la pile (remplace ce qu'elle portait). */
    public void writeTo(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", patientName);
        tag.putLong("day", dayTime);
        tag.putLong("date", epochMillis);
        ListTag list = new ListTag();
        for (Mark mark : marks) {
            CompoundTag entry = new CompoundTag();
            entry.putString("p", mark.part());
            entry.putString("k", mark.kind().name());
            entry.putBoolean("h", mark.hidden());
            list.add(entry);
        }
        tag.put("marks", list);
        stack.getOrCreateTag().put(ROOT, tag);
    }

    private static Kind kindOf(String name) {
        for (Kind kind : Kind.values()) {
            if (kind.name().equals(name)) {
                return kind;
            }
        }
        return null;
    }
}
