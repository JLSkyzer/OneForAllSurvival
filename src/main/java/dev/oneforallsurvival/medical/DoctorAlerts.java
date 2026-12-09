package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * L'alerte et le repère des médecins (cahier, 38 B ; lot M2, tâche 4). À la mise à terre d'un joueur, chaque médecin
 * connecté (rôle {@code medecin}, jamais un {@link FakePlayer}, jamais la victime) lit une ligne au chat : son nom
 * (celui que le Tab lui montre : masqué sous une cagoule, sauf pour l'équipe), sa distance, sa direction ; un médecin qui
 * se connecte pendant qu'un joueur est à terre la lit aussi. Il reçoit en plus {@link DownedMarkersPacket}, la liste des
 * joueurs à terre de sa dimension, une fois par seconde quand elle a changé, et sur-le-champ (à la fin du tic) quand un
 * blessé est relevé (médecin, garde-fou, défibrillateur, équipe), meurt, se déconnecte ou change de monde. L'équipe du
 * serveur sans le rôle, un citoyen, un policier ne reçoivent rien : le repère n'est pas un droit de l'équipe (cahier :
 * « uniquement par les médecins »). Un médecin qui perd son rôle ne reçoit plus rien ; son client efface seul ce qui ne
 * lui arrive plus.
 */
public final class DoctorAlerts {

    public static final String KEY = "message.oneforallsurvival.downed.";
    /** Une liste inchangée est vérifiée toutes les ce nombre de tics (une seconde). */
    private static final int PERIOD_TICKS = 20;

    /** Ce que chaque médecin a reçu en dernier : seule une liste différente repart. */
    private static final Map<UUID, List<Marker>> SENT = new HashMap<>();
    private static boolean dirty;
    private static int ticks;

    private DoctorAlerts() {}

    /** Un médecin : connecté, vivant, hors {@link FakePlayer}, du rôle {@code medecin} (le rôle est relu à chaque fois). */
    public static boolean isDoctor(MinecraftServer server, ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.isAlive()
                && RoleGate.isDoctor(RoleSavedData.get(server).book(), player.getUUID());
    }

    /** Un repère doit repartir à la fin du tic : blessé relevé, mort, déconnecté, changé de monde. */
    public static void markDirty() {
        dirty = true;
    }

    // --- L'alerte --------------------------------------------------------------------------------------------------

    /** Chaque médecin connecté, autre que la victime, lit « ⚠ Robin est à terre à 42 blocs (nord-est). ». */
    public static void onKnockedDown(ServerPlayer victim) {
        MinecraftServer server = victim.server;
        for (ServerPlayer doctor : server.getPlayerList().getPlayers()) {
            if (doctor != victim && isDoctor(server, doctor)) {
                alert(doctor, victim);
            }
        }
        markDirty();
    }

    /** Un médecin qui se connecte lit la même ligne pour chaque joueur déjà à terre. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer doctor) || !isDoctor(doctor.server, doctor)) {
            return;
        }
        for (ServerPlayer other : doctor.server.getPlayerList().getPlayers()) {
            if (other != doctor && isDowned(other)) {
                alert(doctor, other);
            }
        }
        markDirty();
    }

    private static boolean isDowned(ServerPlayer player) {
        return player.isAlive() && !(player instanceof FakePlayer) && DownedService.isDowned(player);
    }

    private static void alert(ServerPlayer doctor, ServerPlayer victim) {
        boolean same = doctor.level().dimension().equals(victim.level().dimension());
        Component where = MarkerRules.describe(doctor.position(), victim.position(), same);
        doctor.sendSystemMessage(Component.translatable(KEY + "alert", nameSeenBy(doctor, victim), where)
                .withStyle(ChatFormatting.RED));
    }

    /**
     * Le nom que le Tab de {@code viewer} montre pour {@code player} : le surnom s'il en a un, sinon le nom du compte ;
     * « Inconnu masqué » sous une cagoule, sauf pour l'équipe (niveau 2), qui lit toujours le vrai nom.
     */
    public static String nameSeenBy(ServerPlayer viewer, ServerPlayer player) {
        if (NameVisibility.hidesName(player) && !NameVisibility.seesRealNames(viewer)) {
            return NameVisibility.maskedName().getString();
        }
        Component tab = player.getTabListDisplayName();
        return tab != null ? tab.getString() : player.getGameProfile().getName();
    }

    // --- Le repère -------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tick(event.getServer());
        }
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        markDirty();
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
        markDirty();
    }

    /** Une fois par seconde, ou dès qu'un changement l'a demandé : chaque médecin reçoit sa liste si elle a changé. */
    public static void tick(MinecraftServer server) {
        ticks++;
        if (!dirty && ticks % PERIOD_TICKS != 0) {
            return;
        }
        dirty = false;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        SENT.keySet().removeIf(id -> players.stream().noneMatch(p -> p.getUUID().equals(id) && isDoctor(server, p)));
        List<ServerPlayer> downed = players.stream().filter(DoctorAlerts::isDowned).toList();
        for (ServerPlayer doctor : players) {
            if (!isDoctor(server, doctor)) {
                continue;
            }
            List<Marker> now = markersFor(doctor, downed);
            List<Marker> before = SENT.getOrDefault(doctor.getUUID(), List.of());
            if (now.equals(before)) {
                continue;
            }
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> doctor), new DownedMarkersPacket(now));
            if (now.isEmpty()) {
                SENT.remove(doctor.getUUID());
            } else {
                SENT.put(doctor.getUUID(), now);
            }
        }
    }

    /** Les joueurs à terre de la dimension du médecin, les plus proches d'abord (la liste du paquet est bornée). */
    private static List<Marker> markersFor(ServerPlayer doctor, List<ServerPlayer> downed) {
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : downed) {
            if (p != doctor && p.level().dimension().equals(doctor.level().dimension())) {
                near.add(p);
            }
        }
        Vec3 here = doctor.position();
        near.sort(Comparator.comparingDouble(p -> p.position().distanceToSqr(here)));
        List<Marker> out = new ArrayList<>(near.size());
        for (ServerPlayer p : near) {
            int ticksLeft = DownedState.get(p).map(DownedState::ticksLeft).orElse(0);
            out.add(new Marker(p.getUUID(), nameSeenBy(doctor, p), p.getX(), p.getY(), p.getZ(),
                    (ticksLeft + 19) / 20));
        }
        return out;
    }
}
