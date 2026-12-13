package dev.oneforallsurvival.hospital.pharmacy;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.CentrifugeProcess;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkHooks;

/**
 * Les gestes des machines de la pharmacie : le clic droit ouvre le menu, le bouton lance un lot (et, à la machine à
 * gélules, le médecin choisit la pilule). Le serveur fait foi : rôle, courant et portée sont revérifiés pour un paquet
 * comme pour un clic. L'état vit dans le coffret, qui fait avancer les lots sous courant seulement.
 */
public final class PharmacyService {

    /** Action : choisir la pilule d'index {@code action - ACTION_CHOOSE} parmi celles de la famille de la substance. */
    public static final int ACTION_CHOOSE = 16;

    public static final List<StationKind> KINDS = List.of(StationKind.BALANCE, StationKind.ISOLATOR,
            StationKind.CAPSULE_MACHINE, StationKind.BOTTLE_MACHINE);

    private static final int HUM_TICKS = 30;

    private PharmacyService() {}

    public static void bind() {
        Handler handler = new Handler();
        KINDS.forEach(kind -> StationEvents.register(kind, handler));
    }

    private static final class Handler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            open(player, level, pos, kind);
        }

        @Override
        public boolean action(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind, int action) {
            if (action == HospitalPackets.ACTION_START) {
                return start(player, level, pos);
            }
            return action >= ACTION_CHOOSE && choose(player, level, pos, action - ACTION_CHOOSE);
        }
    }

    /** Ouvre le menu de la machine (le droit est déjà vérifié par l'appelant). */
    public static boolean open(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
        Optional<CabinetBlockEntity> owner = PoweredRooms.owner(level, pos);
        if (owner.isEmpty() || owner.get().stationData(pos).isEmpty()) {
            return false;
        }
        BlockPos fixed = pos.immutable();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new PharmacyMenu(id, inventory, owner.get(), fixed, kind),
                        level.getBlockState(pos).getBlock().getName()),
                buf -> {
                    buf.writeBlockPos(fixed);
                    buf.writeByte(kind.ordinal());
                });
        return true;
    }

    private record Station(StationKind kind, CabinetBlockEntity owner, StationData data) {}

    /** La machine à {@code pos}, quand ce joueur a le droit de s'en servir maintenant (sinon le refus lui est dit). */
    private static Optional<Station> station(ServerPlayer player, ServerLevel level, BlockPos pos) {
        StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
        if (kind == null || !kind.pharmacy()
                || HospitalAccess.require(player, level, pos, kind) != HospitalAccess.Access.OK) {
            return Optional.empty();
        }
        return PoweredRooms.owner(level, pos)
                .flatMap(c -> c.stationData(pos).map(d -> new Station(kind, c, d)));
    }

    /** Lance un lot. Rien n'est consommé au départ : les entrées restent dans leurs cases, verrouillées. */
    public static boolean start(ServerPlayer player, ServerLevel level, BlockPos pos) {
        Optional<Station> found = station(player, level, pos);
        if (found.isEmpty() || found.get().data().running()) {
            return false;
        }
        Station station = found.get();
        if (PharmacyStations.evaluate(station.kind(), station.data()).status() != PharmacyStations.Status.READY) {
            return false;
        }
        station.data().setProgress(0, PharmacyStations.duration(station.kind(), PharmacyData.table().amounts()));
        station.data().setRunning(true);
        station.owner().stationChanged();
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6f, 0.8f);
        return true;
    }

    /** Choisit la pilule à produire ; hors de la famille de la substance, ou machine en marche : sans effet. */
    public static boolean choose(ServerPlayer player, ServerLevel level, BlockPos pos, int index) {
        Optional<Station> found = station(player, level, pos);
        if (found.isEmpty() || found.get().kind() != StationKind.CAPSULE_MACHINE || found.get().data().running()) {
            return false;
        }
        StationData data = found.get().data();
        List<ResourceLocation> pills = PharmacyStations.pillsOf(FamilyItem.familyOf(data.get(0)));
        if (index < 0 || index >= pills.size()) {
            return false;
        }
        data.setChoice(pills.get(index).toString());
        found.get().owner().stationChanged();
        return true;
    }

    /** La charge, en FE par tick, qu'une machine de ce genre déclare au coffret pendant un lot. */
    public static int load(StationKind kind) {
        return switch (kind) {
            case BALANCE -> HospitalConfig.balanceLoad();
            case ISOLATOR -> HospitalConfig.isolatorLoad();
            case CAPSULE_MACHINE -> HospitalConfig.capsuleLoad();
            default -> HospitalConfig.bottleLoad();
        };
    }

    /**
     * Fait avancer d'un tick le lot d'une machine du coffret {@code owner}. Sans courant rien n'avance et rien n'est
     * perdu ; à la fin, si les cases ne permettent plus le lot, rien n'est consommé et la machine s'arrête.
     *
     * @return vrai si l'état a changé (à sauvegarder)
     */
    public static boolean tickStation(ServerLevel level, CabinetBlockEntity owner, BlockPos pos, StationData data,
            StationKind kind) {
        boolean powered = owner.isSupplying();
        // Déclarée même sans courant, comme à la centrifugeuse : un coffret qui ne paie que sa veille reste coupé.
        owner.declareLoad(pos, load(kind));
        CentrifugeProcess.Step step = CentrifugeProcess.step(data.progress(), data.total(), data.running(), powered, 1);
        if (powered && level.getGameTime() % HUM_TICKS == 0) {
            level.playSound(null, pos, SoundEvents.BEEHIVE_WORK, SoundSource.BLOCKS, 0.5f, 1.8f);
        }
        if (!step.finished()) {
            data.setProgress(step.progress(), step.total());
            return powered;
        }
        PharmacyStations.Evaluation last = PharmacyStations.evaluate(kind, data);
        if (last.batch() != null) {
            PharmacyStations.apply(last.batch(), data);
        }
        data.setProgress(0, 0);
        data.setRunning(false);
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.2f);
        return true;
    }
}
