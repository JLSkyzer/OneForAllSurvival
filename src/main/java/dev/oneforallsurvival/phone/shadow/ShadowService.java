package dev.oneforallsurvival.phone.shadow;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialThrottle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;

/**
 * Ombre côté serveur (lot T5, tâche 4) : un pseudo lié au téléphone, des canaux qu'on rejoint en tapant leur nom exact,
 * des messages qui s'effacent après {@code shadowKeepHours} heures réelles. La page et le repli n'y touchent que par les
 * paquets de la tâche 8.
 *
 * <p>Le serveur fait foi : chaque geste passe par {@link SocialGate#check} (vrai joueur, session ouverte de ce numéro,
 * téléphone de la session en main, déverrouillé, batterie ; le réseau pour lire et écrire). Ordre des refus : session,
 * pseudo, forme du texte, droit, frein, plafonds ; <b>rien n'est écrit, prélevé ni compté</b> avant le dernier contrôle.
 *
 * <p>Anonymat : rien de ce que ce service rend ne porte d'UUID, de nom Minecraft, de {@code phone_id} ni de nombre de
 * membres ; rejoindre répond de la même façon qu'un canal existe ou non (aucun oracle) ; un pseudo qui est le nom d'un
 * joueur connu est refusé comme un pseudo pris. Aucun pseudo, nom de canal ni texte dans le journal du serveur : des
 * nombres seulement. Fil du serveur seulement.
 */
public final class ShadowService {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Messages rendus par page, au plus. */
    public static final int PAGE_MAX = 100;

    private static final int TICK_PERIOD = 1_200;
    private static final int MAX_THROTTLE_KEYS = 10_000;

    /** Les issues du choix d'un pseudo. {@code TAKEN} et {@code PLAYER_NAME} se disent par le même texte. */
    public enum Pseudo { OK, TAKEN, INVALID, ALREADY_SET, PLAYER_NAME, SERVER_FULL, TOO_FAST, NO_SESSION, LOCKED, NO_BATTERY }

    /** Les issues de « Rejoindre » : créer et rejoindre répondent {@code JOINED} tous les deux. */
    public enum Join { JOINED, INVALID, TOO_FAST, TOO_MANY, SERVER_FULL, NO_NETWORK, NO_PSEUDO, NO_SESSION, LOCKED, NO_BATTERY }

    /** Les issues d'un envoi. {@code NOT_MEMBER} aussi pour un canal inconnu ou un nom mal formé. */
    public enum SendOutcome {
        SENT, EMPTY, TOO_LONG, TOO_FAST, NO_NETWORK, NO_PSEUDO, NOT_MEMBER, NO_SESSION, LOCKED, NO_BATTERY
    }

    /** @param id l'identifiant du message né, nul à un refus */
    public record Sent(SendOutcome outcome, @Nullable UUID id) {}

    public enum Status { OK, NOT_MEMBER, NO_NETWORK, NO_PSEUDO, NO_SESSION, LOCKED, NO_BATTERY }

    /** Une page de messages, du plus ancien au plus récent ; vide si le statut n'est pas {@link Status#OK}. */
    public record Page(Status status, List<ShadowView> messages) {}

    private static final SocialThrottle<UUID> JOINS = new SocialThrottle<>(ShadowRules.MINUTE, MAX_THROTTLE_KEYS);
    private static final SocialThrottle<UUID> PSEUDOS = new SocialThrottle<>(ShadowRules.MINUTE, MAX_THROTTLE_KEYS);
    private static final SocialThrottle<UUID> MESSAGES = new SocialThrottle<>(ShadowRules.MINUTE, MAX_THROTTLE_KEYS);
    private static final List<ShadowListener> LISTENERS = new CopyOnWriteArrayList<>();
    private static boolean installed;

    private ShadowService() {}

    // ---------------------------------------------------------------------------------------------
    // Branchements
    // ---------------------------------------------------------------------------------------------

