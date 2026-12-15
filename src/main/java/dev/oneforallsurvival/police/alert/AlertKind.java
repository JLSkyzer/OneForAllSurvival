package dev.oneforallsurvival.police.alert;

import dev.oneforallsurvival.phone.social.PacketBounds;

/**
 * Ce qui a donné l'alerte (lot P5) : un sifflet, un transmetteur d'alarme, ou un appel d'urgence du téléphone (17 et 15).
 * Seule l'ordre est envoyé aux clients : les ajouts se font à la fin.
 */
public enum AlertKind {
    WHISTLE("whistle"),
    ALARM("alarm"),
    EMERGENCY("emergency");

    private final String key;

    AlertKind(String key) {
        this.key = key;
    }

    /** Le suffixe des clés de langue. */
    public String key() {
        return key;
    }

    /** Le type de ce rang, ou une erreur de lecture pour un paquet forgé. */
    public static AlertKind byOrdinal(int ordinal) {
        return PacketBounds.pick(values(), ordinal, "type d'alerte");
    }
}
