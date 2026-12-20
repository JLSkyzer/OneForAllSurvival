package dev.oneforallsurvival.phone.message;

import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.call.DialThrottle;
import dev.oneforallsurvival.phone.call.PhoneCarriers;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.net.TrafficHandle;
import dev.oneforallsurvival.phone.net.TrafficKind;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.slf4j.Logger;

/**
 * Les messages côté serveur (feature 96, lot T3, tâche 9), sans paquet ni page : envoyer, renvoyer un message non
 * distribué, signaler qu'on écrit. La page et le repli écoutent par {@link #addListener} (tâche 10).
 *
 * <p>Le serveur fait foi : un message distribué est rangé en deux exemplaires, de même identifiant, dans les
 * conversations de la carte de l'expéditeur ({@code OUT}, {@code SENT}) et de celle du destinataire ({@code IN}, non
 * lu) : {@link PhoneMessages}. Un message qui ne part pas est rangé chez l'expéditeur seul, {@code UNDELIVERED}, et se
 * renvoie ({@link #resend}). Le trajet passe par {@link PhoneNetwork#route}, qui juge l'expéditeur avant de rien dire du
 * destinataire. Un destinataire hors ligne (ou dont le téléphone n'est pas porté, à plat ou en mode avion) reçoit quand
 * même : le serveur garde la conversation et il la lit à sa prochaine ouverture ; seul un destinataire hors de portée
 * (hors des antennes de son opérateur, antenne hors tension, carte suspendue, opérateur supprimé) ne reçoit pas. Un
 * numéro qui n'existe pas donne l'échec d'un destinataire hors de portée : le texte ne dit pas qu'il n'existe pas.
 *
 * <p>Une poignée de trafic {@link TrafficKind#MESSAGE} est ouverte sur le trajet le temps de la distribution et fermée
 * dans le même appel ({@code finally}) ; le coût en FE est celui de {@link PhoneNetwork#messageSent}, une fois. Sans
 * porteur connecté il n'y a pas de trajet complet, donc ni poignée ni coût. Fil du serveur seulement ; ni numéro, ni
 * carte, ni jeton, ni texte de message dans un journal.
 */
public final class MessageService {

    public static final String MESSAGE = "message.oneforallsurvival.message.";

