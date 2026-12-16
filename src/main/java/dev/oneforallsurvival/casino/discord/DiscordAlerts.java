package dev.oneforallsurvival.casino.discord;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.economy.CoinMath;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * L'envoi des alertes de trésorerie sur Discord (feature 121, lot C7) : abonné de {@link CasinoAlerts}, il lit
 * {@code config/oneforall/alertes-discord.json} du serveur et dépose chaque alerte dans la file de {@link DiscordSender}.
 * Dans le fil du serveur, il ne fait que filtrer et déposer ; le texte, le message et le réseau se font dans le fil d'envoi.
 *
 * <p>L'adresse du webhook ne sort jamais d'ici : ni journal, ni message de commande, ni corps envoyé. Le fichier n'est pas
 * une configuration Forge, donc jamais envoyé aux joueurs.
 */
public final class DiscordAlerts {

    private static final Logger LOGGER = LogUtils.getLogger();
    static final String DIRECTORY = "oneforall";
    static final String FILE = "alertes-discord.json";
    static final long CONNECT_MILLIS = 3_000L;
    static final long REQUEST_MILLIS = 5_000L;

    /** Le résultat d'une lecture du fichier : l'état, ce qu'il faut signaler (sans adresse), s'il a été créé ou était illisible. */
    public record Loaded(DiscordSettings.State state, List<String> warnings, boolean readable, boolean created,
            DiscordSettings settings) {}

    private static final CasinoAlerts.Listener LISTENER = DiscordAlerts::onAlert;
    private static volatile DiscordSettings settings = DiscordSettings.disabled();
    private static volatile boolean loaded;
    private static volatile DiscordSender sender;
    // Réservés aux essais.
    private static volatile Path fileOverride;
    private static volatile boolean loopbackAllowed;
    private static volatile long connectMillis = CONNECT_MILLIS;
    private static volatile long requestMillis = REQUEST_MILLIS;
    private static volatile long minGapMillis = DiscordSender.DEFAULT_MIN_GAP_MILLIS;

    private DiscordAlerts() {}

    /** Au démarrage du mod : s'abonne aux alertes du casino (une seule fois). */
    public static void register() {
        CasinoAlerts.removeListener(LISTENER);
        CasinoAlerts.addListener(LISTENER);
    }

    public static void onServerStarting(ServerStartingEvent event) {
        reload();
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        DiscordSender old = sender;
        sender = null;
        loaded = false;
        if (old != null) {
            old.close();
        }
    }

    public static DiscordSettings settings() {
        return settings;
    }

    private static Path file() {
        Path override = fileOverride;
        return override != null ? override : FMLPaths.CONFIGDIR.get().resolve(DIRECTORY).resolve(FILE);
    }

