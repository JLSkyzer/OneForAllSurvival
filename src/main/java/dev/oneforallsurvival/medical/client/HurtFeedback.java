package dev.oneforallsurvival.medical.client;

/**
 * Le retour de dégât du client (secousse de caméra, flash rouge, clignotement des cœurs) vient du paquet de vie du jeu
 * ({@code LocalPlayer.hurtTo}) : une vie qui baisse pose {@code hurtTime} et l'invincibilité, une vie qui monte pose
 * l'invincibilité de 10 tics (clignotement des cœurs). Or First Aid met la vie vanilla à jour à chaque variation d'une
 * partie : le saignement, l'infection et la régénération faisaient donc trembler l'écran comme un coup. Un vrai coup est
 * annoncé avant par le paquet d'événement de dégât, qui pose déjà {@code hurtTime} : seule une variation de vie sans coup
 * récent est rendue silencieuse. Règle pure, appelée par {@code mixin.client.LocalPlayerMixin}.
 */
public final class HurtFeedback {

    private HurtFeedback() {}

    /**
     * Vrai si le nouveau niveau de vie doit être posé sans animation ni clignotement.
     *
     * @param current  la vie du client avant le paquet
     * @param incoming la vie que le serveur annonce
     * @param hurtTime le {@code hurtTime} du joueur (positif : un coup vient d'être annoncé)
     */
    public static boolean silent(float current, float incoming, int hurtTime) {
        if (incoming <= 0f) {
            return false;
        }
        if (incoming >= current) {
            return true;
        }
        return hurtTime <= 0;
    }
}
