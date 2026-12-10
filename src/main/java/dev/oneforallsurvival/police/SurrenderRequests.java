package dev.oneforallsurvival.police;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les demandes de reddition en cours : le policier tient les menottes et vise un joueur debout ; la cible reçoit un code
 * (derrière le « [Se rendre] » cliquable) valable {@code surrenderSeconds} secondes. Le code n'est bon que pour la cible
 * visée : un autre joueur qui l'aurait lu ne peut pas l'accepter. En mémoire (une demande ne survit pas à un arrêt) ;
 * fil du serveur.
 */
public final class SurrenderRequests {

    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int CODE_LENGTH = 6;

    private record Request(UUID police, UUID target, long tick) {
        @Override
        public String toString() {
            return "Request[" + tick + "]";
        }
    }

    private static final Map<String, Request> REQUESTS = new HashMap<>();

    private SurrenderRequests() {}

    private static long window() {
        return PoliceConfig.surrenderSeconds() * 20L;
    }

    private static boolean valid(Request request, long tick) {
        return tick >= request.tick && tick - request.tick < window();
    }

    /** Ouvre une demande de {@code police} à {@code target} et rend son code ; l'ancienne du même couple est remplacée. */
    public static String ask(ServerPlayer police, ServerPlayer target, long tick) {
        UUID p = police.getUUID();
        UUID t = target.getUUID();
        REQUESTS.values().removeIf(r -> !valid(r, tick) || (r.police.equals(p) && r.target.equals(t)));
        String code;
        do {
            StringBuilder builder = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                builder.append(ALPHABET.charAt(ThreadLocalRandom.current().nextInt(ALPHABET.length())));
            }
            code = builder.toString();
        } while (REQUESTS.containsKey(code));
        REQUESTS.put(code, new Request(p, t, tick));
        return code;
    }

    /**
     * La cible accepte : rend le policier qui avait demandé, et consomme la demande. Vide si le code est inconnu, expiré
     * (30 s moins un tic passe, 30 s non) ou n'est pas celui de cette cible.
     */
    public static Optional<UUID> accept(ServerPlayer target, String code, long tick) {
        Request request = REQUESTS.get(code);
        if (request == null) {
            return Optional.empty();
        }
        if (!valid(request, tick)) {
            REQUESTS.remove(code);
            return Optional.empty();
        }
        if (!request.target.equals(target.getUUID())) {
            return Optional.empty();
        }
        REQUESTS.remove(code);
        return Optional.of(request.police);
    }

    /** Oublie les demandes d'un joueur qui part. */
    public static void forget(UUID player) {
        REQUESTS.values().removeIf(r -> r.police.equals(player) || r.target.equals(player));
    }

    /** Pour les essais et l'arrêt du serveur. */
    public static void clear() {
        REQUESTS.clear();
    }
}
