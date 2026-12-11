package dev.oneforallsurvival.police;

import dev.oneforallsurvival.identity.NameVisibility;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Où un geste de police s'écrit : toujours une ligne au journal (que lit l'équipe, avec les vrais noms), et, quand il
 * porte sur une personne, une ligne à son casier ({@link CriminalRecords#noteAbout} : rien pour un masqué, et un auteur
 * masqué n'y est pas nommé).
 */
public final class PoliceLog {

    private PoliceLog() {}

    public static void gesture(ServerPlayer author, @Nullable ServerPlayer target, PoliceAction action, String detail) {
        PoliceJournal.record(author, target, action, detail);
        if (target != null) {
            CriminalRecords.noteAbout(target, action, author, detail);
        }
    }

    /** Le nom d'une personne tel que le policier le lit : « Inconnu masqué » sous cagoule. */
    public static Component visibleName(ServerPlayer target) {
        return NameVisibility.hidesName(target) ? NameVisibility.maskedName() : target.getDisplayName();
    }
}
