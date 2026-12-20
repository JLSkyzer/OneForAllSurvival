package dev.oneforallsurvival.phone.call;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Le frein de la caméra d'appel (règle pure) : par joueur, au plus {@code bytesPerSecond} octets et {@code framesPerSecond}
 * images dans la fenêtre glissante d'une seconde. Une image refusée n'est pas comptée. Le temps est donné (millisecondes
 * d'une horloge monotone) ; une horloge qui recule oublie tout. Fil du serveur seulement.
 */
public final class CallFrameRules {

    public static final long WINDOW_MILLIS = 1_000L;

    private record Sent(long atMillis, int bytes) {}

    private final Map<UUID, Deque<Sent>> recent = new HashMap<>();

    /** Vrai, et l'image est comptée, si elle tient dans le budget de la seconde qui finit à {@code nowMillis}. */
    public boolean allow(UUID player, long nowMillis, int bytes, int bytesPerSecond, int framesPerSecond) {
        Deque<Sent> window = recent.computeIfAbsent(player, id -> new ArrayDeque<>());
        drop(window, nowMillis);
        long total = 0L;
        for (Sent s : window) {
            total += s.bytes();
        }
        if (bytes <= 0 || window.size() >= framesPerSecond || total + bytes > bytesPerSecond) {
            return false;
        }
        window.addLast(new Sent(nowMillis, bytes));
        return true;
    }

    /** Oublie ce qui est sorti de la fenêtre, et les joueurs qui n'ont plus rien dedans. */
    public void purge(long nowMillis) {
        for (Iterator<Deque<Sent>> it = recent.values().iterator(); it.hasNext();) {
            Deque<Sent> window = it.next();
            drop(window, nowMillis);
            if (window.isEmpty()) {
                it.remove();
            }
        }
    }

    public void forget(UUID player) {
        recent.remove(player);
    }

    public void clear() {
        recent.clear();
    }

    public int tracked() {
        return recent.size();
    }

    private static void drop(Deque<Sent> window, long now) {
        while (!window.isEmpty()
                && (now - window.peekFirst().atMillis() >= WINDOW_MILLIS || now < window.peekFirst().atMillis())) {
            window.pollFirst();
        }
    }
}
