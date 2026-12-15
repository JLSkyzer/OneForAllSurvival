package dev.oneforallsurvival.police.alert;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.DoctorAlerts;
import dev.oneforallsurvival.medical.MarkerRules;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.alert.AlertMarkersPacket.Marker;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * L'alerte avec repère, écrite une seule fois (cahier du policier, §4 ; lot P5, tâche 1) : une notification aux joueurs
 * <b>d'un rôle donné</b>, connectés, avec un nom, une distance et un <b>repère visible d'eux seuls</b> jusqu'à ce que
 * l'alerte soit close ou expire. Le sifflet, le transmetteur d'alarme et le 17 la lèvent pour le policier, le 15 pour le
 * médecin. Le repère des joueurs à terre du médecin ({@link DoctorAlerts}) garde son propre paquet : les deux listes
 * s'affichent côte à côte chez le client.
 *
 * <p>Une alerte vit {@link AlertConfig#alertMinutes()} minutes du temps du monde. Un joueur du rôle la clôt pour tous en
 * répondant ({@code /police alert respond}, cliquable dans la ligne) ou en arrivant à {@link AlertConfig#arrivalBlocks()}
 * blocs. Elle ne contraint personne, ne désigne personne, ne vit que dans la mémoire du serveur (une relance l'efface).
 * Fil du serveur seulement.
 */
public final class RoleAlerts {

    public static final String MESSAGE = "message.oneforallsurvival.alert.";
    /** Une liste inchangée est revérifiée toutes les ce nombre de tics (une seconde). */
    private static final int PERIOD_TICKS = 20;
    /** Au plus ce nombre d'alertes ouvertes à la fois : la plus ancienne part au-delà. */
    static final int MAX_OPEN = 64;

    /** Ce que chaque joueur a reçu en dernier : seule une liste différente repart. */
    private static final Map<UUID, List<Marker>> SENT = new HashMap<>();
    private static final Map<Integer, Alert> OPEN = new LinkedHashMap<>();
    private static int nextId = 1;
    private static boolean dirty;
    private static int ticks;

    private RoleAlerts() {}

    /** Ce que devient une réponse. */
    public enum Response { RESPONDED, NONE, NOT_ALLOWED }

    // --- Lever une alerte ------------------------------------------------------------------------------------------

    /**
     * Ouvre une alerte pour les joueurs du rôle {@code role}. {@code source} : l'appelant, qui ne la reçoit pas et dont le
     * nom est relu pour chaque lecteur (masqué sous une cagoule, sauf pour l'équipe). {@code chat} : vrai pour écrire la
     * ligne au chat des joueurs du rôle (faux quand le téléphone a déjà écrit la sienne).
     */
    public static Alert raise(MinecraftServer server, String role, AlertKind kind, String label, GlobalPos at,
            @Nullable UUID source, boolean chat) {
        long now = server.overworld().getGameTime();
        Alert alert = new Alert(nextId++, role, kind, AlertRules.cleanLabel(label, AlertRules.MAX_LABEL), at, source, now);
        OPEN.put(alert.id(), alert);
        while (OPEN.size() > MAX_OPEN) {
            OPEN.remove(OPEN.keySet().iterator().next());
        }
        if (chat) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (isRecipient(server, player, alert)) {
                    tell(player, alert);
                }
            }
        }
        dirty = true;
        return alert;
    }

    /** Les alertes ouvertes, la plus ancienne d'abord (pour les essais et les commandes de l'équipe). */
    public static List<Alert> open() {
        return List.copyOf(OPEN.values());
    }

    /** Les alertes ouvertes d'un rôle. */
    public static List<Alert> open(String role) {
        return OPEN.values().stream().filter(a -> a.role().equals(role)).toList();
    }

    /** Pour les essais : tout oublier. */
    public static void clear() {
        OPEN.clear();
        SENT.clear();
        dirty = false;
    }

    // --- Qui reçoit ------------------------------------------------------------------------------------------------

    /** Un joueur du rôle de l'alerte : connecté, vivant, hors {@link FakePlayer}, autre que l'appelant. */
    static boolean isRecipient(MinecraftServer server, ServerPlayer player, Alert alert) {
        return !(player instanceof FakePlayer) && player.isAlive() && !player.getUUID().equals(alert.source())
                && RoleGate.hasRole(RoleSavedData.get(server).book(), player.getUUID(), alert.role());
    }

    /**
     * Le nom d'un joueur tel que ses voisins le lisent, sans lecteur : « Inconnu masqué » sous une cagoule, sinon celui du
     * Tab. Jamais le vrai nom d'un masqué, même pour une personne de l'équipe qui appelle : c'est le repli d'une alerte
     * dont l'appelant s'est déconnecté.
     */
    public static String publicName(ServerPlayer player) {
        if (NameVisibility.hidesName(player)) {
            return NameVisibility.maskedName().getString();
        }
        Component tab = player.getTabListDisplayName();
        return tab != null ? tab.getString() : player.getGameProfile().getName();
    }

    /** Le nom que ce lecteur lit pour l'alerte : l'appelant tel que son Tab le montre, ou l'étiquette du transmetteur. */
    private static String labelFor(MinecraftServer server, ServerPlayer viewer, Alert alert) {
        if (alert.source() != null) {
            ServerPlayer caller = server.getPlayerList().getPlayer(alert.source());
            if (caller != null) {
                return DoctorAlerts.nameSeenBy(viewer, caller);
            }
        }
        return alert.label();
    }

    // --- La ligne de chat ------------------------------------------------------------------------------------------

    private static void tell(ServerPlayer player, Alert alert) {
        MinecraftServer server = player.server;
        boolean same = player.level().dimension().equals(alert.at().dimension());
        Component where = MarkerRules.describe(player.position(), Vec3.atCenterOf(alert.at().pos()), same);
        MutableComponent line = Component.translatable(MESSAGE + "line." + alert.kind().key(),
                labelFor(server, player, alert), where).withStyle(ChatFormatting.RED);
        line.append(Component.literal(" ")).append(Component.translatable(MESSAGE + "respond_button")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/police alert respond " + alert.id()))));
        player.sendSystemMessage(line);
    }

    // --- Répondre --------------------------------------------------------------------------------------------------

    /**
     * {@code responder} répond à l'alerte {@code id} (0 : la plus proche de son rôle, dans son monde). L'alerte se clôt
     * pour tous ; les autres lisent qui la prend en charge. Un policier qui répond laisse une ligne au journal.
     */
    public static Response respond(ServerPlayer responder, int id) {
        MinecraftServer server = responder.server;
        Alert alert = id > 0 ? OPEN.get(id) : nearest(responder);
        if (alert == null) {
            return Response.NONE;
        }
        if (!RoleGate.canDoWork(responder, alert.role())) {
            return Response.NOT_ALLOWED;
        }
        close(server, alert, responder);
        return Response.RESPONDED;
    }

    /** Ferme l'alerte {@code id} parce que {@code closer} l'a prise en charge autrement (le téléphone). Sans effet si close. */
    public static void closeTaken(ServerPlayer closer, int id) {
        Alert alert = OPEN.get(id);
        if (alert != null) {
            close(closer.server, alert, closer);
        }
    }

    @Nullable
    private static Alert nearest(ServerPlayer player) {
        Vec3 here = player.position();
        return OPEN.values().stream()
                .filter(a -> RoleGate.canDoWork(player, a.role()))
                .filter(a -> a.at().dimension().equals(player.level().dimension()))
                .min(Comparator.comparingDouble(a -> Vec3.atCenterOf(a.at().pos()).distanceToSqr(here)))
                .orElse(null);
    }

    private static void close(MinecraftServer server, Alert alert, ServerPlayer closer) {
        OPEN.remove(alert.id());
        dirty = true;
        ServerPlayer caller = alert.source() == null ? null : server.getPlayerList().getPlayer(alert.source());
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other == closer) {
                closer.sendSystemMessage(Component.translatable(MESSAGE + "taken_you",
                        labelFor(server, closer, alert)).withStyle(ChatFormatting.GREEN));
            } else if (isRecipient(server, other, alert)) {
                other.sendSystemMessage(Component.translatable(MESSAGE + "taken", labelFor(server, other, alert),
                        DoctorAlerts.nameSeenBy(other, closer)).withStyle(ChatFormatting.GREEN));
            }
        }
        if (RoleBook.POLICE_ROLE_ID.equals(alert.role())) {
            PoliceJournal.record(closer, caller, PoliceAction.ALERT_RESPOND, alert.kind().key() + " #" + alert.id());
        }
    }

    // --- Le repère -------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tick(event.getServer());
        }
    }

    /** Un joueur du rôle qui se connecte lit les alertes ouvertes de son rôle. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        for (Alert alert : OPEN.values()) {
            if (isRecipient(player.server, player, alert)) {
                tell(player, alert);
            }
        }
        dirty = true;
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        dirty = true;
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
        dirty = true;
    }

    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        clear();
    }

    /**
     * Une fois par seconde, ou dès qu'un changement l'a demandé : expire, clôt celles où un policier est arrivé, puis envoie
     * à chaque joueur du rôle sa liste si elle a changé.
     */
    public static void tick(MinecraftServer server) {
        ticks++;
        if (OPEN.isEmpty() && SENT.isEmpty()) {
            return;
        }
        if (!dirty && ticks % PERIOD_TICKS != 0) {
            return;
        }
        dirty = false;
        long now = server.overworld().getGameTime();
        long life = AlertConfig.alertMinutes() * 1200L;
        OPEN.values().removeIf(a -> AlertRules.expired(a.created(), now, life));
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        arrivals(server, players);
        SENT.keySet().removeIf(id -> players.stream().noneMatch(p -> p.getUUID().equals(id)));
        for (ServerPlayer player : players) {
            List<Marker> now2 = markersFor(server, player, now, life);
            List<Marker> before = SENT.getOrDefault(player.getUUID(), List.of());
            if (now2.equals(before)) {
                continue;
            }
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AlertMarkersPacket(now2));
            if (now2.isEmpty()) {
                SENT.remove(player.getUUID());
            } else {
                SENT.put(player.getUUID(), now2);
            }
        }
    }

    /** Un joueur du rôle arrivé sur place prend l'alerte en charge. */
    private static void arrivals(MinecraftServer server, List<ServerPlayer> players) {
        if (OPEN.isEmpty()) {
            return;
        }
        double radius = AlertConfig.arrivalBlocks();
        for (Alert alert : new ArrayList<>(OPEN.values())) {
            for (ServerPlayer player : players) {
                if (isRecipient(server, player, alert) && player.level().dimension().equals(alert.at().dimension())
                        && AlertRules.arrived(player.position().distanceToSqr(Vec3.atCenterOf(alert.at().pos())),
                                radius)) {
                    close(server, alert, player);
                    break;
                }
            }
        }
    }

    /** Les alertes de la dimension du joueur et de son rôle, les plus proches d'abord. */
    private static List<Marker> markersFor(MinecraftServer server, ServerPlayer player, long now, long life) {
        List<Alert> mine = new ArrayList<>();
        for (Alert alert : OPEN.values()) {
            if (isRecipient(server, player, alert) && alert.at().dimension().equals(player.level().dimension())) {
                mine.add(alert);
            }
        }
        if (mine.isEmpty()) {
            return List.of();
        }
        Vec3 here = player.position();
        mine.sort(Comparator.comparingDouble(a -> Vec3.atCenterOf(a.at().pos()).distanceToSqr(here)));
        List<Marker> out = new ArrayList<>(mine.size());
        for (Alert alert : mine) {
            Vec3 at = Vec3.atBottomCenterOf(alert.at().pos());
            out.add(new Marker(alert.id(), alert.kind(), labelFor(server, player, alert), at.x, at.y, at.z,
                    AlertRules.secondsLeft(alert.created(), now, life)));
        }
        return out;
    }

    /** Le premier lecteur d'un nom, pour les essais. */
    public static Optional<Alert> byId(int id) {
        return Optional.ofNullable(OPEN.get(id));
    }
}
