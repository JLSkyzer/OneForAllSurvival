package dev.oneforallsurvival.casino.discord;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.ClosedChannelException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Le réseau de l'envoi sur Discord : une requête {@code POST} JSON, délais courts de connexion et de réponse, aucune
 * redirection suivie, aucun corps de réponse lu. Les échecs se décrivent par {@link DiscordSender.Failure} : un message
 * d'exception peut citer l'adresse, il n'est jamais relayé.
 */
public final class HttpTransport implements DiscordSender.Transport {

    static final String USER_AGENT = "OneForAllSurvival-Casino/1";

    private final HttpClient client;
    private final Duration requestTimeout;

    public HttpTransport(Duration connectTimeout, Duration requestTimeout) {
        this.requestTimeout = requestTimeout;
        this.client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Override
    public DiscordSender.Response post(URI uri, String body) throws DiscordSender.TransportException {
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(requestTimeout)
                .header("Content-Type", "application/json; charset=utf-8").header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        CompletableFuture<HttpResponse<Void>> pending = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        try {
            // Un second garde-fou : même si le délai du client ne coupait pas, l'attente est bornée.
            HttpResponse<Void> response = pending.get(requestTimeout.toMillis() + 1_000L, TimeUnit.MILLISECONDS);
            return new DiscordSender.Response(response.statusCode(),
                    seconds(response.headers().firstValue("Retry-After")),
                    response.headers().firstValue("X-RateLimit-Remaining").map(v -> v.trim().equals("0")).orElse(false),
                    seconds(response.headers().firstValue("X-RateLimit-Reset-After")));
        } catch (InterruptedException e) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new DiscordSender.TransportException(DiscordSender.Failure.CLOSED);
        } catch (TimeoutException e) {
            pending.cancel(true);
            throw new DiscordSender.TransportException(DiscordSender.Failure.TIMEOUT);
        } catch (ExecutionException | CompletionException e) {
            throw new DiscordSender.TransportException(classify(e.getCause()), names(e.getCause()));
        } catch (RuntimeException e) {
            throw new DiscordSender.TransportException(classify(e), names(e));
        }
    }

    /** Les noms de classes de la chaîne d'exceptions, sans aucun message. */
    static String names(Throwable cause) {
        StringBuilder out = new StringBuilder();
        int depth = 0;
        for (Throwable t = cause; t != null && depth < 4; t = t.getCause(), depth++) {
            out.append(depth == 0 ? "" : " < ").append(t.getClass().getSimpleName());
        }
        return out.toString();
    }

    private static DiscordSender.Failure classify(Throwable cause) {
        Throwable t = cause;
        for (int depth = 0; t != null && depth < 5; depth++) {
            if (t instanceof HttpTimeoutException || t instanceof TimeoutException) {
                return DiscordSender.Failure.TIMEOUT;
            }
            if (t instanceof ConnectException || t instanceof ClosedChannelException
                    || t instanceof java.net.UnknownHostException || t instanceof java.nio.channels.UnresolvedAddressException) {
                return DiscordSender.Failure.UNREACHABLE;
            }
            t = t.getCause();
        }
        return cause instanceof IOException ? DiscordSender.Failure.UNREACHABLE : DiscordSender.Failure.OTHER;
    }

    /** Une durée en secondes (entier ou décimale) lue d'un en-tête, en millisecondes ; -1 si absente ou illisible. */
    static long seconds(Optional<String> header) {
        if (header.isEmpty()) {
            return -1L;
        }
        try {
            double value = Double.parseDouble(header.get().trim());
            return value < 0 || Double.isNaN(value) || Double.isInfinite(value) ? -1L : (long) Math.ceil(value * 1_000.0D);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
