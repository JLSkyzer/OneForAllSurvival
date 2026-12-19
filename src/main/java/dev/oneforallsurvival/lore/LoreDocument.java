package dev.oneforallsurvival.lore;

/**
 * Un document de lore du manifeste. {@code path} est relatif à {@code html/} (par exemple
 * {@code lore/mathis_delcourt/mat-004.html}) ; {@code shape} est la forme posée par défaut.
 */
public record LoreDocument(String id, String title, String category, String path, LoreShape shape, LoreFileKind kind) {

    /** L'adresse de la page, servie par le schéma {@code mod://} de MCEF. */
    public String url() {
        return "mod://oneforallsurvival/" + path;
    }
}
