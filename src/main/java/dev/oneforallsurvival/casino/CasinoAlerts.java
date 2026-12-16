package dev.oneforallsurvival.casino;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.call.PhoneCarriers;
import dev.oneforallsurvival.phone.call.ShareService;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * L'alerte de trésorerie d'un casino (feature 121, partie « en jeu » du lot C1). Elle part quand un rachat est refusé
 * parce que le coffre ne peut pas payer, et, par prévention, quand la valeur des jetons en circulation dépasse le coffre.
 * Elle prévient les gérants du casino, le maire et l'équipe (opérateurs de niveau 2 et plus) : message en jeu, notification
 * sur le téléphone de qui en porte un, avis gardé à la connexion pour un absent, ligne au registre du casino. La règle
 * « pas d'avalanche » est {@link AlertState}. Fil du serveur seulement.
 *
 * <p>L'envoi sur Discord (lot C7, {@code casino.discord.DiscordAlerts}) s'abonne par {@link #addListener} : il reçoit
 * chaque message, avec le casino, le genre, la cause et la position du coffre. Les abonnés sont appelés dans le fil du
 * serveur et ne doivent rien y attendre.
 */
public final class CasinoAlerts {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String MESSAGE = "message.oneforallsurvival.casino.alert.";
    private static final float CHIME_VOLUME = 0.5F;
    private static final float CHIME_PITCH = 1.3F;

    /** Pourquoi le message part : un rachat refusé, les jetons au-dessus du coffre, un rappel groupé ou la fin de l'alerte. */
    public enum Cause { REFUSED, ABOVE, REMINDER, RECOVERED }

    /** Ce qu'un abonné (l'envoi sur Discord, lot C7) reçoit pour chaque message d'alerte envoyé. */
    public record AlertEvent(String casino, AlertState.Kind kind, Component text, Optional<GlobalPos> position,
            long vault, long circulation, Cause cause) {}

    @FunctionalInterface
    public interface Listener {
        void onAlert(MinecraftServer server, AlertEvent event);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private CasinoAlerts() {}

    public static void addListener(Listener listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    // ---------------------------------------------------------------------------------------------
    // Évènements
    // ---------------------------------------------------------------------------------------------

    /** Un rachat de {@code units} unités de jeton refusé à ce joueur : le coffre ne pouvait pas payer. */
    public static void onRefused(MinecraftServer server, String casino, String playerName, long units, long missing) {
        CasinoAccounts accounts = CasinoAccounts.get(server);
        long vault = accounts.total(casino);
        long circulation = accounts.circulationValue(casino);
        long now = EconomyClock.now();
        accounts.note(casino, new CasinoLedger.Line(now, null, playerName, CasinoLedger.Kind.REFUSED, missing,
                units + " jetons"));
        long need = vault + missing;
        AlertState.Step step = accounts.alert(casino).onShortage(now, need);
        accounts.alertChanged();
        if (step.kind() == AlertState.Kind.FIRST) {
            send(server, accounts, casino, AlertState.Kind.FIRST, Cause.REFUSED, Component.translatable(MESSAGE + "refused",
                    display(accounts, casino), units, playerName, CoinMath.format(missing), CoinMath.format(vault),
                    CoinMath.format(circulation)), vault, circulation);
        }
    }

    /**
     * Relit la trésorerie après tout mouvement (vente, rachat, dépôt, retrait, lancer) : alerte préventive quand les
     * jetons en circulation dépassent le coffre, message de fin quand il les couvre de nouveau.
     */
    public static void evaluate(MinecraftServer server, String casino) {
        CasinoAccounts accounts = CasinoAccounts.get(server);
        long vault = accounts.total(casino);
        long circulation = accounts.circulationValue(casino);
        AlertState state = accounts.alert(casino);
        long required = Math.max(circulation, state.refusedNeed());
        long now = EconomyClock.now();
        if (vault < required) {
            if (!state.isShort() && circulation > vault) {
                state.onShortage(now, circulation);
                accounts.alertChanged();
                send(server, accounts, casino, AlertState.Kind.FIRST, Cause.ABOVE, Component.translatable(MESSAGE + "above",
                        display(accounts, casino), CoinMath.format(vault), CoinMath.format(circulation)), vault,
                        circulation);
            } else if (state.isShort() && circulation > vault) {
                // Déjà à court : un nouveau mouvement qui n'améliore rien compte pour le rappel groupé.
                accounts.alertChanged();
            }
        } else if (state.isShort()) {
            state.onRecovered();
            accounts.alertChanged();
            send(server, accounts, casino, AlertState.Kind.RECOVERED, Cause.RECOVERED, Component.translatable(MESSAGE + "recovered",
                    display(accounts, casino), CoinMath.format(vault), CoinMath.format(circulation)), vault,
                    circulation);
        }
    }

    /** Une fois par seconde : les rappels groupés dus. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 0) {
            return;
        }
        remind(event.getServer());
    }

    /** Les rappels dus à l'heure de l'horloge de l'économie (appelé par le tic, et par les essais). */
    public static void remind(MinecraftServer server) {
        CasinoAccounts accounts = CasinoAccounts.get(server);
        long now = EconomyClock.now();
        for (String casino : accounts.names()) {
            AlertState.Step step = accounts.alert(casino).onTick(now, CasinoConfig.reminderMillis());
            if (step.kind() == AlertState.Kind.REMINDER) {
                accounts.alertChanged();
                long vault = accounts.total(casino);
                long circulation = accounts.circulationValue(casino);
                send(server, accounts, casino, AlertState.Kind.REMINDER, Cause.REMINDER, Component.translatable(MESSAGE + "reminder",
                        display(accounts, casino), step.grouped(), CoinMath.format(vault),
                        CoinMath.format(circulation)), vault, circulation);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi
    // ---------------------------------------------------------------------------------------------

    private static String display(CasinoAccounts accounts, String casino) {
        return accounts.displayName(casino).orElse(casino);
    }

    /** Ceux qu'une alerte de ce casino prévient : ses gérants, le maire et les opérateurs de niveau 2 et plus. */
    public static Set<UUID> recipients(MinecraftServer server, String casino) {
        Set<UUID> out = new LinkedHashSet<>(CasinoAccounts.get(server).managers(casino));
        RoleSavedData.get(server).book().mayor().ifPresent(out::add);
        net.minecraft.server.players.ServerOpList ops = server.getPlayerList().getOps();
        if (server.getProfileCache() != null) {
            for (String name : server.getPlayerList().getOpNames()) {
                server.getProfileCache().get(name).ifPresent(profile -> {
                    ServerOpListEntry entry = ops.get(profile);
                    if (entry != null && entry.getLevel() >= 2) {
                        out.add(profile.getId());
                    }
                });
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof FakePlayer) && player.hasPermissions(2)) {
                out.add(player.getUUID());
            }
        }
        return out;
    }

    private static void send(MinecraftServer server, CasinoAccounts accounts, String casino, AlertState.Kind kind,
            Cause cause, Component text, long vault, long circulation) {
        long now = EconomyClock.now();
        boolean recovered = kind == AlertState.Kind.RECOVERED;
        accounts.note(casino, new CasinoLedger.Line(now, null, "", recovered ? CasinoLedger.Kind.RECOVERED
                : CasinoLedger.Kind.ALERT, circulation, text.getString()));
        String json = Component.Serializer.toJson(text);
        for (UUID id : recipients(server, casino)) {
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            if (online != null && !(online instanceof FakePlayer)) {
                deliver(online, text);
            } else {
                accounts.addNotice(id, json);
            }
        }
        LOGGER.warn("Casino {} : {} (coffre {} cuivres, jetons en circulation {} cuivres)", casino, kind, vault,
                circulation);
        AlertEvent event = new AlertEvent(casino, kind, text, accounts.position(casino), vault, circulation, cause);
        for (Listener listener : LISTENERS) {
            try {
                listener.onAlert(server, event);
            } catch (RuntimeException e) {
                LOGGER.warn("Casino : un abonné de l'alerte a échoué", e);
            }
        }
    }

    /** Le message en jeu, et la notification du téléphone (barre d'action et carillon) pour qui en porte un. */
    private static void deliver(ServerPlayer player, Component text) {
        player.sendSystemMessage(text);
        if (PhoneCarriers.first(player, stack -> true).isPresent()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "phone"), true);
            if (player.connection != null) {
                player.connection.send(new ClientboundSoundPacket(ShareService.OFFER_SOUND, SoundSource.PLAYERS,
                        player.getX(), player.getY(), player.getZ(), CHIME_VOLUME, CHIME_PITCH,
                        player.getRandom().nextLong()));
            }
        }
    }

    /** À la connexion : les alertes gardées pendant l'absence. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        for (String json : CasinoAccounts.get(player.server).takeNotices(player.getUUID())) {
            Component text = Component.Serializer.fromJson(json);
            if (text != null) {
                player.sendSystemMessage(text);
            }
        }
    }

    @Nullable
    static Component parse(String json) {
        return Component.Serializer.fromJson(json);
    }
}
