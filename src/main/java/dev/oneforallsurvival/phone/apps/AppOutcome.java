package dev.oneforallsurvival.phone.apps;

/** L'issue d'un geste des applis Annonces, Carte et Notes (lot T5, tâche 7). */
public enum AppOutcome {
    OK,
    /** Pas de session ouverte de ce numéro, téléphone plus en main, ou joueur simulé. */
    NO_SESSION,
    /** Le téléphone de la session est verrouillé. */
    LOCKED,
    /** Le téléphone n'a plus de batterie. */
    NO_BATTERY,
    /** L'appli n'est pas installée sur ce téléphone : réponse « inconnue ». */
    UNKNOWN_APP,
    /** Le geste demande du réseau et la liaison montante est refusée. */
    NO_NETWORK,
    /** Un texte vide là où il en faut un, ou trop long. */
    INVALID,
    /** Aucune annonce ou note de ce numéro (ou pas à ce joueur : même réponse). */
    NOT_FOUND,
    /** L'auteur de l'annonce n'a pas joint son numéro. */
    NO_NUMBER,
    /** Le plafond du joueur ou du téléphone est atteint. */
    LIMIT,
    /** Le plafond du serveur est atteint. */
    SERVER_FULL,
    /** Frein : trop de gestes dans la fenêtre. */
    TOO_FAST
}
