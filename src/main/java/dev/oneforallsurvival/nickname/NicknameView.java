package dev.oneforallsurvival.nickname;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ce que le <b>client</b> sait des surnoms : la copie, envoyée par le serveur, des surnoms de tous les joueurs
 * connectés. Elle sert à {@code PlayerEvent.NameFormat} côté client (la plaque de nom suit {@code getDisplayName}). Vide
 * sur un serveur dédié, jamais lue côté serveur.
 */
public final class NicknameView {

    private static final Map<UUID, String> CLIENT = new ConcurrentHashMap<>();

    private NicknameView() {}

    public static Optional<String> nickname(UUID player) {
        return Optional.ofNullable(CLIENT.get(player));
    }

    /** Applique une mise à jour : un texte vide retire le surnom. {@code full} remplace tout. */
    public static void apply(boolean full, Map<UUID, String> entries) {
        if (full) {
            CLIENT.clear();
        }
        entries.forEach((id, nick) -> {
            if (nick.isEmpty()) {
                CLIENT.remove(id);
            } else {
                CLIENT.put(id, nick);
            }
        });
    }

    public static void clear() {
        CLIENT.clear();
    }
}
