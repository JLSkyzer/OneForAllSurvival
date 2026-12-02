package dev.oneforallsurvival.phone.photo;

import java.util.UUID;

/**
 * Ce qu'une galerie ou un message garde d'une photo : son identifiant et sa date, jamais l'image ni son auteur. L'image
 * se demande à part, sous contrôle de droit.
 */
public record PhotoRef(UUID id, long atMillis, boolean selfie) {}
