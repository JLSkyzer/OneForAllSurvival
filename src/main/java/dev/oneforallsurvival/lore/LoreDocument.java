package dev.oneforallsurvival.lore;

import java.util.Locale;

/**
 * Un document de lore du manifeste. {@code path} est relatif à {@code html/} (par exemple
 * {@code lore/mathis_delcourt/mat-004.html}) ; {@code shape} est la famille de forme du catalogue (le modèle 3D de chaque
 * document est propre à son identifiant, voir {@code tools/gen_models_lore.py}).
 */
public record LoreDocument(String id, String title, String category, String path, LoreShape shape, LoreFileKind kind) {

    /** L'adresse de la page, servie par le schéma {@code mod://} de MCEF. */
    public String url() {
        return "mod://oneforallsurvival/" + path;
    }

    /** Le nom du bloc et de l'objet : {@code lore_mat_001} pour {@code MAT-001}. */
    public String registryName() {
        return "lore_" + id.toLowerCase(Locale.ROOT).replace('-', '_');
    }
}
