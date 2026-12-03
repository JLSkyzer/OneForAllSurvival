package dev.oneforallsurvival.identity;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.mixin.PlayerInfoUpdatePacketAccessor;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PermissionsChangedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de la cagoule : la liste des joueurs (Tab), le chat et les messages de mort nomment « Inconnu masqué »
 * un joueur qui cache son nom ({@link NameVisibility#hidesName}), pour tout joueur hors de l'équipe
 * ({@link NameVisibility#seesRealNames}). Le serveur garde partout le vrai nom (journal du serveur, commandes) : seuls
 * les paquets envoyés à un joueur hors équipe sont réécrits, un par un, à l'envoi
 * ({@code ServerGamePacketListenerImplMixin}). Le nom du profil reste dans le paquet d'ajout à la liste (peau du
 * joueur) : un client modifié pourrait le lire.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class MaskedNames {

    /** Les joueurs dont le niveau de permission vient de changer : leur liste est renvoyée au tic suivant. */
    private static final Set<UUID> PERMISSIONS_CHANGED = new HashSet<>();

    private MaskedNames() {}

    /** Le paquet tel que {@code viewer} doit le recevoir ; le même objet si rien n'est à cacher. */
    public static Packet<?> forViewer(ServerPlayer viewer, Packet<?> packet) {
        if (viewer == null || !concerned(packet)) {
            return packet;
        }
        MinecraftServer server = viewer.getServer();
        if (server == null || NameVisibility.seesRealNames(viewer)) {
            return packet;
        }
        if (server.getPlayerList().getPlayers().stream().noneMatch(NameVisibility::hidesName)) {
            return packet;
        }
        Predicate<UUID> masked = id -> NameVisibility.hidesName(server.getPlayerList().getPlayer(id));
        return rewrite(packet, masked);
    }

    private static boolean concerned(Packet<?> packet) {
        return packet instanceof ClientboundSystemChatPacket || packet instanceof ClientboundPlayerChatPacket
                || packet instanceof ClientboundDisguisedChatPacket || packet instanceof ClientboundPlayerCombatKillPacket
                || packet instanceof ClientboundPlayerInfoUpdatePacket;
    }

    /** Réécrit le paquet : les noms des joueurs que {@code masked} retient deviennent « Inconnu masqué ». */
    public static Packet<?> rewrite(Packet<?> packet, Predicate<UUID> masked) {
        if (packet instanceof ClientboundSystemChatPacket p) {
            Component content = NameVisibility.mask(p.content(), masked);
            return content == p.content() ? p : new ClientboundSystemChatPacket(content, p.overlay());
        }
        if (packet instanceof ClientboundPlayerChatPacket p) {
            ChatType.BoundNetwork type = mask(p.chatType(), masked);
            return type == p.chatType() ? p : new ClientboundPlayerChatPacket(p.sender(), p.index(), p.signature(),
                    p.body(), p.unsignedContent(), p.filterMask(), type);
        }
        if (packet instanceof ClientboundDisguisedChatPacket p) {
            Component message = NameVisibility.mask(p.message(), masked);
            ChatType.BoundNetwork type = mask(p.chatType(), masked);
            return message == p.message() && type == p.chatType() ? p : new ClientboundDisguisedChatPacket(message, type);
        }
        if (packet instanceof ClientboundPlayerCombatKillPacket p) {
            Component message = NameVisibility.mask(p.getMessage(), masked);
            return message == p.getMessage() ? p : new ClientboundPlayerCombatKillPacket(p.getPlayerId(), message);
        }
        if (packet instanceof ClientboundPlayerInfoUpdatePacket p
                && p.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME)
                && p.entries().stream().anyMatch(e -> masked.test(e.profileId()))) {
            List<ClientboundPlayerInfoUpdatePacket.Entry> entries = p.entries().stream()
                    .map(e -> masked.test(e.profileId()) ? new ClientboundPlayerInfoUpdatePacket.Entry(e.profileId(),
                            e.profile(), e.listed(), e.latency(), e.gameMode(), NameVisibility.maskedName(),
                            e.chatSession()) : e)
                    .toList();
            // Une copie : le même paquet part aussi vers l'équipe, qui doit garder les vrais noms.
            ClientboundPlayerInfoUpdatePacket copy = new ClientboundPlayerInfoUpdatePacket(p.actions(), List.of());
            ((PlayerInfoUpdatePacketAccessor) copy).oneforall$setEntries(entries);
            return copy;
        }
        return packet;
    }

    private static ChatType.BoundNetwork mask(ChatType.BoundNetwork type, Predicate<UUID> masked) {
        Component name = NameVisibility.mask(type.name(), masked);
        Component target = NameVisibility.mask(type.targetName(), masked);
        return name == type.name() && target == type.targetName() ? type
                : new ChatType.BoundNetwork(type.chatType(), name, target);
    }

    /** Mettre ou ôter la cagoule change le nom du Tab : le serveur le renvoie à tous, réécrit pour chacun. */
    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot() == EquipmentSlot.HEAD && event.getEntity() instanceof ServerPlayer player
                && NameVisibility.hides(event.getFrom()) != NameVisibility.hides(event.getTo())) {
            sendTabName(player);
        }
    }

    /**
     * Renvoie à tous le nom du Tab de {@code player}. {@code refreshTabListName} n'envoie rien quand le nom du serveur ne
     * change pas (sans surnom, il reste vide) : la cagoule ne change que ce qu'on lit, d'où cet envoi sans condition.
     */
    private static void sendTabName(ServerPlayer player) {
        player.refreshTabListName();
        player.server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, player));
    }

    /** Après la mort, la cagoule est tombée (ou gardée) : le Tab suit le joueur réapparu. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendTabName(player);
        }
    }

    /** Entrer dans l'équipe ou en sortir change ce qu'on lit du Tab ; l'événement précède le changement. */
    @SubscribeEvent
    public static void onPermissionsChanged(PermissionsChangedEvent event) {
        PERMISSIONS_CHANGED.add(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PERMISSIONS_CHANGED.isEmpty()) {
            return;
        }
        var players = event.getServer().getPlayerList();
        for (UUID id : PERMISSIONS_CHANGED) {
            ServerPlayer viewer = players.getPlayer(id);
            if (viewer != null) {
                viewer.connection.send(new ClientboundPlayerInfoUpdatePacket(
                        EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), players.getPlayers()));
            }
        }
        PERMISSIONS_CHANGED.clear();
    }
}
