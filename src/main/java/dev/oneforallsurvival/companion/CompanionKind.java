package dev.oneforallsurvival.companion;

import java.util.Locale;
import java.util.Optional;

/**
 * Les quatre compagnons du serveur : des personnages animés qui suivent leur joueur, sans rien attaquer. Le nom est
 * l'identifiant de la commande {@code /compagnon} et du dossier de modèle ({@code compagnons/<id>.bin}).
 */
public enum CompanionKind {
    RUDEUS("rudeus", "Rudeus", 1.55F, 0.55F),
    ROXY("roxy", "Roxy", 1.62F, 0.55F),
    SYLPHIETTE("sylphiette", "Sylphiette", 1.55F, 0.55F),
    ANYA("anya", "Anya", 1.05F, 0.5F);

    private final String id;
    private final String displayName;
    private final float height;
    private final float width;

    CompanionKind(String id, String displayName, float height, float width) {
        this.id = id;
        this.displayName = displayName;
        this.height = height;
        this.width = width;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** Taille du personnage en blocs : celle de son modèle, et de sa boîte de collision. */
    public float height() {
        return height;
    }

    public float width() {
        return width;
    }

    public static Optional<CompanionKind> byId(String id) {
        if (id == null) {
            return Optional.empty();
        }
        String wanted = id.toLowerCase(Locale.ROOT);
        for (CompanionKind kind : values()) {
            if (kind.id.equals(wanted)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    /** Pour une valeur lue sur le disque ou le réseau : hors bornes, on retombe sur le premier. */
    public static CompanionKind byOrdinal(int ordinal) {
        CompanionKind[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : all[0];
    }
}
