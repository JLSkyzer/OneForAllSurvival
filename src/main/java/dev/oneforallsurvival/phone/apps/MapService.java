package dev.oneforallsurvival.phone.apps;

import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * L'appli Carte côté serveur (lot T5, tâche 7) : les antennes que <b>ce téléphone</b> a déjà captées, tous opérateurs,
 * avec leur portée, et la position du joueur. Les captures sont notées au relevé du signal ({@code PhoneService}),
 * que l'appli soit installée ou non. La carte se lit sans réseau ; l'état « en service » n'est dit qu'avec du réseau
 * ({@link State#UNKNOWN} sinon), et c'est alors aussi que les antennes démontées sont oubliées.
 */
public final class MapService {

    /** L'état d'une antenne : dit seulement avec du réseau. */
    public enum State { UNKNOWN, UP, DOWN }

    public record Antenna(String operator, String dimension, int x, int y, int z, State state) {

        @Override
        public String toString() {
            return "Antenna[" + state + "]";
        }
    }

    /**
     * La carte d'un téléphone ; vide et à zéro hors {@link AppOutcome#OK}.
     *
     * @param network vrai si l'état des antennes vient d'être relevé
     * @param range la portée d'une antenne, en blocs
     * @param dimension la dimension du joueur
     */
    public record View(AppOutcome outcome, boolean network, int range, String dimension, int x, int y, int z,
            List<Antenna> antennas) {

        @Override
        public String toString() {
            return "View[" + outcome + ", " + antennas.size() + " antennes]";
        }
    }

    private MapService() {}

    /** Le relevé du signal a trouvé cette antenne : la mémoire du téléphone la note, une fois. */
    public static void captured(MinecraftServer server, UUID phone, RelayPlanner.AntennaPoint antenna) {
        MapMemory memory = MapMemory.get(server);
        if (memory.knows(phone, antenna.id(), antenna.operatorId())) {
            return;
        }
        String name = PhoneOperators.get(server).byId(antenna.operatorId()).map(PhoneOperator::name).orElse("");
        memory.note(phone, new MapMemory.Seen(antenna.id(), antenna.operatorId(), name,
                antenna.dimension().location().toString(), antenna.pos()), PhoneConfig.mapAntennasPerPhone());
    }

    public static View view(ServerPlayer player, int session) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.MAP, false);
        if (!gate.ok()) {
            return new View(gate.outcome(), false, 0, "", 0, 0, 0, List.of());
        }
        MinecraftServer server = player.server;
        UUID phone = gate.phone();
        boolean network = PhoneNetwork.uplink(server, player, gate.held().phone(), gate.held().record().airplane())
                .left().isPresent();
        Map<UUID, RelayPlanner.AntennaPoint> live = new HashMap<>();
        Map<String, String> operators = new HashMap<>();
        if (network) {
            RelayPlanner.Snapshot net = PhoneNetwork.snapshot(server, server.overworld().getGameTime());
            net.antennas().forEach(a -> live.put(a.id(), a));
            operators.putAll(net.operatorNames());
        }
        MapMemory memory = MapMemory.get(server);
        List<Antenna> out = new ArrayList<>();
        for (MapMemory.Seen s : memory.of(phone)) {
            String name = s.operatorName();
            State state = State.UNKNOWN;
            if (network) {
                RelayPlanner.AntennaPoint current = live.get(s.antenna());
                if (current == null || !operators.containsKey(current.operatorId())) {
                    memory.forget(phone, s.antenna());
                    continue;
                }
                name = operators.get(current.operatorId());
                state = current.inService() ? State.UP : State.DOWN;
            }
            out.add(new Antenna(name, s.dimension(), s.pos().getX(), s.pos().getY(), s.pos().getZ(), state));
        }
        BlockPos here = player.blockPosition();
        return new View(AppOutcome.OK, network, PhoneConfig.antennaRange(),
                player.level().dimension().location().toString(), here.getX(), here.getY(), here.getZ(),
                List.copyOf(out));
    }

    /** Le téléphone est effacé (équipe ou propriétaire) : sa carte aussi. */
    public static void onPhoneErased(MinecraftServer server, UUID phoneId) {
        MapMemory.get(server).erase(phoneId);
    }
}
