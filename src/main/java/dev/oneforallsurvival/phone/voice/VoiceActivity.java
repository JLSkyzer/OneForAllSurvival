package dev.oneforallsurvival.phone.voice;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Qui a parlé récemment (FaceTime, lot T4, tâche 8) : le dernier tic serveur où un micro a envoyé une trame, par joueur.
 *
 * <p>Le fil vocal n'écrit que ici ({@link #mark}) : une carte concurrente et un entier {@code volatile}, aucun appel au
 * monde, aucun verrou. Le fil du serveur lit au tic ({@link #talking}). Le temps est celui du serveur ({@link #tick}),
 * pas l'horloge murale : un serveur d'essai qui tourne plus vite que 20 tics par seconde reste cohérent. Mémoire bornée :
 * {@link #tick} oublie, une fois par {@value #PURGE_PERIOD} tics, ceux qui n'ont pas parlé depuis une fenêtre.
 */
public final class VoiceActivity {

    /** Un joueur « parle » tant que sa dernière trame a au plus ce nombre de tics (une demi-seconde). */
    public static final int TALK_WINDOW_TICKS = 10;

    /** Tics entre deux nettoyages de la carte. */
    static final int PURGE_PERIOD = 100;

    private static final Map<UUID, Integer> LAST = new ConcurrentHashMap<>();
    private static volatile int now;

    private VoiceActivity() {}

    /** Fil vocal : ce joueur vient d'envoyer une trame de micro. */
    public static void mark(UUID speaker) {
        if (speaker != null) {
            LAST.put(speaker, now);
        }
    }

    /** Fin de parole (trame vide) : il ne parle plus tout de suite. */
    public static void stop(UUID speaker) {
        if (speaker != null) {
            LAST.remove(speaker);
        }
    }

    /** Fil du serveur : avance l'horloge et, de temps en temps, oublie ceux qui se sont tus depuis longtemps. */
    public static void tick(int serverTick) {
        now = serverTick;
        if (serverTick % PURGE_PERIOD == 0) {
            LAST.values().removeIf(last -> serverTick - last > TALK_WINDOW_TICKS * 2);
        }
    }

    /** Ce joueur a-t-il parlé dans la dernière demi-seconde ? */
    public static boolean talking(UUID player) {
        Integer last = player == null ? null : LAST.get(player);
        return last != null && now - last <= TALK_WINDOW_TICKS;
    }

    /** Oublie ce joueur (déconnexion, fin d'appel). */
    public static void forget(UUID player) {
        if (player != null) {
            LAST.remove(player);
        }
    }

    /** Nombre de joueurs suivis ; pour les essais. */
    static int size() {
        return LAST.size();
    }

    /** Efface tout et remet l'horloge à zéro ; pour les essais. */
    static void reset() {
        LAST.clear();
        now = 0;
    }
}
