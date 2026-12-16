package dev.oneforallsurvival.casino.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Le vrai réseau, contre un faux serveur HTTP local (127.0.0.1) : rien ne part vers Discord. */
class HttpTransportTest {

    private record Requete(String methode, String chemin, String contentType, String userAgent, String corps) {}

    private HttpServer serveur;
    private final List<Requete> recues = Collections.synchronizedList(new ArrayList<>());
    private volatile int statut = 204;
    private volatile long delaiMillis;
    private volatile String[] entetes = new String[0];

    @BeforeEach
    void demarrer() throws IOException {
        serveur = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        serveur.createContext("/api/webhooks/", exchange -> {
            String corps = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            recues.add(new Requete(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    exchange.getRequestHeaders().getFirst("User-Agent"), corps));
            if (delaiMillis > 0) {
                try {
                    Thread.sleep(delaiMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            for (int i = 0; i + 1 < entetes.length; i += 2) {
                exchange.getResponseHeaders().add(entetes[i], entetes[i + 1]);
            }
            exchange.sendResponseHeaders(statut, -1);
            exchange.close();
        });
        serveur.createContext("/ailleurs", exchange -> {
            recues.add(new Requete(exchange.getRequestMethod(), "/ailleurs", null, null, ""));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        serveur.start();
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    private URI uri() {
        return URI.create("http://127.0.0.1:" + serveur.getAddress().getPort() + "/api/webhooks/42/SECRET-ESSAI-xyz");
    }

    private HttpTransport transport(long connect, long requete) {
        return new HttpTransport(Duration.ofMillis(connect), Duration.ofMillis(requete));
    }

    @Test
    void envoieUnPostJsonEnUtf8AvecSesEnTetes() throws Exception {
        DiscordSender.Response r = transport(1_000, 2_000).post(uri(), "{\"description\":\"rachat refusé à Léo\"}");
        assertEquals(204, r.status());
        assertEquals(1, recues.size());
        Requete q = recues.get(0);
        assertEquals("POST", q.methode());
        assertEquals("/api/webhooks/42/SECRET-ESSAI-xyz", q.chemin());
        assertTrue(q.contentType().startsWith("application/json"), q.contentType());
        assertEquals(HttpTransport.USER_AGENT, q.userAgent());
        assertEquals("{\"description\":\"rachat refusé à Léo\"}", q.corps(), "le corps arrive intact, accents compris");
    }

    @Test
    void litLesEnTetesDeDebit() throws Exception {
        statut = 429;
        entetes = new String[] {"Retry-After", "1.5", "X-RateLimit-Remaining", "0", "X-RateLimit-Reset-After", "2.25"};
        DiscordSender.Response r = transport(1_000, 2_000).post(uri(), "{}");
        assertEquals(429, r.status());
        assertEquals(1_500L, r.retryAfterMillis());
        assertTrue(r.bucketEmpty());
        assertEquals(2_250L, r.resetAfterMillis());
        assertEquals(-1L, HttpTransport.seconds(Optional.empty()));
        assertEquals(-1L, HttpTransport.seconds(Optional.of("bientôt")));
        assertEquals(3_000L, HttpTransport.seconds(Optional.of("3")));
    }

    @Test
    void neSuitAucuneRedirection() throws Exception {
        statut = 302;
        entetes = new String[] {"Location", "/ailleurs"};
        DiscordSender.Response r = transport(1_000, 2_000).post(uri(), "{}");
        assertEquals(302, r.status());
        assertTrue(recues.stream().noneMatch(q -> "/ailleurs".equals(q.chemin())), "la redirection n'est pas suivie");
    }

    @Test
    void unServeurMuetCoupeAuDelaiCourtEtSansRienDire() {
        delaiMillis = 5_000;
        long debut = System.nanoTime();
        DiscordSender.TransportException e = assertThrows(DiscordSender.TransportException.class,
                () -> transport(500, 400).post(uri(), "{}"));
        long ms = (System.nanoTime() - debut) / 1_000_000L;
        assertEquals(DiscordSender.Failure.TIMEOUT, e.failure());
        assertTrue(ms < 3_000, "doit couper vers 0,4 s, pas attendre 5 s : " + ms + " ms");
        assertFalse(String.valueOf(e.getMessage()).contains("SECRET-ESSAI"), "le message ne cite pas l'adresse");
        assertFalse(String.valueOf(e).contains("127.0.0.1"));
    }

    @Test
    void uneAdresseInjoignableEstUneConnexionImpossibleDecriteSansL_adresse() throws Exception {
        int portFerme;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            portFerme = s.getLocalPort();
        }
        URI mort = URI.create("http://127.0.0.1:" + portFerme + "/api/webhooks/42/SECRET-ESSAI-xyz");
        long debut = System.nanoTime();
        DiscordSender.TransportException e = assertThrows(DiscordSender.TransportException.class,
                () -> transport(500, 400).post(mort, "{}"));
        assertEquals(DiscordSender.Failure.UNREACHABLE, e.failure());
        assertTrue((System.nanoTime() - debut) / 1_000_000L < 3_000);
        assertFalse(String.valueOf(e.getMessage()).contains("SECRET-ESSAI"));
    }

    @Test
    void deBoutEnBoutAvecLeFilDEnvoiEtLeContenuDuMessage() throws Exception {
        DiscordSettings reglages = DiscordSettings.parse("{ \"url\": \"" + uri() + "\", \"mention\": \"123456789012345678\" }",
                true).settings();
        assertTrue(reglages.sendable());
        DiscordPayload.Alert alerte = new DiscordPayload.Alert(DiscordPayload.Kind.REFUSED, "Casino du Port",
                "Il manque 120 cuivres.", "280 cuivres", "1 900 cuivres", Optional.of("1 2 3 (minecraft:overworld)"),
                java.time.Instant.now());
        CountDownLatch fini = new CountDownLatch(1);
        List<DiscordSender.Outcome> sorties = Collections.synchronizedList(new ArrayList<>());
        try (DiscordSender sender = new DiscordSender(transport(1_000, 2_000))) {
            sender.submit(new DiscordSender.Message(reglages.uri().orElseThrow(),
                    () -> DiscordPayload.build(reglages, alerte), o -> {
                        sorties.add(o);
                        fini.countDown();
                    }));
            assertTrue(fini.await(10, TimeUnit.SECONDS));
        }
        assertTrue(sorties.get(0).success());
        Requete q = recues.get(0);
        assertTrue(q.corps().contains("Il manque 120 cuivres.") && q.corps().contains("<@&123456789012345678>"), q.corps());
        assertFalse(q.corps().contains("SECRET-ESSAI"), "l'adresse n'est pas dans le corps");
    }
}
