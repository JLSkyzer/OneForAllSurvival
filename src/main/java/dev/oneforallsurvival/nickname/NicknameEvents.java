package dev.oneforallsurvival.nickname;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le nom affiché suit le surnom. {@code NameFormat} fait le nom d'affichage (chat, messages de mort, plaque de nom : le
 * rendu lit {@code Player.getDisplayName}) et se lit des deux côtés : le serveur dans les données du monde, le client
 * dans la copie que le serveur lui envoie ({@link NicknameView}). {@code TabListNameFormat} fait la liste des joueurs,
 * décidée par le serveur.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class NicknameEvents {

    private NicknameEvents() {}

    private static Optional<String> nicknameOf(Player player) {
        if (player.level().isClientSide) {
            return NicknameView.nickname(player.getUUID());
        }
        if (player instanceof ServerPlayer server && server.getServer() != null) {
            return NicknameService.nicknameOf(server.getServer(), player.getUUID());
        }
        return Optional.empty();
    }

    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        nicknameOf(event.getEntity()).ifPresent(nick -> event.setDisplayname(
                Component.literal(nick).withStyle(event.getDisplayname().getStyle())));
    }

    @SubscribeEvent
    public static void onTabListName(PlayerEvent.TabListNameFormat event) {
        nicknameOf(event.getEntity()).ifPresent(nick -> event.setDisplayName(Component.literal(nick)));
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            NicknameService.noteLogin(player);
            NicknameService.sendOnLogin(player);
        }
    }
}
