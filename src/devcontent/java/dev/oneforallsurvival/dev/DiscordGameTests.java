package dev.oneforallsurvival.dev;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoShopPacket;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.discord.DiscordAlerts;
import dev.oneforallsurvival.casino.discord.DiscordSender;
import dev.oneforallsurvival.casino.discord.DiscordSettings;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * L'envoi des alertes de trésorerie sur Discord, lot C7 (cahier du casino, feature 121 et section 8) : de la vraie alerte en jeu
 * jusqu'au faux serveur HTTP local ({@link FauxDiscord}), sans jamais toucher au vrai Discord. L'adresse d'essai porte un
 * jeton factice repérable : on le cherche dans les journaux, les messages des joueurs, les commandes, le corps envoyé et les
 * configurations que Forge synchronise.
 *
 * <p>L'envoi garde un état global (réglage, fil d'envoi) : chaque essai a donc son lot, et se remet à zéro avant et après.
 * Les attentes du réseau local bloquent au plus quelques secondes le fil du serveur d'essai ; la mesure du « le jeu ne ralentit
 * pas » est prise autour du seul appel de l'alerte.
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class DiscordGameTests {

    private static final String REFUS = "message.oneforallsurvival.casino.alert.refused";
    private static final String K = "command.oneforallsurvival.casino.alertes_";
    private static final String ROLE = "123456789012345678";
    private static final List<Scene> RESTES = Collections.synchronizedList(new ArrayList<>());

    private DiscordGameTests() {}

    @AfterBatch(batch = "casino_c7_commandes")
    public static void apresCommandes(ServerLevel level) {
        fermerLesRestes();
    }

    private static void fermerLesRestes() {
        for (Scene scene : new ArrayList<>(RESTES)) {
            scene.close();
        }
    }

    /** Les lignes de journal du serveur d'essai, pendant l'essai (message, exception comprise). */
    private static final class Journal extends AbstractAppender {
        final List<String> lignes = Collections.synchronizedList(new ArrayList<>());

        Journal() {
            super("c7-journal", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            StringBuilder ligne = new StringBuilder(event.getLoggerName()).append(" ")
                    .append(event.getMessage().getFormattedMessage());
            for (Throwable t = event.getThrown(); t != null; t = t.getCause()) {
                ligne.append(" | ").append(t);
            }
            lignes.add(ligne.toString());
        }

        static Journal attacher() {
            Journal journal = new Journal();
            journal.start();
            ((Logger) LogManager.getRootLogger()).addAppender(journal);
            return journal;
        }

        void detacher() {
            ((Logger) LogManager.getRootLogger()).removeAppender(this);
            stop();
        }

        List<String> avec(String morceau) {
            synchronized (lignes) {
                return lignes.stream().filter(l -> l.contains(morceau)).collect(Collectors.toList());
            }
        }
    }

    /** Un casino, un faux Discord, un fichier de réglages jetable et un journal : tout est rendu en fin d'essai. */
    private static final class Scene implements AutoCloseable {
        final CasinoGameTests.Essai e;
        final FauxDiscord faux = new FauxDiscord();
        final String secret;
        final Journal journal;
        final Path dossier;
        final Path fichier;
        JoueurDeTest chef;
        JoueurDeTest client;
        CasinoNpcEntity racheteur;
        private boolean ferme;

        Scene(GameTestHelper helper) {
            this.e = new CasinoGameTests.Essai(helper);
            this.secret = "SECRET-ESSAI-" + e.sfx;
            this.journal = Journal.attacher();
            try {
                this.dossier = Files.createTempDirectory("c7-alertes-discord");
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            this.fichier = dossier.resolve("oneforall").resolve("alertes-discord.json");
            DiscordAlerts.resetForTests();
            DiscordAlerts.useFileForTests(fichier, true);
            DiscordAlerts.useTimingForTests(500L, 1_500L, 20L);
        }

        /** Écrit le fichier (adresse du faux serveur, jeton secret) et le relit. */
        DiscordAlerts.Loaded reglages(String extra) {
            return ecrire("{ \"actif\": true, \"url\": \"" + faux.url(secret) + "\"" + extra + " }");
        }

        DiscordAlerts.Loaded ecrire(String json) {
            try {
                Files.createDirectories(fichier.getParent());
                Files.writeString(fichier, json, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            return DiscordAlerts.reload();
        }

        /** Une équipe (opérateur), un client avec des jetons, le coffre posé (100 cuivres) et le PNJ racheteur ouvert. */
        void preparer() {
            chef = e.equipe("c7_chef");
            client = e.citoyen("c7_client");
            e.coffrePose(chef);
            e.comptes().add(e.casino, Coin.SILVER, 10);
            racheteur = e.pnj(CasinoNpcEntity.BUYER);
            e.donnerJetons(client, 0, 0, 2); // 50 unités : 500 cuivres, le coffre n'en a que 100
            e.ouvrir(client, racheteur);
            chef.clesRecues();
        }

        /** Le client demande le rachat de tous ses jetons : le coffre ne peut pas payer. Rend la durée de l'appel en ms. */
        long refuser() {
            long debut = System.nanoTime();
            var sortie = CasinoShopPacket.apply(client.joueur(), new CasinoShopPacket(racheteur.getId(), 0, 0, 2));
            long ms = (System.nanoTime() - debut) / 1_000_000L;
            e.helper.assertTrue(sortie.isPresent() && sortie.get().result() == CasinoTrade.Result.REFUSED,
                    "le rachat devait être refusé : " + sortie);
            return ms;
        }

        /** Le jeton secret n'apparaît dans aucun journal ni aucun message reçu par ces joueurs. */
        void verifierSecretAbsent(String ou) {
            e.helper.assertTrue(journal.avec(secret).isEmpty(), "le secret est dans le journal (" + ou + ") : "
                    + journal.avec(secret));
            e.helper.assertTrue(journal.avec("api/webhooks").isEmpty(), "une adresse de webhook est dans le journal : "
                    + journal.avec("api/webhooks"));
            for (JoueurDeTest j : new JoueurDeTest[] {chef, client}) {
                if (j != null) {
                    e.helper.assertTrue(j.textesRecus().stream().noneMatch(t -> t.contains(secret) || t.contains("api/webhooks")),
                            "le secret est dans un message de " + j.joueur().getName().getString() + " (" + ou + ")");
                }
            }
        }

        @Override
        public void close() {
            if (ferme) {
                return;
            }
            ferme = true;
            RESTES.remove(this);
            faux.close();
            journal.detacher();
            DiscordAlerts.resetForTests();
            try (var chemins = Files.walk(dossier)) {
                chemins.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException ex) {
                // dossier temporaire : sans importance
            }
            e.close();
        }
    }

    private static JsonObject corps(FauxDiscord.Requete requete) {
        return JsonParser.parseString(requete.corps()).getAsJsonObject();
    }

    private static JsonObject embed(FauxDiscord.Requete requete) {
        return corps(requete).getAsJsonArray("embeds").get(0).getAsJsonObject();
    }

    private static String champ(JsonObject embed, String nom) {
        JsonArray champs = embed.getAsJsonArray("fields");
        for (var f : champs) {
            if (nom.equals(f.getAsJsonObject().get("name").getAsString())) {
                return f.getAsJsonObject().get("value").getAsString();
            }
        }
        return null;
    }

    // --- De l'alerte réelle au faux serveur -------------------------------------------------------

    /**
     * Cahier : l'équipe reçoit les mêmes alertes sur Discord, avec le contenu de l'alerte et la position du coffre ; rien de
     * l'adresse n'est dans les journaux, les messages ou le corps.
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_envoi", timeoutTicks = 300)
    public static void uneAlerteReellePartVersLeFauxServeur(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            DiscordAlerts.Loaded charge = s.reglages(", \"mention\": \"" + ROLE + "\"");
            helper.assertTrue(charge.state() == DiscordSettings.State.ON, "le réglage doit être actif : " + charge.state());
            s.refuser();
            helper.assertTrue(s.faux.attendre(1, 5_000L) == 1, "le faux Discord devait recevoir l'alerte");
            helper.assertTrue(s.faux.attendre(2, 400L) == 1, "une seule requête pour une seule alerte");
            FauxDiscord.Requete q = s.faux.recues().get(0);
            helper.assertTrue("POST".equals(q.methode()) && s.faux.chemin(s.secret).equals(q.chemin()),
                    "POST sur le chemin du webhook : " + q.methode() + " " + q.chemin());
            helper.assertTrue(q.entetes().getOrDefault("content-type", "").startsWith("application/json"),
                    "en-tête Content-Type JSON : " + q.entetes());
            helper.assertTrue(q.entetes().getOrDefault("user-agent", "").startsWith("OneForAllSurvival"),
                    "en-tête User-Agent du mod : " + q.entetes());
            JsonObject embed = embed(q);
            helper.assertTrue(embed.get("title").getAsString().equals("Rachat refusé : " + s.e.casino),
                    "titre : " + embed.get("title"));
            String texte = embed.get("description").getAsString();
            helper.assertTrue(texte.contains(s.e.casino) && texte.contains(s.client.joueur().getName().getString())
                    && texte.contains("50 jetons") && texte.contains("refusé"), "le texte français de l'alerte : " + texte);
            helper.assertTrue(texte.contains("4 or") && texte.contains("cuivre") && !texte.contains("%") && !texte.contains("message.oneforallsurvival"),
                    "montants en pièces, sans clé de traduction ni marque non remplie : " + texte);
            helper.assertTrue(champ(embed, "Casino").equals(s.e.casino), "champ Casino : " + champ(embed, "Casino"));
            helper.assertTrue(champ(embed, "Coffre") != null && champ(embed, "Jetons en circulation") != null,
                    "coffre et jetons en circulation : " + embed);
            var pos = helper.absolutePos(CasinoGameTests.COFFRE);
            String attendue = pos.getX() + " " + pos.getY() + " " + pos.getZ() + " ("
                    + helper.getLevel().dimension().location() + ")";
            helper.assertTrue(attendue.equals(champ(embed, "Position du coffre")),
                    "position du coffre " + attendue + ", vu " + champ(embed, "Position du coffre"));
            helper.assertTrue(embed.get("timestamp").getAsString().endsWith("Z"), "heure de l'alerte : " + embed.get("timestamp"));
            JsonObject racine = corps(q);
            helper.assertTrue(("<@&" + ROLE + ">").equals(racine.get("content").getAsString())
                    && racine.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size() == 0,
                    "le rôle est mentionné et aucun autre ping : " + racine);
            helper.assertTrue(!q.corps().contains(s.secret) && !q.corps().contains("api/webhooks"),
                    "l'adresse n'est pas dans le corps envoyé");
            // L'alerte en jeu est partie comme avant, et sans l'adresse.
            helper.assertTrue(s.chef.clesRecues().stream().filter(REFUS::equals).count() == 1, "l'équipe lit l'alerte en jeu");
            s.verifierSecretAbsent("alerte réelle");
            DiscordSender sender = DiscordAlerts.senderForTests();
            helper.assertTrue(sender != null && sender.sentCount() == 1 && sender.failedCount() == 0, "un envoi réussi");
            helper.succeed();
        }
    }

    /** Cahier : avec une adresse vide, rien n'est envoyé (aucun fil d'envoi n'est même créé). */
    @GameTest(template = "test/plancher", batch = "casino_c7_vide", timeoutTicks = 200)
    public static void avecUneAdresseVideRienNEstEnvoye(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            DiscordAlerts.Loaded charge = s.ecrire(DiscordSettings.defaultFile());
            helper.assertTrue(charge.readable() && charge.state() == DiscordSettings.State.NO_URL,
                    "adresse vide : " + charge.state());
            s.refuser();
            helper.assertTrue(s.faux.attendre(1, 600L) == 0, "rien ne doit arriver au faux serveur");
            helper.assertTrue(DiscordAlerts.senderForTests() == null, "aucun fil d'envoi pour une adresse vide");
            helper.assertTrue(s.chef.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "l'alerte en jeu part quand même");
            // « actif » faux coupe aussi, adresse présente.
            s.ecrire("{ \"actif\": false, \"url\": \"" + s.faux.url(s.secret) + "\" }");
            helper.assertTrue(DiscordAlerts.settings().state() == DiscordSettings.State.DISABLED, "coupé par « actif »");
            DiscordAlerts.resetForTests();
            helper.succeed();
        }
    }

    /** Cahier : le fichier est créé vide au premier lancement. */
    @GameTest(template = "test/plancher", batch = "casino_c7_creation", timeoutTicks = 100)
    public static void lePremierLancementCreeUnFichierVide(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            helper.assertTrue(!Files.exists(s.fichier), "le fichier n'existe pas encore");
            DiscordAlerts.Loaded charge = DiscordAlerts.reload();
            helper.assertTrue(charge.created() && Files.exists(s.fichier), "le fichier doit être créé");
            String contenu;
            try {
                contenu = Files.readString(s.fichier, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            JsonObject json = JsonParser.parseString(contenu).getAsJsonObject();
            helper.assertTrue(json.get("actif").getAsBoolean() && json.get("url").getAsString().isEmpty()
                    && json.get("mention").getAsString().isEmpty() && json.getAsJsonArray("evenements").size() == 3,
                    "contenu du cahier : " + contenu);
            helper.assertTrue(charge.state() == DiscordSettings.State.NO_URL && !DiscordAlerts.settings().sendable(),
                    "adresse vide : rien n'est envoyé");
            helper.succeed();
        }
    }

    /**
     * Cahier : avec une adresse injoignable, le jeu ne ralentit pas et l'alerte en jeu part quand même ; un échec est noté
     * une fois dans le journal, sans l'adresse.
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_injoignable", timeoutTicks = 300)
    public static void uneAdresseInjoignableNeRalentitPasEtLAlerteEnJeuPart(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            s.reglages("");
            s.faux.close(); // plus personne n'écoute sur ce port
            long ms = s.refuser();
            helper.assertTrue(ms < 400L, "l'alerte ne doit rien attendre du réseau : " + ms + " ms dans le fil du serveur");
            helper.assertTrue(s.chef.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "l'alerte en jeu part quand même");
            helper.assertTrue(s.e.comptes().ledger(s.e.casino).latest(CasinoLedger.Kind.ALERT, 1).size() == 1,
                    "la ligne d'alerte est au registre");
            DiscordSender sender = DiscordAlerts.senderForTests();
            helper.assertTrue(sender != null, "l'envoi a bien été tenté");
            long fin = System.nanoTime() + 4_000_000_000L;
            while (sender.failedCount() < 1 && System.nanoTime() < fin) {
                sleep(20L);
            }
            helper.assertTrue(sender.failedCount() == 1 && sender.sentCount() == 0, "un échec compté : " + sender.failedCount());
            // Deux envois de plus échouent aussi : une seule ligne au journal pour toute la série.
            helper.assertTrue(DiscordAlerts.sendTest(o -> {}), "dépôt du second message");
            helper.assertTrue(DiscordAlerts.sendTest(o -> {}), "dépôt du troisième message");
            fin = System.nanoTime() + 4_000_000_000L;
            while (sender.failedCount() < 3 && System.nanoTime() < fin) {
                sleep(20L);
            }
            helper.assertTrue(sender.failedCount() == 3, "trois échecs : " + sender.failedCount());
            helper.assertTrue(s.journal.avec("l'envoi d'une alerte sur Discord a échoué").size() == 1,
                    "l'échec n'est noté qu'une fois : " + s.journal.avec("a échoué"));
            helper.assertTrue(sender.failureNotes() == 1, "une note");
            s.verifierSecretAbsent("adresse injoignable");
            helper.succeed();
        }
    }

    /** Un Discord qui accepte la connexion sans jamais répondre : délai court, jeu intact, une note. */
    @GameTest(template = "test/plancher", batch = "casino_c7_muet", timeoutTicks = 300)
    public static void unDiscordMuetNeBloquePasLeJeu(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            DiscordAlerts.useTimingForTests(300L, 700L, 20L);
            s.reglages("");
            s.faux.muet(true);
            long ms = s.refuser();
            helper.assertTrue(ms < 400L, "le fil du serveur n'attend pas Discord : " + ms + " ms");
            helper.assertTrue(s.chef.clesRecues().stream().filter(REFUS::equals).count() == 1,
                    "l'alerte en jeu part quand même");
            helper.assertTrue(s.faux.attendre(1, 3_000L) == 1, "la requête est bien partie");
            DiscordSender sender = DiscordAlerts.senderForTests();
            long debut = System.nanoTime();
            long fin = debut + 5_000_000_000L;
            while (sender.failedCount() < 1 && System.nanoTime() < fin) {
                sleep(20L);
            }
            long attente = (System.nanoTime() - debut) / 1_000_000L;
            helper.assertTrue(sender.failedCount() == 1, "le délai doit couper l'envoi : " + sender.failedCount());
            helper.assertTrue(attente < 2_500L, "coupé près du délai de 0,7 s, pas plus tard : " + attente + " ms");
            helper.assertTrue(s.journal.avec("délai dépassé").size() == 1, "noté une fois : " + s.journal.avec("a échoué"));
            s.verifierSecretAbsent("serveur muet");
            helper.succeed();
        }
    }

    /**
     * Cahier : « pas d'avalanche » vaut pour Discord. Dix rachats refusés de suite : un seul message ; puis un rappel groupé
     * (10 minutes, horloge de l'économie simulée) ; puis « trésorerie rétablie ».
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_debit", timeoutTicks = 400)
    public static void dixRefusDonnentUnMessageDiscordPuisUnRappelPuisRetablie(GameTestHelper helper) {
        long[] heure = {1_000_000L};
        EconomyClock.setClock(() -> heure[0]);
        try (Scene s = new Scene(helper)) {
            s.preparer();
            s.reglages("");
            for (int i = 0; i < 10; i++) {
                heure[0] += 1_000L;
                s.refuser();
            }
            helper.assertTrue(s.faux.attendre(1, 5_000L) == 1, "le premier refus part sur Discord");
            helper.assertTrue(s.faux.attendre(2, 500L) == 1, "dix refus : un seul message Discord, pas d'avalanche");
            var server = helper.getLevel().getServer();
            heure[0] += 10L * 60_000L;
            CasinoAlerts.remind(server);
            CasinoAlerts.remind(server);
            helper.assertTrue(s.faux.attendre(2, 5_000L) == 2, "le rappel groupé part");
            helper.assertTrue(s.faux.attendre(3, 500L) == 2, "un seul rappel");
            s.e.comptes().add(s.e.casino, Coin.GOLD, 5);
            CasinoAlerts.evaluate(server, s.e.casino);
            CasinoAlerts.evaluate(server, s.e.casino);
            helper.assertTrue(s.faux.attendre(3, 5_000L) == 3, "« trésorerie rétablie » part");
            helper.assertTrue(s.faux.attendre(4, 500L) == 3, "une seule fois");
            List<FauxDiscord.Requete> recues = s.faux.recues();
            helper.assertTrue(embed(recues.get(0)).get("title").getAsString().startsWith("Rachat refusé"), "1 : " + embed(recues.get(0)));
            JsonObject rappel = embed(recues.get(1));
            helper.assertTrue(rappel.get("title").getAsString().startsWith("Rappel de trésorerie")
                    && rappel.get("description").getAsString().contains("9"),
                    "2 : le rappel regroupe les neuf refus tus : " + rappel);
            helper.assertTrue(embed(recues.get(2)).get("title").getAsString().startsWith("Trésorerie rétablie"),
                    "3 : " + embed(recues.get(2)));
            s.verifierSecretAbsent("dix refus");
            helper.succeed();
        } finally {
            EconomyClock.reset();
        }
    }

    /** Cahier : `evenements` choisit ce qui part. Ici seule la trésorerie rétablie : le refus et son rappel restent en jeu. */
    @GameTest(template = "test/plancher", batch = "casino_c7_filtre", timeoutTicks = 300)
    public static void lesEvenementsChoisisSontLesSeulsEnvoyes(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            s.reglages(", \"evenements\": [\"tresorerie_retablie\"]");
            s.refuser();
            helper.assertTrue(s.chef.clesRecues().stream().filter(REFUS::equals).count() == 1, "l'alerte en jeu part");
            helper.assertTrue(s.faux.attendre(1, 700L) == 0, "le refus n'est pas un évènement choisi : rien sur Discord");
            s.e.comptes().add(s.e.casino, Coin.GOLD, 5);
            CasinoAlerts.evaluate(helper.getLevel().getServer(), s.e.casino);
            helper.assertTrue(s.faux.attendre(1, 5_000L) == 1, "la trésorerie rétablie est un évènement choisi");
            helper.assertTrue(embed(s.faux.recues().get(0)).get("title").getAsString().startsWith("Trésorerie rétablie"),
                    "titre : " + embed(s.faux.recues().get(0)));
            helper.succeed();
        }
    }

    // --- Commandes ------------------------------------------------------------------------------------

    /**
     * Cahier : `/casino alertes recharger` relit le fichier sans redémarrer, `/casino alertes test` envoie un message d'essai ;
     * réservé à l'équipe ; le retour de l'essai (réussi, puis refusé par Discord) revient à l'équipe sans citer l'adresse.
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_commandes", timeoutTicks = 400)
    public static void lesCommandesTestEtRechargerFontLeTravail(GameTestHelper helper) {
        Scene s = new Scene(helper);
        RESTES.add(s);
        JoueurDeTest chef = s.e.equipe("c7_cmd_chef");
        JoueurDeTest citoyen = s.e.citoyen("c7_cmd_citoyen");
        s.chef = chef;
        s.client = citoyen;
        var commandes = helper.getLevel().getServer().getCommands();
        ServerPlayer pc = chef.joueur();
        ServerPlayer pk = citoyen.joueur();
        s.ecrire(DiscordSettings.defaultFile());
        chef.clesRecues();
        citoyen.clesRecues();
        commandes.performPrefixedCommand(pc.createCommandSourceStack(), "casino alertes test");
        helper.assertTrue(chef.clesRecues().contains(K + "test_off"), "sans adresse, l'essai est impossible et le dit");
        helper.assertTrue(s.faux.attendre(1, 300L) == 0, "rien n'est parti");
        // Le fichier change : sans « recharger », le serveur ne le relit pas ; un citoyen ne peut pas le relire.
        try {
            Files.writeString(s.fichier, "{ \"actif\": true, \"url\": \"" + s.faux.url(s.secret) + "\", \"evenements\": [] }",
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        commandes.performPrefixedCommand(pk.createCommandSourceStack(), "casino alertes recharger");
        helper.assertTrue(citoyen.clesRecues().stream().noneMatch(c -> c.startsWith(K)),
                "un citoyen n'a aucune réponse des alertes");
        helper.assertTrue(DiscordAlerts.settings().state() == DiscordSettings.State.NO_URL, "rien n'a été relu");
        commandes.performPrefixedCommand(pk.createCommandSourceStack(), "casino alertes test");
        helper.assertTrue(s.faux.attendre(1, 300L) == 0, "un citoyen ne déclenche pas d'essai");
        commandes.performPrefixedCommand(pc.createCommandSourceStack(), "casino alertes recharger");
        List<String> cles = chef.clesRecues();
        helper.assertTrue(cles.contains(K + "on") && DiscordAlerts.settings().sendable(), "relu : envoi actif : " + cles);
        commandes.performPrefixedCommand(pc.createCommandSourceStack(), "casino alertes test");
        helper.assertTrue(chef.clesRecues().contains(K + "test_queued"), "l'essai part en file");
        helper.assertTrue(s.faux.attendre(1, 5_000L) == 1, "le faux Discord reçoit le message d'essai");
        FauxDiscord.Requete q = s.faux.recues().get(0);
        helper.assertTrue(embed(q).get("title").getAsString().contains("essai") && !q.corps().contains(s.secret),
                "message d'essai, sans l'adresse : " + q.corps());
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    List<String> recues = chef.clesRecues();
                    helper.assertTrue(recues.contains(K + "test_ok"), "le succès de l'essai revient à l'équipe : " + recues);
                    s.faux.statut(404);
                    commandes.performPrefixedCommand(pc.createCommandSourceStack(), "casino alertes test");
                })
                .thenExecuteAfter(40, () -> {
                    List<String> recues = chef.clesRecues();
                    try {
                        helper.assertTrue(recues.contains(K + "test_failed"), "le refus de Discord revient à l'équipe : " + recues);
                        helper.assertTrue(s.faux.recues().size() == 2, "deux essais reçus");
                        s.verifierSecretAbsent("commandes");
                    } finally {
                        s.close();
                    }
                })
                .thenSucceed();
    }

    // --- Fichier, secret et Forge --------------------------------------------------------------------

    /**
     * Cahier : « ce n'est pas une config Forge de type serveur » : le fichier n'est enregistré nulle part chez Forge, et aucune
     * configuration que Forge envoie aux joueurs ne contient l'adresse.
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_forge", timeoutTicks = 100)
    public static void leFichierNEstPasUneConfigQueForgeEnvoieAuxJoueurs(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.reglages(", \"mention\": \"" + ROLE + "\"");
            helper.assertTrue(DiscordAlerts.settings().sendable(), "réglage actif avec un jeton secret");
            int vus = 0;
            for (ModConfig.Type type : ModConfig.Type.values()) {
                var configs = ConfigTracker.INSTANCE.configSets().get(type);
                if (configs == null) {
                    continue;
                }
                for (ModConfig config : configs) {
                    vus++;
                    helper.assertTrue(!config.getFileName().contains("alertes-discord"),
                            "le fichier des alertes ne doit pas être une config Forge : " + config.getFileName());
                    if (type == ModConfig.Type.SERVER && Files.exists(config.getFullPath())) {
                        try {
                            String contenu = Files.readString(config.getFullPath(), StandardCharsets.UTF_8);
                            helper.assertTrue(!contenu.contains(s.secret) && !contenu.contains("api/webhooks"),
                                    "une config serveur envoyée aux joueurs contient l'adresse : " + config.getFileName());
                        } catch (IOException ex) {
                            throw new IllegalStateException(ex);
                        }
                    }
                }
            }
            helper.assertTrue(vus > 0, "des configs Forge sont bien enregistrées (le contrôle ne tourne pas à vide)");
            helper.assertTrue(ConfigTracker.INSTANCE.fileMap().keySet().stream().noneMatch(n -> n.contains("alertes-discord")),
                    "le fichier n'est pas dans l'index des configs de Forge");
            helper.succeed();
        }
    }

    /**
     * Cahier : « le fichier est créé vide au premier lancement ». Ici le vrai chemin (dossier de configuration du serveur, sans
     * aucun chemin forcé) : l'évènement de démarrage du serveur a lu ou créé le fichier, et rien n'y est secret.
     */
    @GameTest(template = "test/plancher", batch = "casino_c7_demarrage", timeoutTicks = 100)
    public static void auDemarrageLeFichierDuServeurExisteAuBonEndroit(GameTestHelper helper) {
        DiscordAlerts.resetForTests();
        Path vrai = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("oneforall").resolve("alertes-discord.json");
        helper.assertTrue(Files.exists(vrai), "le fichier du serveur doit exister après le démarrage : " + vrai);
        try {
            JsonObject json = JsonParser.parseString(Files.readString(vrai, StandardCharsets.UTF_8)).getAsJsonObject();
            helper.assertTrue(json.has("actif") && json.has("url") && json.has("mention") && json.has("evenements"),
                    "les quatre champs du cahier : " + json.keySet());
            helper.assertTrue(json.get("url").getAsString().isEmpty(), "le fichier d'essai du serveur est resté sans adresse");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        DiscordAlerts.Loaded relu = DiscordAlerts.reload();
        helper.assertTrue(relu.readable() && !relu.created() && relu.state() == DiscordSettings.State.NO_URL,
                "relu depuis le vrai chemin : " + relu.state());
        DiscordAlerts.resetForTests();
        helper.succeed();
    }

    /** Un fichier devenu illisible ne coupe pas l'envoi : l'ancien réglage reste, sans rien recopier du contenu. */
    @GameTest(template = "test/plancher", batch = "casino_c7_illisible", timeoutTicks = 300)
    public static void unFichierIllisibleGardeLAncienReglage(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            s.reglages("");
            DiscordAlerts.Loaded casse = s.ecrire("{ \"url\": \"" + s.faux.url(s.secret) + "\" \"actif\": true");
            helper.assertTrue(!casse.readable() && casse.state() == DiscordSettings.State.ON,
                    "illisible, mais l'ancien réglage reste : " + casse);
            helper.assertTrue(casse.warnings().stream().noneMatch(w -> w.contains(s.secret)), "avertissements sans l'adresse");
            s.refuser();
            helper.assertTrue(s.faux.attendre(1, 5_000L) == 1, "l'alerte part avec l'ancien réglage");
            s.verifierSecretAbsent("fichier illisible");
            helper.succeed();
        }
    }

    /** Une adresse qui n'est pas celle d'un webhook Discord est refusée : rien n'est envoyé, et elle ne se répète nulle part. */
    @GameTest(template = "test/plancher", batch = "casino_c7_refusee", timeoutTicks = 200)
    public static void uneAdresseQuiNEstPasUnWebhookEstRefusee(GameTestHelper helper) {
        try (Scene s = new Scene(helper)) {
            s.preparer();
            DiscordAlerts.useFileForTests(s.fichier, false); // comme en production : aucune exception pour la boucle locale
            DiscordAlerts.Loaded charge = s.reglages("");
            helper.assertTrue(charge.state() == DiscordSettings.State.BAD_URL, "adresse refusée : " + charge.state());
            helper.assertTrue(charge.warnings().stream().noneMatch(w -> w.contains(s.secret) || w.contains("127.0.0.1")),
                    "l'avertissement ne cite pas l'adresse : " + charge.warnings());
            s.refuser();
            helper.assertTrue(s.faux.attendre(1, 600L) == 0 && DiscordAlerts.senderForTests() == null,
                    "rien n'est envoyé vers une adresse refusée");
            commandeRecharger(s, helper);
            s.verifierSecretAbsent("adresse refusée");
            helper.succeed();
        }
    }

    private static void commandeRecharger(Scene s, GameTestHelper helper) {
        s.chef.clesRecues();
        helper.getLevel().getServer().getCommands().performPrefixedCommand(s.chef.joueur().createCommandSourceStack(),
                "casino alertes recharger");
        List<String> cles = s.chef.clesRecues();
        helper.assertTrue(cles.contains(K + "bad_url") && cles.stream().noneMatch(c -> c.equals(K + "on")),
                "la commande dit que l'adresse est refusée : " + cles);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
