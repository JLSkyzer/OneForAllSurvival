package dev.oneforallsurvival.police.alarm;

import dev.oneforallsurvival.police.alert.AlertRules;
import javax.annotation.Nullable;

/**
 * Les règles pures du transmetteur d'alarme (cahier du policier, feature 65 ; lot P5, tâche 4) : il ne sonne que sous
 * courant, une seule fois par front montant du signal, et pas plus d'une fois par délai. Son nom est celui que son
 * propriétaire lui a donné, sinon le nom du propriétaire. Aucun monde ici : {@link AlarmTransmitterBlockEntity} s'en sert.
 */
public final class AlarmRules {

    private AlarmRules() {}

    /** Un signal qui arrive est un front montant si le bloc n'était pas déjà déclenché. */
    public static boolean risingEdge(boolean wasTriggered, boolean signal) {
        return signal && !wasTriggered;
    }

    /**
     * Le transmetteur sonne-t-il ? Il lui faut du courant (« sans courant, il est muet »), et le délai depuis sa dernière
     * alerte doit être écoulé ({@code lastRing} négatif : jamais sonné).
     */
    public static boolean mayRing(boolean powered, long lastRing, long now, long cooldownTicks) {
        return powered && AlertRules.mayCall(lastRing, now, cooldownTicks);
    }

    /** Le nom sous lequel l'alerte arrive : l'étiquette si elle existe, sinon le propriétaire, sinon « ? ». */
    public static String displayName(@Nullable String label, @Nullable String ownerName) {
        String name = AlertRules.cleanLabel(label, AlertRules.MAX_LABEL);
        if (!name.isEmpty()) {
            return name;
        }
        name = AlertRules.cleanLabel(ownerName, AlertRules.MAX_LABEL);
        return name.isEmpty() ? "?" : name;
    }
}
