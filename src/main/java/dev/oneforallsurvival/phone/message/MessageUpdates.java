package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.call.PhoneDirectory;
import dev.oneforallsurvival.phone.call.ShareService;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Ce que les porteurs reçoivent de leurs messages (lot T3, tâche 10), écran fermé compris : la liste des conversations
 * poussée à la livraison d'un message (écouteur de {@link MessageService}), « X écrit… » (seulement pendant qu'un écran
 * déverrouillé est ouvert sur le téléphone du destinataire), et, écran fermé, « Message de <nom ou numéro> » en barre
 * d'action avec le son de notification que le mod a déjà (celui d'une offre de numéro, {@link ShareService#OFFER_SOUND}),
 * joué pour le seul destinataire, doucement. Aucun nouveau son. Fil du serveur seulement ; ni numéro ni texte dans un
 * journal.
 */
public final class MessageUpdates {

    /** Clé du message en barre d'action : « Message de %s ». */
    public static final String INCOMING = MessageService.MESSAGE + "incoming";
    private static final float CHIME_VOLUME = 0.5f;
    private static final float CHIME_PITCH = 1.3f;

    private static final MessageListener LISTENER = new MessageListener() {
        @Override
        public void delivered(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber, Message message) {
            onDelivered(recipientPlayer, phoneId, simId, fromNumber);
        }

        @Override
        public void typing(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber) {
            onTyping(recipientPlayer, phoneId, simId, fromNumber);
        }
    };

    private static boolean installed;

    private MessageUpdates() {}

    /** Écoute les messages ({@link MessageService#addListener}) ; une fois. */
    public static void install() {
        if (!installed) {
            installed = true;
            MessageService.addListener(LISTENER);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Vues
    // ---------------------------------------------------------------------------------------------

    /** Les conversations de cette carte (aucune sans carte), la plus récente d'abord. */
    static PhoneMessageStatePacket list(MinecraftServer server, @Nullable SimCard line) {
        if (line == null) {
            return PhoneMessageStatePacket.list(List.of());
        }
        return list(server, line.simId());
    }

    static PhoneMessageStatePacket list(MinecraftServer server, UUID simId) {
        PhoneDirectory directory = PhoneDirectory.get(server);
        List<PhoneMessageStatePacket.Chat> chats = new ArrayList<>();
        for (PhoneMessages.Conversation c : PhoneMessages.get(server).conversations(simId)) {
            Message last = c.last();
            chats.add(new PhoneMessageStatePacket.Chat(c.number(), directory.nameOf(simId, c.number()).orElse(""),
                    last.text(), last.atMillis(), last.dir() == Message.Direction.OUT,
                    last.status() == Message.Status.UNDELIVERED, c.unread(), last.photo() != null,
                    last.extra() == null ? null : last.extra().kind()));
        }
        return PhoneMessageStatePacket.list(chats);
    }

    /** Le fil de cette carte avec ce numéro (dix chiffres), du plus ancien au plus récent. */
    static PhoneMessageStatePacket thread(MinecraftServer server, SimCard line, String number) {
        List<PhoneMessageStatePacket.Line> lines = new ArrayList<>();
        for (Message m : PhoneMessages.get(server).thread(line.simId(), number)) {
            lines.add(new PhoneMessageStatePacket.Line(m.id(), m.dir() == Message.Direction.OUT, m.text(),
                    m.atMillis(), m.status() == Message.Status.UNDELIVERED, m.photo(),
                    m.photo() != null && !PhotoAccess.staffMaySee(server, m.photo()), m.extra(),
                    m.extra() != null && m.extra().kind() == Extra.Kind.VOICE
                            && !dev.oneforallsurvival.phone.vocal.VoiceNotes.exists(server, m.extra().ref())));
        }
        return PhoneMessageStatePacket.thread(number,
                PhoneDirectory.get(server).nameOf(line.simId(), number).orElse(""), lines);
    }

    static void send(ServerPlayer player, PhoneMessageStatePacket packet) {
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    // ---------------------------------------------------------------------------------------------
    // Écoute des messages
    // ---------------------------------------------------------------------------------------------

    private static void onDelivered(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(recipientPlayer);
        if (player == null) {
            return;
        }
        send(player, list(server, simId));
        if (PhoneService.unlockedOn(player, phoneId)) {
            return; // l'écran ouvert montre lui-même le nouveau message
        }
        String name = PhoneDirectory.get(server).nameOf(simId, fromNumber).orElse("");
        player.displayClientMessage(
                Component.translatable(INCOMING, name.isEmpty() ? SimNumbers.format(fromNumber) : name), true);
        if (player.connection != null) {
            player.connection.send(new ClientboundSoundPacket(ShareService.OFFER_SOUND, SoundSource.PLAYERS,
                    player.getX(), player.getY(), player.getZ(), CHIME_VOLUME, CHIME_PITCH,
                    player.getRandom().nextLong()));
        }
    }

    private static void onTyping(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(recipientPlayer);
        if (player == null || !PhoneService.unlockedOn(player, phoneId)) {
            return;
        }
        send(player, PhoneMessageStatePacket.typing(fromNumber,
                PhoneDirectory.get(server).nameOf(simId, fromNumber).orElse("")));
    }
}
