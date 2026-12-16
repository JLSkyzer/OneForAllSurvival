package dev.oneforallsurvival.dev;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Un faux Discord pour les essais du casino (lot C7) : un petit serveur HTTP/1.1 sur 127.0.0.1 qui note ce qu'il reçoit et
 * répond ce qu'on lui dit. <b>Rien ne part vers le vrai Discord.</b> Il peut aussi rester muet (la connexion est acceptée, la réponse
 * n'arrive jamais) ou ne pas exister (port fermé).
 */
final class FauxDiscord implements AutoCloseable {

    /** Une requête reçue : méthode, chemin, en-têtes (clés en minuscules) et corps. */
    record Requete(String methode, String chemin, Map<String, String> entetes, String corps) {}

    private final ServerSocket socket;
    private final List<Requete> recues = Collections.synchronizedList(new ArrayList<>());
    private final List<Socket> ouverts = Collections.synchronizedList(new ArrayList<>());
    private volatile int statut = 204;
    private volatile boolean muet;
    private volatile boolean ferme;

    FauxDiscord() {
        try {
            socket = new ServerSocket(0, 50, InetAddress.getByAddress(new byte[] {127, 0, 0, 1})); // IPv4 : l'adresse est « 127.0.0.1 »
        } catch (IOException e) {
            throw new IllegalStateException("faux Discord : port local impossible", e);
        }
        Thread accepte = new Thread(this::accepter, "faux-discord");
        accepte.setDaemon(true);
        accepte.start();
    }

    int port() {
        return socket.getLocalPort();
    }

    /** Une adresse de webhook de ce faux serveur, avec ce jeton secret factice à la fin. */
    String url(String jeton) {
        return "http://127.0.0.1:" + port() + "/api/webhooks/123456789012345678/" + jeton;
    }

    String chemin(String jeton) {
        return "/api/webhooks/123456789012345678/" + jeton;
    }

    void statut(int code) {
        this.statut = code;
    }

    void muet(boolean muet) {
        this.muet = muet;
    }

    List<Requete> recues() {
        synchronized (recues) {
            return new ArrayList<>(recues);
        }
    }

    /** Attend d'avoir reçu au moins {@code n} requêtes (au plus {@code millis} ms) ; rend le nombre reçu. */
    int attendre(int n, long millis) {
        long fin = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (recues.size() < n && System.nanoTime() < fin) {
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return recues.size();
    }

    private void accepter() {
        while (!ferme) {
            try {
                Socket client = socket.accept();
                ouverts.add(client);
                Thread t = new Thread(() -> servir(client), "faux-discord-client");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                return;
            }
        }
    }

    private void servir(Socket client) {
        try (client) {
            InputStream in = client.getInputStream();
            String tete = lireTete(in);
            if (tete == null) {
                return;
            }
            String[] lignes = tete.split("\r\n");
            String[] debut = lignes[0].split(" ");
            Map<String, String> entetes = new HashMap<>();
            for (int i = 1; i < lignes.length; i++) {
                int deuxPoints = lignes[i].indexOf(':');
                if (deuxPoints > 0) {
                    entetes.put(lignes[i].substring(0, deuxPoints).trim().toLowerCase(Locale.ROOT),
                            lignes[i].substring(deuxPoints + 1).trim());
                }
            }
            int longueur = Integer.parseInt(entetes.getOrDefault("content-length", "0"));
            byte[] corps = in.readNBytes(longueur);
            recues.add(new Requete(debut[0], debut[1], entetes, new String(corps, StandardCharsets.UTF_8)));
            if (muet) {
                try {
                    Thread.sleep(60_000L); // jamais de réponse
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            OutputStream out = client.getOutputStream();
            out.write(("HTTP/1.1 " + statut + " X\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
        } catch (IOException | RuntimeException e) {
            // un client qui part n'est pas un défaut du faux serveur
        }
    }

    private static String lireTete(InputStream in) throws IOException {
        ByteArrayOutputStream tete = new ByteArrayOutputStream();
        int a = 0;
        int b = 0;
        int c = 0;
        int d;
        while ((d = in.read()) >= 0) {
            tete.write(d);
            if (a == '\r' && b == '\n' && c == '\r' && d == '\n') {
                return tete.toString(StandardCharsets.ISO_8859_1);
            }
            a = b;
            b = c;
            c = d;
            if (tete.size() > 65_536) {
                return null;
            }
        }
        return null;
    }

    @Override
    public void close() {
        ferme = true;
        try {
            socket.close();
        } catch (IOException e) {
            // rien
        }
        synchronized (ouverts) {
            for (Socket s : ouverts) {
                try {
                    s.close();
                } catch (IOException e) {
                    // rien
                }
            }
        }
    }
}
