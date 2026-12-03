package dev.oneforallsurvival.phone.social;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Le frein des gestes sociaux du téléphone (lot T5 : publier, aimer, écrire dans Ombre, rejoindre un canal, acheter) :
 * au plus {@code limit} gestes par fenêtre glissante de {@code window} unités de temps, par clé (un joueur, un
 * téléphone). Règle pure, sans monde ; l'appelant passe l'instant, dans l'unité de son choix (tics, millisecondes), la
 * même d'un appel à l'autre.
 *
 * <p>Seul un geste accepté est compté : un client qui insiste ne prolonge pas son attente. Une déconnexion n'oublie rien
 * (quitter puis revenir ne remet pas le compte à zéro, leçon du frein des appels) ; seules les entrées sorties de la
 * fenêtre s'oublient ({@link #purge}). Une horloge qui recule fait tenir pour périmé ce qui est « dans le futur »,
 * jamais pour bloquant.
 *
 * <p>La mémoire est bornée : au plus {@code maxKeys} clés ; au-delà, la clé dont le dernier geste est le plus ancien est
 * oubliée (son compte repart de zéro : c'est aussi celle dont la fenêtre se vide la première). Fil du serveur seulement.
 * Aucune clé n'est écrite dans un {@code toString} ni un journal.
 *
 * @param <K> la clé : {@code UUID} d'un joueur, d'un téléphone
 */
public final class SocialThrottle<K> {

    private final long window;
    private final int maxKeys;
    /** Dans l'ordre du dernier geste (accès) : la première entrée est la plus ancienne. */
    private final Map<K, Deque<Long>> recent;

    public SocialThrottle(long window, int maxKeys) {
        this.window = Math.max(1L, window);
        this.maxKeys = Math.max(1, maxKeys);
        this.recent = new LinkedHashMap<>(16, 0.75f, true) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Deque<Long>> eldest) {
                return size() > SocialThrottle.this.maxKeys;
            }
        };
    }

    /**
     * Vrai, et le geste est compté, s'il reste moins de {@code limit} gestes dans la fenêtre qui finit à {@code now} ;
     * faux sinon (rien n'est compté). Une limite nulle ou négative refuse tout.
     */
    public boolean allow(K key, long now, int limit) {
        if (limit <= 0) {
            return false;
        }
        Deque<Long> events = recent.get(key);
        if (events == null) {
            events = new ArrayDeque<>();
        } else {
            drop(events, now);
        }
        if (events.size() >= limit) {
            return false;
        }
        events.addLast(now);
        recent.put(key, events);
        return true;
    }

    /** Les gestes comptés pour cette clé dans la fenêtre qui finit à {@code now} (rien n'est compté ni oublié). */
    public int count(K key, long now) {
        Deque<Long> events = recent.get(key);
        if (events == null) {
            return 0;
        }
        int n = 0;
        for (long at : events) {
            if (now - at < window && at <= now) {
                n++;
            }
        }
        return n;
    }

    /** Oublie ce qui est sorti de la fenêtre à {@code now}, et les clés qui n'ont plus rien dedans. */
    public void purge(long now) {
        for (Iterator<Deque<Long>> it = recent.values().iterator(); it.hasNext();) {
            Deque<Long> events = it.next();
            drop(events, now);
            if (events.isEmpty()) {
                it.remove();
            }
        }
    }

    /** Oublie cette clé (un compte effacé, un téléphone remis à zéro). */
    public void forget(K key) {
        recent.remove(key);
    }

    /** Les clés gardées (essais). */
    public int tracked() {
        return recent.size();
    }

    public void clear() {
        recent.clear();
    }

    private void drop(Deque<Long> events, long now) {
        while (!events.isEmpty() && (now - events.peekFirst() >= window || now < events.peekFirst())) {
            events.pollFirst();
        }
    }
}
