package dev.oneforallsurvival.mobs;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * La règle pure des mobs interdits : une liste d'identifiants {@code namespace:id}. Un identifiant d'un mod absent ne
 * correspond à aucune entité du jeu : il est simplement sans effet. Une liste vide n'interdit rien.
 */
public final class ForbiddenMobs {

    /**
     * Par défaut : le fantôme (phantom) et le « Vampire Biter » d'Enemy Expansion, une chauve-souris géante aux
     * grandes oreilles (classe qui étend la chauve-souris vanilla), que les joueurs prennent pour des souris géantes.
     */
    public static final List<String> DEFAULTS = List.of("minecraft:phantom", "enemyexpansion:vampbiter");

    private ForbiddenMobs() {}

    /** Normalise la liste du fichier : minuscules, espaces retirés, ids sans « : » complétés par {@code minecraft}. */
    public static Set<String> parse(List<? extends String> raw) {
        Set<String> out = new HashSet<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw) {
            if (s == null) {
                continue;
            }
            String id = s.trim().toLowerCase(Locale.ROOT);
            if (id.isEmpty()) {
                continue;
            }
            out.add(id.indexOf(':') < 0 ? "minecraft:" + id : id);
        }
        return out;
    }

    public static boolean isForbidden(Set<String> forbidden, String entityId) {
        return entityId != null && forbidden.contains(entityId);
    }
}
