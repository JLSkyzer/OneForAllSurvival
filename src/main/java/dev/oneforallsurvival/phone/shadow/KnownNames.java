package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.grid.supplier.PowerPairing;
import net.minecraft.server.MinecraftServer;

/**
 * Les noms de joueurs connus du serveur, sans requête réseau (fait F5 du lot T5) : les joueurs en ligne et la table du
 * cache local des profils, par {@link PowerPairing#knownPlayer} (jamais {@code GameProfileCache.get(String)}, qui
 * interroge Mojang et, hors ligne, invente un profil). Un pseudo d'Ombre ne peut pas être l'un de ces noms.
 */
public final class KnownNames {

    private KnownNames() {}

    /** Ce texte, sans tenir compte de la casse, est-il le nom d'un joueur connu du serveur ? */
    public static boolean isKnown(MinecraftServer server, String name) {
        return server != null && name != null && PowerPairing.knownPlayer(server, name).isPresent();
    }
}
