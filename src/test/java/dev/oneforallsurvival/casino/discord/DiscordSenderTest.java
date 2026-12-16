package dev.oneforallsurvival.casino.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Le débit, les échecs et le fil d'envoi, sans réseau : transport et horloge simulés (l'attente est instantanée). */
class DiscordSenderTest {

    private static final URI URI_ESSAI = URI.create("http://127.0.0.1:1/api/webhooks/1/abc");

    /** Horloge simulée : dormir avance l'heure sans attendre. */
    private static final class FakeClock implements DiscordSender.Clock {
        final AtomicLong now = new AtomicLong(1_000_000L);

        @Override
        public long millis() {
            return now.get();
        }

        @Override
        public void sleep(long millis) {
            now.addAndGet(millis);
        }
    }

    private final FakeClock clock = new FakeClock();
    private final List<Long> appels = Collections.synchronizedList(new ArrayList<>());
    private DiscordSender sender;

    @AfterEach
    void fermer() {
        if (sender != null) {
            sender.close();
        }
    }

    private static DiscordSender.Response ok() {
        return new DiscordSender.Response(204, -1, false, -1);
    }

    private DiscordSender.Message message(CountDownLatch fini, List<DiscordSender.Outcome> sorties) {
        return new DiscordSender.Message(URI_ESSAI, () -> "{}", outcome -> {
            sorties.add(outcome);
            fini.countDown();
        });
    }