    /**
     * (Re)lit le fichier ; le crée avec une adresse vide s'il n'existe pas. Un fichier illisible laisse le réglage en place
     * (ou coupé au démarrage). Rien de l'adresse n'est journalisé.
     */
    public static synchronized Loaded reload() {
        Path file = file();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, DiscordSettings.defaultFile(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                settings = DiscordSettings.disabled();
                loaded = true;
                LOGGER.info("Casino : fichier des alertes Discord créé (adresse vide : aucun envoi) : {}", file);
                return new Loaded(DiscordSettings.State.NO_URL, List.of(), true, true, settings);
            }
            DiscordSettings.Parsed parsed = DiscordSettings.parse(Files.readString(file, StandardCharsets.UTF_8),
                    loopbackAllowed);
            loaded = true;
            for (String warning : parsed.warnings()) {
                LOGGER.warn("Casino : alertes Discord : {}", warning);
            }
            if (!parsed.readable()) {
                LOGGER.warn("Casino : le fichier des alertes Discord est illisible : {}",
                        settings.sendable() ? "le réglage précédent est conservé" : "aucun envoi");
                return new Loaded(settings.state(), parsed.warnings(), false, false, settings);
            }
            settings = parsed.settings();
            LOGGER.info("Casino : alertes Discord : {}", describe(settings));
            return new Loaded(settings.state(), parsed.warnings(), true, false, settings);
        } catch (IOException | RuntimeException e) {
            loaded = true;
            LOGGER.warn("Casino : le fichier des alertes Discord n'a pas pu être lu ({})", e.getClass().getSimpleName());
            return new Loaded(settings.state(), List.of("fichier illisible"), false, false, settings);
        }
    }

    private static String describe(DiscordSettings s) {
        return switch (s.state()) {
            case ON -> "envoi actif, évènements " + s.events();
            case DISABLED -> "envoi coupé (« actif » est à faux)";
            case NO_URL -> "aucune adresse : rien n'est envoyé";
            case BAD_URL -> "adresse refusée : rien n'est envoyé";
        };
    }

    private static DiscordPayload.Kind kindOf(CasinoAlerts.Cause cause) {
        return switch (cause) {
            case REFUSED -> DiscordPayload.Kind.REFUSED;
            case ABOVE -> DiscordPayload.Kind.ABOVE;
            case REMINDER -> DiscordPayload.Kind.REMINDER;
            case RECOVERED -> DiscordPayload.Kind.RECOVERED;
        };
    }

    private static DiscordSender sender() {
        DiscordSender current = sender;
        if (current == null) {
            synchronized (DiscordAlerts.class) {
                current = sender;
                if (current == null) {
                    current = new DiscordSender(new HttpTransport(Duration.ofMillis(connectMillis),
                            Duration.ofMillis(requestMillis)), DiscordSender.SYSTEM, minGapMillis);
                    sender = current;
                }
            }
        }
        return current;
    }

    /** Le fil du serveur : filtrer et déposer, rien d'autre. */
    private static void onAlert(MinecraftServer server, CasinoAlerts.AlertEvent event) {
        if (!loaded) {
            reload();
        }
        DiscordSettings current = settings;
        DiscordPayload.Kind kind = kindOf(event.cause());
        if (!current.sendable() || !current.sends(kind)) {
            return;
        }
        Optional<URI> uri = current.uri();
        if (uri.isEmpty()) {
            return;
        }
        Optional<String> position = event.position().map(p -> p.pos().getX() + " " + p.pos().getY() + " " + p.pos().getZ()
                + " (" + p.dimension().location() + ")");
        String casino = CasinoAccounts.get(server).displayName(event.casino()).orElse(event.casino());
        Component text = event.text();
        Component vault = CoinMath.format(event.vault());
        Component circulation = CoinMath.format(event.circulation());
        Instant at = Instant.now();
        sender().submit(new DiscordSender.Message(uri.get(), () -> DiscordPayload.build(current,
                new DiscordPayload.Alert(kind, casino, FrenchText.render(text), FrenchText.render(vault),
                        FrenchText.render(circulation), position, at)), null));
    }

    /**
     * Dépose un message d'essai (même si l'évènement serait filtré). {@code false} si aucune adresse valable n'est réglée.
     * {@code done} est appelé dans le fil d'envoi.
     */
    public static boolean sendTest(Consumer<DiscordSender.Outcome> done) {
        DiscordSettings current = settings;
        Optional<URI> uri = current.sendable() ? current.uri() : Optional.empty();
        if (uri.isEmpty()) {
            return false;
        }
        Instant at = Instant.now();
        return sender().submit(new DiscordSender.Message(uri.get(), () -> DiscordPayload.build(current,
                new DiscordPayload.Alert(DiscordPayload.Kind.TEST, "",
                        "Si tu lis ce message, l'envoi des alertes de trésorerie du casino fonctionne.", "", "",
                        Optional.empty(), at)), done));
    }

    // ---------------------------------------------------------------------------------------------
    // Réservé aux essais : aucun paquet, aucune commande n'y accède.
    // ---------------------------------------------------------------------------------------------

    /** Le fichier lu à la place de celui du dossier de configuration. */
    public static void useFileForTests(Path file, boolean allowLoopback) {
        fileOverride = file;
        loopbackAllowed = allowLoopback;
        loaded = false;
    }

    /** Les délais et l'intervalle d'envoi, raccourcis pour les essais. */
    public static void useTimingForTests(long connect, long request, long minGap) {
        connectMillis = connect;
        requestMillis = request;
        minGapMillis = minGap;
        DiscordSender old = sender;
        sender = null;
        if (old != null) {
            old.close();
        }
    }

    /** Le fil d'envoi courant (compteurs), ou {@code null} s'il n'a rien reçu. */
    public static DiscordSender senderForTests() {
        return sender;
    }

    /** Remet tout comme au démarrage : réglage coupé, aucun fichier forcé, aucun fil d'envoi. */
    public static synchronized void resetForTests() {
        DiscordSender old = sender;
        sender = null;
        if (old != null) {
            old.close();
        }
        settings = DiscordSettings.disabled();
        loaded = false;
        fileOverride = null;
        loopbackAllowed = false;
        connectMillis = CONNECT_MILLIS;
        requestMillis = REQUEST_MILLIS;
        minGapMillis = DiscordSender.DEFAULT_MIN_GAP_MILLIS;
    }
}
