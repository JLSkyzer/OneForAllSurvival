package dev.oneforallsurvival.phone.client.facetime;

/**
 * D'où vient la skin du personnage montré (lot T4, tâche 9), dans l'ordre : le joueur que ce client suit déjà (sa skin
 * est connue du jeu), puis le profil reçu du serveur (téléchargé par le jeu, signature vérifiée par lui), puis la skin
 * par défaut. Partie pure ; le client branche le reste ({@link FaceTimeRenderer}).
 */
public final class FaceTimeSkins {

    public enum Source { FOLLOWED, PROFILE, DEFAULT }

    private FaceTimeSkins() {}

    /**
     * @param followed le joueur est dans la liste des joueurs de ce client (avec une skin connue)
     * @param profileReady la skin du profil reçu est téléchargée et prête
     */
    public static Source choose(boolean followed, boolean profileReady) {
        if (followed) {
            return Source.FOLLOWED;
        }
        return profileReady ? Source.PROFILE : Source.DEFAULT;
    }
}
