package dev.oneforallsurvival.police;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.NameVisibility;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Où un geste de police s'écrit : toujours une ligne au journal (que lit l'équipe, avec les vrais noms), et, quand il
 * porte sur une personne, une ligne à son casier, sauf si elle cache son nom (cagoule) : rien n'entre au casier réel d'un
 * masqué (règle du lot P1, question 4).
 */
final class PoliceLog {

    private PoliceLog() {}

    static void gesture(ServerPlayer author, @Nullable ServerPlayer target, PoliceAction action, String detail) {
        PoliceJournal.record(author, target, action, detail);
        if (target != null && !NameVisibility.hidesName(target)) {
            CriminalRecords.get(author.server).add(target.getUUID(), new CriminalRecords.Line(0L, EconomyClock.now(),
                    action, author.getUUID(), author.getGameProfile().getName(), detail));
        }
    }

    /** Le nom d'une personne tel que le policier le lit : « Inconnu masqué » sous cagoule. */
    static Component visibleName(ServerPlayer target) {
        return NameVisibility.hidesName(target) ? NameVisibility.maskedName() : target.getDisplayName();
    }
}