    /** Branche le balayage (démarrage, puis chaque minute) ; une seule fois. */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        MinecraftForge.EVENT_BUS.addListener(ShadowService::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(ShadowService::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(ShadowService::onServerStopping);
    }

    public static void addListener(ShadowListener listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(ShadowListener listener) {
        LISTENERS.remove(listener);
    }

    /** Essais : oublie les freins. */
    public static void resetThrottles() {
        JOINS.clear();
        PSEUDOS.clear();
        MESSAGES.clear();
    }

    // ---------------------------------------------------------------------------------------------
    // Pseudo
    // ---------------------------------------------------------------------------------------------

    /**
     * Choisit le pseudo de ce téléphone, une fois : 3 à 16 caractères {@code [A-Za-z0-9_.-]}, unique sans tenir compte de
     * la casse, refusé s'il est le nom d'un joueur connu du serveur. Plusieurs copies du même téléphone partagent le
     * pseudo (il est lié au {@code phone_id}). Aucun changement par le joueur : seuls {@code /phone reset} et l'équipe le
     * libèrent. Un essai qui atteint les contrôles de disponibilité compte au frein de {@code shadowJoinsPerMinute}.
     */
    public static Pseudo choosePseudo(ServerPlayer player, int session, String raw) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return Pseudo.NO_SESSION;
            }
            case LOCKED -> {
                return Pseudo.LOCKED;
            }
            case NO_BATTERY -> {
                return Pseudo.NO_BATTERY;
            }
            default -> { }
        }
        MinecraftServer server = player.server;
        UUID phone = gate.held().session().phoneId();
        Optional<String> pseudo = ShadowRules.pseudo(raw);
        if (pseudo.isEmpty()) {
            return Pseudo.INVALID;
        }
        ShadowBook book = ShadowBook.get(server);
        if (book.pseudoOf(phone).isPresent()) {
            return Pseudo.ALREADY_SET;
        }
        long now = EconomyClock.now();
        if (!PSEUDOS.allow(phone, now, PhoneConfig.shadowJoinsPerMinute())) {
            return Pseudo.TOO_FAST;
        }
        if (KnownNames.isKnown(server, pseudo.get())) {
            return Pseudo.PLAYER_NAME;
        }
        if (book.pseudoTaken(pseudo.get())) {
            return Pseudo.TAKEN;
        }
        if (book.pseudoCount() >= PhoneConfig.shadowPseudosMax()) {
            return Pseudo.SERVER_FULL;
        }
        book.setPseudo(phone, new ShadowBook.Pseudo(pseudo.get(), player.getUUID(), player.getGameProfile().getName(), now));
        return Pseudo.OK;
    }

    /** Le pseudo du téléphone de cette session, s'il en a un (session valide, déverrouillée, batterie). */
    public static Optional<String> ownPseudo(ServerPlayer player, int session) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        if (!gate.ok()) {
            return Optional.empty();
        }
        return ShadowBook.get(player.server).pseudoOf(gate.held().session().phoneId()).map(ShadowBook.Pseudo::name);
    }

    // ---------------------------------------------------------------------------------------------
    // Canaux
    // ---------------------------------------------------------------------------------------------

    /**
     * Rejoint le canal de ce nom exact (espaces de bord et casse ignorés, accents comptés), qu'on crée s'il n'existe pas :
     * la réponse est {@link Join#JOINED} dans les deux cas, et pour un canal déjà rejoint. {@code shadowJoinsPerMinute}
     * essais par minute et par téléphone ; {@code shadowChannelsPerPhone} canaux par téléphone ; {@code shadowChannelsMax}
     * sur le serveur (ce dernier refus ne se produit que pour un canal qui n'existe pas encore).
     */
    public static Join join(ServerPlayer player, int session, String raw) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return Join.NO_SESSION;
            }
            case LOCKED -> {
                return Join.LOCKED;
            }
            case NO_BATTERY -> {
                return Join.NO_BATTERY;
            }
            case NO_NETWORK -> {
                return Join.NO_NETWORK;
            }
            default -> { }
        }
        UUID phone = gate.held().session().phoneId();
        ShadowBook book = ShadowBook.get(player.server);
        if (book.pseudoOf(phone).isEmpty()) {
            return Join.NO_PSEUDO;
        }
        Optional<String> name = ShadowRules.channel(raw);
        if (name.isEmpty()) {
            return Join.INVALID;
        }
        if (!JOINS.allow(phone, EconomyClock.now(), PhoneConfig.shadowJoinsPerMinute())) {
            return Join.TOO_FAST;
        }
        String key = ShadowRules.channelKey(name.get());
        if (book.isMember(key, phone)) {
            return Join.JOINED;
        }
        if (book.joinedCount(phone) >= PhoneConfig.shadowChannelsPerPhone()) {
            return Join.TOO_MANY;
        }
        if (!book.channelExists(key) && book.channelCount() >= PhoneConfig.shadowChannelsMax()) {
            return Join.SERVER_FULL;
        }
        book.join(key, name.get(), phone);
        return Join.JOINED;
    }

    /** Quitte ce canal. Faux (rien fait) si la session est refusée ou si le téléphone n'en était pas membre. */
    public static boolean leave(ServerPlayer player, int session, String raw) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        Optional<String> name = ShadowRules.channel(raw);
        if (!gate.ok() || name.isEmpty()) {
            return false;
        }
        return ShadowBook.get(player.server).leave(ShadowRules.channelKey(name.get()), gate.held().session().phoneId());
    }

    /** Les canaux que ce téléphone a rejoints (l'accueil n'en montre pas d'autres), dans l'ordre de leur création. */
    public static List<String> joined(ServerPlayer player, int session) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        if (!gate.ok()) {
            return List.of();
        }
        return ShadowBook.get(player.server).joinedNames(gate.held().session().phoneId());
    }

    // ---------------------------------------------------------------------------------------------
    // Messages
    // ---------------------------------------------------------------------------------------------

    /**
     * Écrit dans un canal que ce téléphone a rejoint : {@code shadowMaxText} caractères, {@code shadowMessagesPerMinute}
     * par minute et par téléphone, {@code antennaMessageFe} à l'antenne de l'auteur, payés une fois. Le message garde le
     * pseudo d'alors, l'auteur réel (l'équipe seule le lit) et son instant.
     */
    public static Sent send(ServerPlayer player, int session, String channel, String rawText) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return refused(SendOutcome.NO_SESSION);
            }
            case LOCKED -> {
                return refused(SendOutcome.LOCKED);
            }
            case NO_BATTERY -> {
                return refused(SendOutcome.NO_BATTERY);
            }
            case NO_NETWORK -> {
                return refused(SendOutcome.NO_NETWORK);
            }
            default -> { }
        }
        MinecraftServer server = player.server;
        UUID phone = gate.held().session().phoneId();
        ShadowBook book = ShadowBook.get(server);
        Optional<ShadowBook.Pseudo> pseudo = book.pseudoOf(phone);
        if (pseudo.isEmpty()) {
            return refused(SendOutcome.NO_PSEUDO);
        }
        int max = PhoneConfig.shadowMaxText();
        String raw = rawText == null ? "" : rawText;
        // Une borne grossière avant tout travail : un texte énorme n'est pas même parcouru.
        if (raw.length() > max * 4L + 64L) {
            return refused(SendOutcome.TOO_LONG);
        }
        Optional<String> text = MessageRules.clean(raw, max);
        if (text.isEmpty()) {
            return refused(SendOutcome.TOO_LONG);
        }
        if (text.get().isEmpty()) {
            return refused(SendOutcome.EMPTY);
        }
        Optional<String> name = ShadowRules.channel(channel);
        String key = name.map(ShadowRules::channelKey).orElse("");
        if (name.isEmpty() || !book.isMember(key, phone)) {
            return refused(SendOutcome.NOT_MEMBER);
        }
        long now = EconomyClock.now();
        // Dernier contrôle : tout est en règle, on compte, on paie, on écrit.
        if (!MESSAGES.allow(phone, now, PhoneConfig.shadowMessagesPerMinute())) {
            return refused(SendOutcome.TOO_FAST);
        }
        dev.oneforallsurvival.phone.net.PhoneNetwork.uplinkSent(server, gate.route(), PhoneConfig.antennaMessageFe());
        ShadowBook.Message message = new ShadowBook.Message(UUID.randomUUID(), phone, player.getUUID(),
                pseudo.get().name(), text.get(), now);
        book.addMessage(key, message, PhoneConfig.shadowMessagesPerChannel());
        Set<UUID> members = book.members(key);
        for (ShadowListener listener : LISTENERS) {
            try {
                listener.messagePosted(key, message.id(), members);
            } catch (RuntimeException e) {
                LOGGER.error("Un ecouteur d'Ombre a echoue", e);
            }
        }
        return new Sent(SendOutcome.SENT, message.id());
    }

    private static Sent refused(SendOutcome outcome) {
        return new Sent(outcome, null);
    }

    /**
     * Les {@value #PAGE_MAX} derniers messages d'un canal que ce téléphone a rejoint (ou, avec {@code before}, ceux qui
     * précèdent ce message), du plus ancien au plus récent ; ceux que le balayage n'a pas encore effacés mais qui ont
     * l'âge de la péremption ne sont pas rendus. Un canal inconnu et un canal non rejoint : même réponse.
     */
    public static Page view(ServerPlayer player, int session, String channel, @Nullable UUID before) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return empty(Status.NO_SESSION);
            }
            case LOCKED -> {
                return empty(Status.LOCKED);
            }
            case NO_BATTERY -> {
                return empty(Status.NO_BATTERY);
            }
            case NO_NETWORK -> {
                return empty(Status.NO_NETWORK);
            }
            default -> { }
        }
        UUID phone = gate.held().session().phoneId();
        ShadowBook book = ShadowBook.get(player.server);
        if (book.pseudoOf(phone).isEmpty()) {
            return empty(Status.NO_PSEUDO);
        }
        Optional<String> name = ShadowRules.channel(channel);
        String key = name.map(ShadowRules::channelKey).orElse("");
        if (name.isEmpty() || !book.isMember(key, phone)) {
            return empty(Status.NOT_MEMBER);
        }
        long now = EconomyClock.now();
        int keep = PhoneConfig.shadowKeepHours();
        List<ShadowView> out = new ArrayList<>();
        for (ShadowBook.Message m : book.latest(key, before, PAGE_MAX, m -> !ShadowRules.expired(m.at(), now, keep))) {
            out.add(new ShadowView(m.id(), m.pseudo(), m.text(), ShadowRules.minute(ShadowRules.clampAt(m.at(), now)),
                    m.phoneId().equals(phone)));
        }
        return new Page(Status.OK, out);
    }

    private static Page empty(Status status) {
        return new Page(status, List.of());
    }

    // ---------------------------------------------------------------------------------------------
    // Balayage et évènements
    // ---------------------------------------------------------------------------------------------

    /**
     * Efface les messages de {@code shadowKeepHours} heures ou plus, ramène chaque date dans {@code [0, now]}, oublie les
     * canaux sans membre ni message et les freins périmés. Chaque minute et au démarrage. Rend le nombre de messages
     * effacés.
     */
    public static int sweep(MinecraftServer server) {
        long now = EconomyClock.now();
        int removed = ShadowBook.get(server).sweep(now, PhoneConfig.shadowKeepHours());
        JOINS.purge(now);
        PSEUDOS.purge(now);
        MESSAGES.purge(now);
        if (removed > 0) {
            LOGGER.info("Ombre : {} message(s) efface(s)", removed);
        }
        return removed;
    }

    /**
     * Ce téléphone est remis à zéro ({@code /phone reset}, effacement par son propriétaire) : son pseudo est libéré, il
     * quitte tous ses canaux (ses freins, eux, ne sont pas remis à zéro : effacer ne contourne rien). Ses messages vivent jusqu'à leur péremption.
     */
    public static void onPhoneErased(MinecraftServer server, UUID phoneId) {
        ShadowBook.get(server).release(phoneId);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        sweep(event.getServer());
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.getServer().getTickCount() % TICK_PERIOD == 0) {
            sweep(event.getServer());
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        resetThrottles();
    }
}