    private List<DiscordSender.Outcome> envoyer(int n, DiscordSender.Transport transport) throws InterruptedException {
        sender = new DiscordSender(transport, clock, 1_000L);
        CountDownLatch fini = new CountDownLatch(n);
        List<DiscordSender.Outcome> sorties = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < n; i++) {
            assertTrue(sender.submit(message(fini, sorties)));
        }
        assertTrue(fini.await(10, TimeUnit.SECONDS), "tous les envois doivent se terminer : " + sorties);
        return sorties;
    }

    @Test
    void deposerUnMessageNeBloquePasEtLeReseauSePasseDansUnAutreFil() throws Exception {
        CountDownLatch bloque = new CountDownLatch(1);
        CountDownLatch entre = new CountDownLatch(1);
        List<String> fils = Collections.synchronizedList(new ArrayList<>());
        sender = new DiscordSender((uri, body) -> {
            fils.add(Thread.currentThread().getName());
            entre.countDown();
            try {
                bloque.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return ok();
        }, clock, 1_000L);
        long debut = System.nanoTime();
        for (int i = 0; i < 5; i++) {
            assertTrue(sender.submit(new DiscordSender.Message(URI_ESSAI, () -> "{}", null)));
        }
        long ms = (System.nanoTime() - debut) / 1_000_000L;
        assertTrue(ms < 250, "déposer 5 messages pendant qu'un envoi bloque ne doit rien attendre : " + ms + " ms");
        assertTrue(entre.await(5, TimeUnit.SECONDS));
        assertNotEquals(Thread.currentThread().getName(), fils.get(0));
        assertEquals("OFAS-casino-discord", fils.get(0));
        bloque.countDown();
    }

    @Test
    void leCorpsSeFabriqueDansLeFilDEnvoiPasDansCeluiDeLAppelant() throws Exception {
        List<String> fils = Collections.synchronizedList(new ArrayList<>());
        sender = new DiscordSender((uri, body) -> ok(), clock, 0L);
        CountDownLatch fini = new CountDownLatch(1);
        Supplier<String> corps = () -> {
            fils.add(Thread.currentThread().getName());
            return "{}";
        };
        sender.submit(new DiscordSender.Message(URI_ESSAI, corps, o -> fini.countDown()));
        assertTrue(fini.await(5, TimeUnit.SECONDS));
        assertEquals("OFAS-casino-discord", fils.get(0));
    }

    @Test
    void auMoinsUneSecondeEntreDeuxEnvois() throws Exception {
        List<DiscordSender.Outcome> sorties = envoyer(5, (uri, body) -> {
            appels.add(clock.millis());
            return ok();
        });
        assertEquals(5, sorties.size());
        for (int i = 1; i < appels.size(); i++) {
            assertTrue(appels.get(i) - appels.get(i - 1) >= 1_000L,
                    "écart " + (appels.get(i) - appels.get(i - 1)) + " ms entre " + (i - 1) + " et " + i);
        }
        assertEquals(5, sender.sentCount());
    }

    @Test
    void unSeauVideFaitAttendreLeDelaiAnnonce() throws Exception {
        List<Integer> n = new ArrayList<>();
        envoyer(2, (uri, body) -> {
            appels.add(clock.millis());
            n.add(n.size());
            return n.size() == 1 ? new DiscordSender.Response(204, -1, true, 3_250L) : ok();
        });
        assertTrue(appels.get(1) - appels.get(0) >= 3_250L, "attendre X-RateLimit-Reset-After : " + appels);
    }

    @Test
    void unQuatreCentVingtNeufRetenteUneFoisApresLeDelaiPuisReussit() throws Exception {
        List<Integer> n = new ArrayList<>();
        List<DiscordSender.Outcome> sorties = envoyer(1, (uri, body) -> {
            appels.add(clock.millis());
            n.add(1);
            return n.size() == 1 ? new DiscordSender.Response(429, 2_000L, false, -1) : ok();
        });
        assertEquals(2, appels.size(), "un envoi, un seul nouvel essai");
        assertTrue(appels.get(1) - appels.get(0) >= 2_000L, "Retry-After respecté : " + appels);
        assertTrue(sorties.get(0).success());
        assertEquals(1, sender.sentCount());
        assertEquals(0, sender.failedCount());
    }

    @Test
    void deuxQuatreCentVingtNeufDeSuiteAbandonnentSansBoucle() throws Exception {
        List<DiscordSender.Outcome> sorties = envoyer(1, (uri, body) -> {
            appels.add(clock.millis());
            return new DiscordSender.Response(429, 1_500L, false, -1);
        });
        assertEquals(2, appels.size(), "jamais plus d'un nouvel essai");
        assertFalse(sorties.get(0).success());
        assertEquals(DiscordSender.Failure.RATE_LIMITED, sorties.get(0).failure());
        assertEquals(1, sender.failedCount());
    }

    @Test
    void unRetryAfterTropLongAbandonneLeMessageSansLeRejouer() throws Exception {
        List<DiscordSender.Outcome> sorties = envoyer(1, (uri, body) -> {
            appels.add(clock.millis());
            return new DiscordSender.Response(429, 600_000L, false, -1);
        });
        assertEquals(1, appels.size());
        assertEquals(DiscordSender.Failure.RATE_LIMITED, sorties.get(0).failure());
        assertEquals(1, sender.droppedCount());
    }

    @Test
    void unRetryAfterD_uneHeureNeBloquePasLesMessagesSuivantsPlusDeTrenteSecondes() throws Exception {
        List<Integer> n = new ArrayList<>();
        envoyer(2, (uri, body) -> {
            appels.add(clock.millis());
            n.add(1);
            return n.size() == 1 ? new DiscordSender.Response(429, 3_600_000L, false, -1) : ok();
        });
        assertEquals(2, appels.size());
        assertTrue(appels.get(1) - appels.get(0) <= DiscordSender.MAX_RETRY_WAIT_MILLIS + 1_000L,
                "l'attente est plafonnée : " + (appels.get(1) - appels.get(0)) + " ms");
    }

    @Test
    void uneErreurImprevueDansLeFabricantDeCorpsNeTuePasLeFil() throws Exception {
        sender = new DiscordSender((uri, body) -> ok(), clock, 0L);
        CountDownLatch fini = new CountDownLatch(1);
        sender.submit(new DiscordSender.Message(URI_ESSAI, () -> {
            throw new NoClassDefFoundError("x");
        }, null));
        sender.submit(new DiscordSender.Message(URI_ESSAI, () -> "{}", o -> fini.countDown()));
        assertTrue(fini.await(5, TimeUnit.SECONDS), "le message suivant part malgré l'Error");
    }

    @Test
    void lesRefusDeDiscordNeSontJamaisRejoues() throws Exception {
        List<DiscordSender.Outcome> sorties = envoyer(2, (uri, body) -> {
            appels.add(clock.millis());
            return new DiscordSender.Response(appels.size() == 1 ? 404 : 503, -1, false, -1);
        });
        assertEquals(2, appels.size(), "un appel par message, aucun nouvel essai");
        assertEquals(DiscordSender.Failure.REFUSED, sorties.get(0).failure());
        assertEquals(404, sorties.get(0).status());
        assertEquals(DiscordSender.Failure.SERVER, sorties.get(1).failure());
    }

    @Test
    void unEchecEstNoteUneSeuleFoisParSerie() throws Exception {
        List<Integer> n = new ArrayList<>();
        envoyer(6, (uri, body) -> {
            n.add(1);
            if (n.size() <= 4) {
                throw new DiscordSender.TransportException(DiscordSender.Failure.TIMEOUT);
            }
            if (n.size() == 5) {
                return ok();
            }
            throw new DiscordSender.TransportException(DiscordSender.Failure.UNREACHABLE);
        });
        assertEquals(5, sender.failedCount());
        assertEquals(2, sender.failureNotes(), "une note pour les quatre premiers échecs, une pour la série après le succès");
    }

    @Test
    void uneExceptionInattendueDuReseauNeTuePasLeFil() throws Exception {
        List<Integer> n = new ArrayList<>();
        List<DiscordSender.Outcome> sorties = envoyer(2, (uri, body) -> {
            n.add(1);
            if (n.size() == 1) {
                throw new IllegalStateException("contient l'adresse https://discord.com/api/webhooks/1/SECRET");
            }
            return ok();
        });
        assertEquals(DiscordSender.Failure.OTHER, sorties.get(0).failure());
        assertTrue(sorties.get(1).success(), "le fil continue après une exception");
    }

    @Test
    void unCorpsQuiPlanteEstUnEchecSansAppelReseau() throws Exception {
        sender = new DiscordSender((uri, body) -> {
            appels.add(1L);
            return ok();
        }, clock, 0L);
        CountDownLatch fini = new CountDownLatch(1);
        List<DiscordSender.Outcome> sorties = Collections.synchronizedList(new ArrayList<>());
        sender.submit(new DiscordSender.Message(URI_ESSAI, () -> {
            throw new IllegalArgumentException("boum");
        }, o -> {
            sorties.add(o);
            fini.countDown();
        }));
        assertTrue(fini.await(5, TimeUnit.SECONDS));
        assertEquals(DiscordSender.Failure.OTHER, sorties.get(0).failure());
        assertTrue(appels.isEmpty());
    }

    @Test
    void laFileEstBorneeEtRefuseSansBloquerQuandElleEstPleine() throws Exception {
        CountDownLatch bloque = new CountDownLatch(1);
        sender = new DiscordSender((uri, body) -> {
            try {
                bloque.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return ok();
        }, clock, 0L);
        long debut = System.nanoTime();
        int acceptes = 0;
        for (int i = 0; i < 100; i++) {
            if (sender.submit(new DiscordSender.Message(URI_ESSAI, () -> "{}", null))) {
                acceptes++;
            }
        }
        long ms = (System.nanoTime() - debut) / 1_000_000L;
        assertTrue(ms < 500, "refuser aussi ne bloque pas : " + ms + " ms");
        assertTrue(acceptes <= DiscordSender.QUEUE_CAPACITY + 1, "au plus la file et l'envoi en cours : " + acceptes);
        assertTrue(sender.droppedCount() >= 100 - acceptes);
        assertEquals(1, sender.failureNotes(), "la file pleine est notée une fois");
        bloque.countDown();
    }

    @Test
    void apresLaFermetureRienNePart() throws Exception {
        sender = new DiscordSender((uri, body) -> {
            appels.add(1L);
            return ok();
        }, clock, 0L);
        sender.close();
        assertFalse(sender.submit(new DiscordSender.Message(URI_ESSAI, () -> "{}", null)));
        Thread.sleep(100);
        assertTrue(appels.isEmpty());
    }
}
