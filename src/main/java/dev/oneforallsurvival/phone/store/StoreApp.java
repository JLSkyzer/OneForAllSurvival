package dev.oneforallsurvival.phone.store;

import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;

/**
 * Les applis que l'App Store connaît, fixées par le code (lot T5) : l'équipe publie ou retire une appli du catalogue, elle
 * n'en invente pas. L'identifiant ({@link #id()}) est ce que la page et les paquets portent ; il se compare en
 * {@link Locale#ROOT}. Une appli s'ajoute toujours à la fin : son rang voyage dans les paquets.
 */
public enum StoreApp {
    /** Petites annonces. */
    ADS("annonces", "annonces"),
    /** Carte des antennes captées. */
    MAP("carte", "carte"),
    /** Notes liées au téléphone. */
    NOTES("notes", "notes"),
    /**
     * La mairie (lot Maire M4) : posée d'office sur le téléphone du maire, et publiée par l'équipe, en lecture, pour les
     * autres. Seule appli qui peut être gratuite.
     */
    MAIRIE("mairie", "mairie");

    /** Longueur au plus d'un identifiant d'appli lu dans un paquet : au-delà, il n'est pas même comparé. */
    public static final int MAX_ID_LENGTH = 16;

    private final String id;
    private final String icon;

    StoreApp(String id, String icon) {
        this.id = id;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    /** Le nom de l'icône côté page et repli. */
    public String icon() {
        return icon;
    }

    /** Clé de langue du nom de l'appli. */
    public String langKey() {
        return "phone.oneforallsurvival.store.app." + id;
    }

    /** L'appli de cet identifiant ; vide si l'identifiant est nul, trop long, mal formé ou inconnu (même réponse). */
    public static Optional<StoreApp> fromId(@Nullable String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_ID_LENGTH) {
            return Optional.empty();
        }
        String key = raw.toLowerCase(Locale.ROOT);
        for (StoreApp app : values()) {
            if (app.id.equals(key)) {
                return Optional.of(app);
            }
        }
        return Optional.empty();
    }
}
