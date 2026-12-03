package dev.oneforallsurvival.phone.echo;

import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Une publication d'Écho (lot T5, tâche 2), telle que le serveur la garde. Le compte Écho est le joueur : {@code author}
 * et {@code authorName} sont l'auteur réel, même pour une publication officielle (« Mairie » : seul le journal de
 * modération et l'auteur le savent). Un client ne reçoit jamais ces deux champs ({@link EchoView}).
 *
 * <p>Les « j'aime » vivent à part, dans {@link EchoBook}. Aucun texte, aucun nom ni aucun identifiant entier dans un
 * {@code toString}.
 *
 * @param official publiée au nom du compte « Mairie »
 * @param photo la photo de la galerie citée, ou nul (perdue si l'équipe retire la photo)
 * @param hasThumb la vignette de la photo est faite et gardée
 * @param at l'instant de la publication (millisecondes, {@code EconomyClock.now()}), jamais négatif
 * @param mentions les joueurs connus mentionnés dans le texte (l'auteur n'en fait pas partie)
 * @param removed retirée par l'équipe : n'apparaît plus nulle part
 */
public record EchoPost(UUID id, UUID author, String authorName, boolean official, String text, @Nullable UUID photo,
        boolean hasThumb, long at, List<UUID> mentions, boolean removed) {

    /** Longueur du nom gardé : celle d'un nom de joueur, avec de la marge. */
    public static final int MAX_NAME = 64;

    public EchoPost {
        if (id == null || author == null) {
            throw new IllegalArgumentException("publication incomplète");
        }
        authorName = authorName == null ? "" : authorName.length() > MAX_NAME ? authorName.substring(0, MAX_NAME) : authorName;
        text = text == null ? "" : text;
        at = Math.max(0L, at);
        mentions = mentions == null ? List.of() : List.copyOf(mentions);
        hasThumb = hasThumb && photo != null;
    }

    public EchoPost withPhoto(@Nullable UUID newPhoto, boolean newHasThumb) {
        return new EchoPost(id, author, authorName, official, text, newPhoto, newHasThumb, at, mentions, removed);
    }

    public EchoPost withRemoved(boolean isRemoved) {
        return new EchoPost(id, author, authorName, official, text, photo, hasThumb, at, mentions, isRemoved);
    }

    /** Ni le texte, ni l'auteur, ni un identifiant entier : les huit premiers caractères de l'identifiant. */
    @Override
    public String toString() {
        return "EchoPost[" + id.toString().substring(0, 8) + "]";
    }
}
