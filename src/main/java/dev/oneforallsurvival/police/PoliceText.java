package dev.oneforallsurvival.police;

import dev.oneforallsurvival.identity.NameVisibility;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Une ligne gardée telle que la lit un joueur : le registre note l'identifiant des objets ({@code 3 × minecraft:iron_ingot}),
 * l'affichage donne leur nom, traduit chez celui qui lit.
 */
final class PoliceText {

    /** Un identifiant n'est reconnu qu'après « × », la forme que le mod écrit lui-même. */
    static final Pattern ITEM = Pattern.compile("× ([a-z0-9_.-]+:[a-z0-9_./-]+)");

    private PoliceText() {}

    /** Le détail d'une ligne : une note telle qu'écrite, une saisie ou un scellé avec le nom de l'objet. */
    static Component detail(PoliceAction action, String text) {
        if (action == PoliceAction.RECORD_NOTE) {
            return Component.translatable("command.oneforallsurvival.police.record.note", text);
        }
        if (action != PoliceAction.CONFISCATE && action != PoliceAction.SEAL) {
            return Component.literal(text);
        }
        MutableComponent out = Component.empty();
        Matcher m = ITEM.matcher(text);
        int done = 0;
        while (m.find()) {
            ResourceLocation id = ResourceLocation.tryParse(m.group(1));
            if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) {
                continue;
            }
            out.append(text.substring(done, m.start(1))).append(ForgeRegistries.ITEMS.getValue(id).getDescription());
            done = m.end(1);
        }
        return out.append(text.substring(done));
    }

    /** L'auteur d'une ligne du casier : « Inconnu masqué » s'il l'a écrite sous cagoule. */
    /** Une peine finie d'elle-même (purgée, mort, cellule disparue) : son « auteur » est le détenu, on ne le nomme pas. */
    static boolean endedByItself(CriminalRecords.Line line, String subject) {
        return line.action() == PoliceAction.JAIL_END && line.authorName().equals(subject);
    }

    static Component author(CriminalRecords.Line line) {
        return line.authorName().isEmpty() ? NameVisibility.maskedName() : Component.literal(line.authorName());
    }
}
