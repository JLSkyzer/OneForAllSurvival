package dev.oneforallsurvival.casino.discord;

import com.mojang.logging.LogUtils;
import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * L'envoi vers Discord (feature 121, lot C7) : une file bornée et un seul fil, jamais le fil du serveur. Le fil du jeu ne
 * fait que {@link #submit} (un dépôt en file, sans attente) ; la fabrication du message, le réseau, l'attente de la limite de
 * débit et les échecs se passent dans le fil d'envoi.
 *
 * <ul>
 *   <li>Débit : au moins {@code minGapMillis} entre deux envois (Discord accepte 5 requêtes par 2 s et par webhook) ;
 *       {@code X-RateLimit-Remaining: 0} fait attendre {@code X-RateLimit-Reset-After} ; un {@code 429} fait attendre
 *       {@code Retry-After} puis tente <b>une seule fois</b> de plus ({@code Retry-After} au-delà de
 *       {@link #MAX_RETRY_WAIT_MILLIS} : le message est abandonné). Jamais de boucle.
 *   <li>Échec réseau, délai dépassé, 4xx, 5xx : aucun réessai ; l'échec est <b>noté une fois</b> par série (une ligne au
 *       journal, puis le silence jusqu'au prochain succès, qui l'annonce).
 *   <li>Rien de l'adresse ne sort : les échecs se décrivent par {@link Failure}, jamais par un message d'exception.
 * </ul>
 */
public final class DiscordSender implements AutoCloseable {

    private static final Logger LOGGER = LogUtils.getLogger();

    static final long DEFAULT_MIN_GAP_MILLIS = 1_000L;
    static final long MAX_RETRY_WAIT_MILLIS = 30_000L;
    static final int QUEUE_CAPACITY = 16;

    /** Pourquoi un envoi a échoué. */
    public enum Failure {
        NONE("aucun"),
        TIMEOUT("délai dépassé"),
        UNREACHABLE("connexion impossible"),
        REFUSED("refusé par Discord"),
        SERVER("erreur de Discord"),
        RATE_LIMITED("limite de débit de Discord"),
        QUEUE_FULL("file d'envoi pleine"),
        CLOSED("envoi arrêté"),
        OTHER("erreur inattendue");

        private final String label;

        Failure(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Ce que Discord a répondu : le code et ce qu'il dit du débit (en millisecondes, -1 si absent). */
    public record Response(int status, long retryAfterMillis, boolean bucketEmpty, long resetAfterMillis) {}

    /** Le résultat d'un envoi, rendu à l'appelant s'il en demande un. */
    public record Outcome(boolean success, int status, Failure failure, String detail) {
        static Outcome ok(int status) {
            return new Outcome(true, status, Failure.NONE, "");
        }

        static Outcome failed(int status, Failure failure) {
            return new Outcome(false, status, failure, "");
        }

        static Outcome failed(int status, Failure failure, String detail) {
            return new Outcome(false, status, failure, detail);
        }
    }

    /** Un message : l'adresse, le corps (fabriqué dans le fil d'envoi) et, facultatif, ce qu'on fait du résultat (même fil). */
    public record Message(URI uri, Supplier<String> body, Consumer<Outcome> done) {}

    /** Le réseau. Lève {@link TransportException} avec la cause de l'échec. */
    @FunctionalInterface
    public interface Transport {
        Response post(URI uri, String body) throws TransportException;
    }

    /** Un échec du réseau, décrit sans l'adresse. */
    public static final class TransportException extends Exception {
        private static final long serialVersionUID = 1L;
        private final transient Failure failure;
        private final String detail;

        public TransportException(Failure failure) {
            this(failure, "");
        }

        /** {@code detail} : des noms de classes d'exceptions seulement (jamais un message, qui pourrait citer l'adresse). */
        public TransportException(Failure failure, String detail) {
            super(failure.label(), null, false, false);
            this.failure = failure;
            this.detail = detail;
        }

        public String detail() {
            return detail;
        }

        public Failure failure() {
            return failure;
        }
    }

    /** L'heure et l'attente, remplaçables pour essayer le débit sans attendre. */
    public interface Clock {
        long millis();

        void sleep(long millis) throws InterruptedException;
    }

    static final Clock SYSTEM = new Clock() {
        @Override
        public long millis() {
            return System.nanoTime() / 1_000_000L;
        }

        @Override
        public void sleep(long millis) throws InterruptedException {
            if (millis > 0L) {
                Thread.sleep(millis);
            }
        }
    };

    private final Transport transport;
    private final Clock clock;
    private final long minGapMillis;
    private final BlockingQueue<Message> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final AtomicInteger sent = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final AtomicInteger dropped = new AtomicInteger();
    private final AtomicInteger failureNotes = new AtomicInteger();
    private Thread worker;
    private volatile boolean closed;
    private volatile boolean failing;
    private long nextAllowedAt = Long.MIN_VALUE;
    /** Le {@code Retry-After} brut du dernier 429 (fil d'envoi seulement). */
    private long rawRetryMillis;

    public DiscordSender(Transport transport) {
        this(transport, SYSTEM, DEFAULT_MIN_GAP_MILLIS);
    }

    public DiscordSender(Transport transport, Clock clock, long minGapMillis) {
        this.transport = transport;
        this.clock = clock;
        this.minGapMillis = Math.max(0L, minGapMillis);
    }

    /** Dépose un message : rend tout de suite, sans attente ni réseau. {@code false} si la file est pleine ou arrêtée. */
    public boolean submit(Message message) {
        if (closed) {
            return false;
        }
        if (!queue.offer(message)) {
            dropped.incrementAndGet();
            note(Failure.QUEUE_FULL, 0, "");
            if (message.done() != null) {
                safeDone(message.done(), Outcome.failed(0, Failure.QUEUE_FULL));
            }
            return false;
        }
        start();
        return true;
    }

    private synchronized void start() {
        if (worker == null && !closed) {
            worker = new Thread(this::run, "OFAS-casino-discord");
            worker.setDaemon(true);
            worker.start();
        }
    }

    /** Les envois réussis, les échecs et les messages abandonnés depuis la création. */
    public int sentCount() {
        return sent.get();
    }

    public int failedCount() {
        return failed.get();
    }

    public int droppedCount() {
        return dropped.get();
    }

    /** Combien de fois un échec a été écrit au journal (une par série d'échecs). */
    public int failureNotes() {
        return failureNotes.get();
    }

    public int pending() {
        return queue.size();
    }

    @Override
    public void close() {
        closed = true;
        Thread w;
        synchronized (this) {
            w = worker;
        }
        queue.clear();
        if (w != null) {
            w.interrupt();
        }
    }

    // ---------------------------------------------------------------------------------------------

    private void run() {
        try {
            while (!closed) {
                Message message = queue.poll(500L, TimeUnit.MILLISECONDS);
                if (message != null) {
                    try {
                        deliver(message);
                    } catch (InterruptedException e) {
                        throw e;
                    } catch (Throwable t) { // un défaut imprévu ne tue pas le fil : les alertes suivantes partent
                        failed.incrementAndGet();
                        note(Failure.OTHER, 0, t.getClass().getSimpleName());
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void deliver(Message message) throws InterruptedException {
        waitUntil(nextAllowedAt);
        Outcome outcome = attempt(message);
        if (outcome.failure() == Failure.RATE_LIMITED) {
            if (rawRetryMillis <= MAX_RETRY_WAIT_MILLIS) {
                waitUntil(nextAllowedAt);
                outcome = attempt(message); // un seul nouvel essai
            } else {
                dropped.incrementAndGet();
            }
        }
        if (outcome.success()) {
            sent.incrementAndGet();
            if (failing) {
                failing = false;
                LOGGER.info("Casino : l'envoi des alertes sur Discord fonctionne de nouveau");
            }
        } else {
            failed.incrementAndGet();
            note(outcome.failure(), outcome.status(), outcome.detail());
        }
        if (message.done() != null) {
            safeDone(message.done(), outcome);
        }
    }

    private Outcome attempt(Message message) throws InterruptedException {
        String body;
        try {
            body = message.body().get();
        } catch (RuntimeException e) {
            return Outcome.failed(0, Failure.OTHER);
        }
        Response response;
        try {
            response = transport.post(message.uri(), body);
        } catch (TransportException e) {
            nextAllowedAt = clock.millis() + minGapMillis;
            return Outcome.failed(0, e.failure(), e.detail());
        } catch (RuntimeException e) {
            nextAllowedAt = clock.millis() + minGapMillis;
            return Outcome.failed(0, Failure.OTHER);
        }
        long now = clock.millis();
        long gap = minGapMillis;
        if (response.bucketEmpty() && response.resetAfterMillis() > 0L) {
            gap = Math.max(gap, Math.min(response.resetAfterMillis(), MAX_RETRY_WAIT_MILLIS));
        }
        int status = response.status();
        if (status == 429) {
            long retry = response.retryAfterMillis() >= 0L ? response.retryAfterMillis() : Math.max(gap, 1_000L);
            rawRetryMillis = retry;
            nextAllowedAt = now + Math.min(MAX_RETRY_WAIT_MILLIS, Math.max(gap, retry));
            return Outcome.failed(status, Failure.RATE_LIMITED);
        }
        nextAllowedAt = now + gap;
        if (status >= 200 && status < 300) {
            return Outcome.ok(status);
        }
        return Outcome.failed(status, status >= 500 ? Failure.SERVER : Failure.REFUSED);
    }

    private void waitUntil(long at) throws InterruptedException {
        if (at != Long.MIN_VALUE) {
            long wait = at - clock.millis();
            if (wait > 0L) {
                clock.sleep(wait);
            }
        }
    }

    /** Une ligne au journal par série d'échecs ; jamais l'adresse. */
    private void note(Failure failure, int status, String detail) {
        if (!failing && !closed) {
            failing = true;
            failureNotes.incrementAndGet();
            LOGGER.warn("Casino : l'envoi d'une alerte sur Discord a échoué ({}{}) ; l'alerte en jeu est partie, les "
                    + "échecs suivants ne seront plus notés avant un succès", failure.label(),
                    (status > 0 ? ", code " + status : "") + (detail.isEmpty() ? "" : ", " + detail));
        }
    }

    private static void safeDone(Consumer<Outcome> done, Outcome outcome) {
        try {
            done.accept(outcome);
        } catch (RuntimeException e) {
            LOGGER.warn("Casino : le retour d'un envoi Discord a échoué ({})", e.getClass().getSimpleName());
        }
    }
}