    /** Fenêtre du frein des envois : une minute de tics serveur. */
    private static final int SEND_WINDOW_TICKS = 1_200;
    /** Un signal « il écrit » par joueur toutes les deux secondes. */
    private static final int TYPING_WINDOW_TICKS = 40;
    /** Période de l'oubli des entrées sorties des fenêtres des freins (tics). */
    private static final int PURGE_PERIOD = 20;

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Les issues d'un envoi. {@code NO_PHOTO} (lot T4, tâche 7) : la photo à joindre n'est pas dans la galerie du
     * téléphone de l'expéditeur, ou n'existe plus (retirée par l'équipe) ; rien n'est rangé. {@code BAD_VOICE} : le
     * vocal envoyé est refusé (trop gros, trop long, illisible, mémoire du serveur pleine) ; rien n'est rangé.
     */
    public enum Outcome { DELIVERED, UNDELIVERED, BAD_NUMBER, SELF, EMPTY, TOO_FAST, FULL, NO_PHOTO, BAD_VOICE }

    /**
     * L'issue d'un envoi.
     *
     * @param message ce que l'expéditeur lit ; nul quand le message est distribué, ou quand rien n'est dit
     */
    public record Send(Outcome outcome, @Nullable Component message) {}

    private static final DialThrottle SENDS = new DialThrottle(SEND_WINDOW_TICKS);
    private static final DialThrottle TYPINGS = new DialThrottle(TYPING_WINDOW_TICKS);
    private static final List<MessageListener> LISTENERS = new CopyOnWriteArrayList<>();

    private MessageService() {}

    private static int now(MinecraftServer server) {
        return server.getTickCount();
    }

    public static void addListener(MessageListener listener) {
        LISTENERS.add(listener);
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code sender} écrit {@code rawText} au numéro {@code rawNumber} (avec ou sans espaces) depuis {@code phone}, qu'il
     * porte.
     *
     * <p>Dans cet ordre : frein ({@code messagesPerMinute} par minute, tout envoi compte, même raté) ; numéro ; son
     * propre numéro ; texte ({@link MessageRules#cleanText}) ; puis le trajet. Un envoi qui échoue après le texte laisse
     * le message chez l'expéditeur, {@code UNDELIVERED}, avec le motif dans {@link Send#message()}.
     */
    public static Send send(ServerPlayer sender, ItemStack phone, boolean airplane, String rawNumber, String rawText) {
        return run(sender, phone, airplane, rawNumber, rawText, null, null, null);
    }

    /**
     * {@code sender} envoie une position, un vocal ou un contact ({@code extra}, bouton « + » de Messages) au numéro
     * {@code rawNumber} : mêmes contrôles et même frein qu'un message. Un vocal doit déjà être rangé sur le disque par
     * l'appelant ({@code VoiceNotes}), qui le retire si l'envoi n'est pas rangé. Un vocal coûte comme une photo.
     */
    public static Send sendExtra(ServerPlayer sender, ItemStack phone, boolean airplane, String rawNumber, Extra extra) {
        return run(sender, phone, airplane, rawNumber, "", null, null, extra);
    }

    /**
     * {@code sender} envoie une photo de la galerie de {@code phone}, avec ou sans légende ({@code rawText}, qui peut
     * être vide), au numéro {@code rawNumber} (lot T4, tâche 7). Mêmes contrôles et même frein qu'un message : la
     * photo doit être dans la galerie du téléphone porté et exister encore, sinon {@link Outcome#NO_PHOTO} (rien n'est
     * rangé ni compté au quota de personne : une photo envoyée est déjà au serveur). Le trajet coûte
     * {@code antennaPhotoMessageFe} à chaque antenne, au lieu de {@code antennaMessageFe}.
     */
    public static Send sendPhoto(ServerPlayer sender, ItemStack phone, boolean airplane, String rawNumber, UUID photo,
            String rawText) {
        return run(sender, phone, airplane, rawNumber, rawText, null, photo, null);
    }

    /**
     * Rejoue un message resté {@code UNDELIVERED} dans la conversation avec {@code number} : s'il part, il remplace
     * l'ancien (même identifiant, daté d'à présent) ; sinon il reste tel quel. Compte dans le frein des envois.
     * {@code EMPTY} si ce message n'est pas un message non distribué de cette conversation.
     */
    public static Send resend(ServerPlayer sender, ItemStack phone, boolean airplane, String number, UUID messageId) {
        return run(sender, phone, airplane, number, null, messageId, null, null);
    }

    /**
     * {@code sender} est en train d'écrire à {@code number} : le signal est relayé aux écouteurs si le destinataire est
     * connecté, porte son téléphone (carte active, batterie, hors mode avion) et qu'un trajet existe depuis l'antenne de
     * l'expéditeur. Un signal par joueur toutes les deux secondes ; rien n'est gardé, aucun message.
     */
    public static void typing(ServerPlayer sender, ItemStack phone, boolean airplane, String number) {
        if (!usable(sender)) {
            return;
        }
        MinecraftServer server = sender.server;
        if (!TYPINGS.allow(sender.getUUID(), now(server), 1)) {
            return;
        }
        Optional<String> to = SimNumbers.parse(number);
        Optional<SimCard> mine = lineOf(server, sender, phone);
        if (to.isEmpty() || mine.isEmpty() || mine.get().number().equals(to.get())) {
            return;
        }
        Optional<PhoneCarriers.Carrier> carrier = carrierOf(server, to.get());
        if (carrier.isEmpty() || carrier.get().player() == sender) {
            return;
        }
        Either<RelayPlanner.Route, RelayFailure> route = PhoneNetwork.route(server, sender, phone, airplane, to.get(),
                where(carrier.get().player()));
        Optional<SimCard> target = PhoneNetwork.lineOf(server, to.get());
        if (route.left().isPresent() && target.isPresent()) {
            announce(listener -> listener.typing(carrier.get().player().getUUID(), target.get().phoneId(),
                    target.get().simId(), mine.get().number()));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi
    // ---------------------------------------------------------------------------------------------

    private static Send run(ServerPlayer sender, ItemStack phone, boolean airplane, String rawNumber,
            @Nullable String rawText, @Nullable UUID replaces, @Nullable UUID photo, @Nullable Extra extraIn) {
        if (!usable(sender)) {
            return new Send(Outcome.UNDELIVERED, null);
        }
        MinecraftServer server = sender.server;
        if (!SENDS.allow(sender.getUUID(), now(server), PhoneConfig.messagesPerMinute())) {
            return refused(Outcome.TOO_FAST, "too_fast");
        }
        Optional<String> number = SimNumbers.parse(rawNumber);
        if (number.isEmpty()) {
            return refused(Outcome.BAD_NUMBER, "bad_number");
        }
        Optional<SimCard> mine = lineOf(server, sender, phone);
        if (mine.isPresent() && mine.get().number().equals(number.get())) {
            return refused(Outcome.SELF, "self");
        }
        PhoneMessages store = PhoneMessages.get(server);
        Optional<String> text;
        UUID id;
        UUID cited = photo;
        Extra extra = extraIn;
        if (replaces == null) {
            text = photo == null && extra == null ? MessageRules.cleanText(rawText) : MessageRules.cleanCaption(rawText);
            id = UUID.randomUUID();
        } else {
            Optional<Message> old = mine.flatMap(card -> store.find(card.simId(), number.get(), replaces))
                    .filter(m -> m.dir() == Message.Direction.OUT && m.status() == Message.Status.UNDELIVERED);
            text = old.map(Message::text);
            cited = old.map(Message::photo).orElse(null);
            extra = old.map(Message::extra).orElse(null);
            id = replaces;
        }
        if (text.isEmpty()) {
            return refused(Outcome.EMPTY, "empty");
        }
        if (cited != null && !(replaces == null ? mayAttach(server, phone, cited)
                : PhotoAccess.staffMaySee(server, cited))) {
            // Une photo hors de la galerie du téléphone, ou retirée : la même réponse (rien ne dit laquelle).
            return refused(Outcome.NO_PHOTO, "no_photo");
        }
        if (mine.isEmpty()) {
            // Aucune ligne à laquelle ranger le message : le téléphone n'est pas à lui, ou sans carte.
            return new Send(Outcome.UNDELIVERED,
                    new RelayFailure(RelayFailure.Reason.CALLER_SIM_INACTIVE, "").describe());
        }
        Outgoing out = new Outgoing(server, store, mine.get(), number.get(), text.get(), id, replaces != null, cited, extra);
        if (PhoneItem.stored(phone) <= 0) {
            return out.undelivered(Component.translatable(PhoneService.MESSAGE + "battery_empty"));
        }
        Optional<SimCard> target = PhoneNetwork.lineOf(server, number.get());
        Optional<PhoneCarriers.Carrier> carrier = carrierOf(server, number.get());
        if (carrier.isPresent() && carrier.get().player() == sender) {
            return refused(Outcome.SELF, "self");
        }
        Either<RelayPlanner.Route, RelayFailure> route = PhoneNetwork.route(server, sender, phone, airplane,
                number.get(), carrier.map(c -> where(c.player())).orElse(null));
        if (route.left().isPresent()) {
            return out.deliver(target.orElse(null), carrier.orElse(null), route.left().get());
        }
        RelayFailure failure = route.right().get();
        if (failure.reason() == RelayFailure.Reason.CALLEE_NO_COVERAGE && carrier.isEmpty() && target.isPresent()) {
            // Tout est en règle, le destinataire n'est simplement pas là : le serveur garde le message pour lui.
            return out.deliver(target.get(), null, null);
        }
        // Un numéro qui n'existe pas (ou plus) ne se distingue pas d'un destinataire hors de portée.
        RelayFailure shown = failure.reason() == RelayFailure.Reason.CALLEE_UNKNOWN
                ? new RelayFailure(RelayFailure.Reason.CALLEE_NO_COVERAGE, "") : failure;
        return out.undelivered(shown.describe());
    }

    /** Un envoi en cours : ce qu'il faut pour le ranger, distribué ou non. */
    private static final class Outgoing {
        private final MinecraftServer server;
        private final PhoneMessages store;
        private final SimCard mine;
        private final String number;
        private final String text;
        private final UUID id;
        private final boolean resend;
        @Nullable private final UUID photo;
        @Nullable private final Extra extra;

        private Outgoing(MinecraftServer server, PhoneMessages store, SimCard mine, String number, String text,
                UUID id, boolean resend, @Nullable UUID photo, @Nullable Extra extra) {
            this.extra = extra;
            this.server = server;
            this.store = store;
            this.mine = mine;
            this.number = number;
            this.text = text;
            this.id = id;
            this.resend = resend;
            this.photo = photo;
        }

        /** Le message reste chez l'expéditeur, non distribué (un renvoi qui échoue encore ne change rien). */
        private Send undelivered(Component why) {
            if (!resend) {
                Message message = new Message(id, Message.Direction.OUT, text, EconomyClock.now(),
                        Message.Status.UNDELIVERED, photo, extra);
                if (!store.add(mine.simId(), number, message, false)) {
                    return refused(Outcome.FULL, "full");
                }
            }
            return new Send(Outcome.UNDELIVERED, why);
        }

        /**
         * Distribue : une entrée {@code OUT}/{@code SENT} chez l'expéditeur (qui remplace l'ancienne d'un renvoi), une
         * entrée {@code IN} non lue chez le destinataire, même identifiant. Rien n'est écrit si l'un des deux est plein.
         * Avec un trajet, la poignée de trafic est ouverte puis fermée ici même.
         */
        private Send deliver(@Nullable SimCard target, @Nullable PhoneCarriers.Carrier carrier,
                @Nullable RelayPlanner.Route route) {
            if (target == null) {
                return undelivered(new RelayFailure(RelayFailure.Reason.CALLEE_NO_COVERAGE, "").describe());
            }
            boolean senderRoom = resend
                    || store.room(mine.simId(), number, Message.Direction.OUT) == PhoneMessages.Room.YES;
            if (!senderRoom
                    || store.room(target.simId(), mine.number(), Message.Direction.IN) != PhoneMessages.Room.YES) {
                return refused(Outcome.FULL, "full");
            }
            TrafficHandle handle = route == null ? null : PhoneNetwork.openTraffic(server, route, TrafficKind.MESSAGE);
            try {
                if (route != null) {
                    if (photo == null && (extra == null || extra.kind() != Extra.Kind.VOICE)) {
                        PhoneNetwork.messageSent(server, route);
                    } else {
                        PhoneNetwork.photoMessageSent(server, route);
                    }
                }
                long at = EconomyClock.now();
                if (resend) {
                    store.remove(mine.simId(), number, id);
                }
                store.add(mine.simId(), number, new Message(id, Message.Direction.OUT, text, at,
                        Message.Status.SENT, photo, extra), false);
                Message incoming = new Message(id, Message.Direction.IN, text, at, Message.Status.SENT, photo, extra);
                store.add(target.simId(), mine.number(), incoming, true);
                if (carrier != null) {
                    announce(listener -> listener.delivered(carrier.player().getUUID(), target.phoneId(),
                            target.simId(), mine.number(), incoming));
                }
            } finally {
                if (handle != null) {
                    handle.close();
                }
            }
            return new Send(Outcome.DELIVERED, null);
        }
    }

    private static Send refused(Outcome outcome, String key) {
        return new Send(outcome, Component.translatable(MESSAGE + key));
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** La photo est dans la galerie du téléphone porté et existe encore (non retirée par l'équipe). */
    private static boolean mayAttach(MinecraftServer server, ItemStack phone, UUID photo) {
        return PhotoAccess.staffMaySee(server, photo) && PhoneItem.phoneId(phone)
                .filter(phoneId -> PhoneGallery.get(server).contains(phoneId, photo)).isPresent();
    }

    private static boolean usable(@Nullable ServerPlayer player) {
        return player != null && !(player instanceof FakePlayer) && player.isAlive();
    }

    /**
     * La ligne (carte active ou suspendue) du téléphone que ce joueur porte réellement ; vide si la pile n'est pas un
     * téléphone qu'il a sur lui (le paquet de la tâche 10 passe la pile qu'il tient, jamais une pile du client).
     */
    private static Optional<SimCard> lineOf(MinecraftServer server, ServerPlayer player, @Nullable ItemStack phone) {
        if (phone == null || phone.isEmpty() || !(phone.getItem() instanceof PhoneItem)) {
            return Optional.empty();
        }
        return PhoneItem.phoneId(phone).flatMap(phoneId -> PhoneCarriers.holding(player, phoneId))
                .flatMap(held -> PhoneSims.line(server, phone));
    }

    /**
     * Le porteur connecté de la carte de ce numéro qui peut recevoir tout de suite : en vie, hors mode avion, batterie
     * non vide, carte active logée dans la pile.
     */
    private static Optional<PhoneCarriers.Carrier> carrierOf(MinecraftServer server, String number) {
        return PhoneNetwork.lineOf(server, number).flatMap(card -> PhoneCarriers.find(server, card.phoneId(),
                (player, stack) -> player.isAlive() && !PhoneData.get(server).record(card.phoneId()).airplane()
                        && PhoneItem.stored(stack) > 0
                        && PhoneSims.line(server, stack).map(SimCard::simId).filter(card.simId()::equals).isPresent()));
    }

    private static GlobalPos where(ServerPlayer player) {
        return GlobalPos.of(player.level().dimension(), player.blockPosition());
    }

    private static void announce(Consumer<MessageListener> call) {
        for (MessageListener listener : LISTENERS) {
            try {
                call.accept(listener);
            } catch (RuntimeException e) {
                LOGGER.error("Un écouteur des messages a échoué", e);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Bus de Forge
    // ---------------------------------------------------------------------------------------------

    /** Inscrit l'oubli des freins sur {@code bus} : le mod le fait sur le bus de Forge, les essais sur un bus à part. */
    public static void register(IEventBus bus) {
        bus.addListener(MessageService::onServerTick);
        bus.addListener(MessageService::onServerStopping);
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.getServer().getTickCount() % PURGE_PERIOD == 0) {
            SENDS.purge(now(event.getServer()));
            TYPINGS.purge(now(event.getServer()));
        }
    }

    /** Arrêt du serveur : les freins sont oubliés (les conversations, elles, sont écrites par le monde). */
    public static void onServerStopping(ServerStoppingEvent event) {
        SENDS.clear();
        TYPINGS.clear();
    }
}
