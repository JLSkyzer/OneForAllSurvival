package dev.oneforallsurvival.hospital.station;

import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkHooks;

/**
 * Le geste de la centrifugeuse (réfrigérée comprise) et du purificateur : le clic droit ouvre le menu à quatre cases,
 * le bouton « Lancer » démarre un traitement qui prend du temps ({@link CentrifugeProcess}). Le serveur fait foi : le
 * rôle de médecin, le courant et la portée sont revérifiés pour un clic comme pour un paquet, et un traitement déjà en
 * cours n'est jamais relancé (deux médecins qui cliquent ensemble ne le lancent qu'une fois).
 *
 * <p>L'état vit dans le coffret qui possède la station ({@link CabinetBlockEntity#stationData}) : c'est lui qui, à chaque
 * tick, fait avancer les traitements ({@link #tick}) et déclare leur charge, pendant le traitement seulement.
 */
public final class CentrifugeService {

    private static final String KEY = "message.oneforallsurvival.centrifuge.";

    /** Ce qu'un démarrage a donné. */
    public enum Result { STARTED, BUSY, NOTHING_TO_DO, NO_STATION, NO_POWER, NO_ROLE }

    /** Rythme du ronron d'une machine qui tourne. */
    private static final int HUM_TICKS = 30;

    private CentrifugeService() {}

    /** Branche le geste des deux genres (à refaire après un {@link StationEvents#unregister}). */
    public static void bind() {
        Handler handler = new Handler();
        StationEvents.register(StationKind.CENTRIFUGE, handler);
        StationEvents.register(StationKind.PURIFIER, handler);
    }

    private static final class Handler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            open(player, level, pos, kind);
        }

        @Override
        public boolean action(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind, int action) {
            if (action != HospitalPackets.ACTION_START) {
                return false;
            }
            tell(player, start(player, level, pos));
            return true;
        }
    }

    /** Ouvre le menu de la station (le droit est déjà vérifié par l'appelant). */
    public static boolean open(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
        Optional<CabinetBlockEntity> owner = PoweredRooms.owner(level, pos);
        if (owner.isEmpty() || owner.get().stationData(pos).isEmpty()) {
            return false;
        }
        boolean refrigerated = StationCatalog.entryOf(level.getBlockState(pos)).map(StationCatalog.Entry::refrigerated)
                .orElse(false);
        BlockPos fixed = pos.immutable();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new StationMenu(id, inventory, owner.get(), fixed, kind,
                        refrigerated), level.getBlockState(pos).getBlock().getName()),
                buf -> {
                    buf.writeBlockPos(fixed);
                    buf.writeByte(kind.ordinal());
                    buf.writeBoolean(refrigerated);
                });
        return true;
    }

    /**
     * Lance le traitement de la station à {@code pos}. Refusé quand le bloc n'est pas une station à traitement, que le
     * joueur n'est pas médecin ou que rien ne l'alimente, qu'un traitement est déjà en cours, ou que les cases ne
     * vont à aucune recette (ou que les cases de sortie ne sont pas vides). Rien n'est consommé au départ : les entrées
     * restent dans leurs cases, verrouillées par le menu, jusqu'à la fin.
     */
    public static Result start(ServerPlayer player, ServerLevel level, BlockPos pos) {
        StationCatalog.Entry entry = StationCatalog.entryOf(level.getBlockState(pos)).orElse(null);
        if (entry == null || !entry.kind().centrifugation()) {
            return Result.NO_STATION;
        }
        switch (HospitalAccess.check(player, level, pos, entry.kind())) {
            case NO_ROLE -> {
                return Result.NO_ROLE;
            }
            case NO_POWER -> {
                return Result.NO_POWER;
            }
            case OK -> { }
            default -> {
                return Result.NO_STATION;
            }
        }
        Optional<CabinetBlockEntity> owner = PoweredRooms.owner(level, pos);
        Optional<StationData> found = owner.flatMap(c -> c.stationData(pos));
        if (found.isEmpty()) {
            return Result.NO_STATION;
        }
        StationData data = found.get();
        if (data.running()) {
            return Result.BUSY;
        }
        if (!CentrifugeProcess.canStart(entry.kind(), data)) {
            return Result.NOTHING_TO_DO;
        }
        data.setProgress(0, CentrifugeProcess.duration(entry.kind(), entry.refrigerated()));
        data.setRunning(true);
        owner.get().stationChanged();
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6f, 0.8f);
        return Result.STARTED;
    }

    private static void tell(ServerPlayer player, Result result) {
        switch (result) {
            case BUSY -> player.sendSystemMessage(Component.translatable(KEY + "busy"));
            case NOTHING_TO_DO -> player.sendSystemMessage(Component.translatable(KEY + "nothing"));
            case NO_POWER -> HospitalAccess.tell(player, HospitalAccess.Access.NO_POWER);
            case NO_ROLE -> HospitalAccess.tell(player, HospitalAccess.Access.NO_ROLE);
            default -> { }
        }
    }

    // --- le temps qui passe : appelé par le coffret à chaque tick --------------------------------------------------

    /**
     * Fait avancer, d'un tick, le traitement d'une station du coffret {@code owner}. Sous courant (le coffret en marche),
     * la station déclare sa charge et progresse ; sans courant elle ne bouge pas. À la fin, le résultat est dans les cases.
     *
     * @return vrai si l'état a changé (à sauvegarder)
     */
    public static boolean tickStation(ServerLevel level, CabinetBlockEntity owner, BlockPos pos, StationData data) {
        if (!data.running() || !level.isLoaded(pos)) {
            return false;
        }
        StationCatalog.Entry entry = StationCatalog.entryOf(level.getBlockState(pos)).orElse(null);
        if (entry == null || !entry.kind().centrifugation()) {
            return false;
        }
        boolean powered = owner.isSupplying();
        // Déclarée même sans courant : un coffret qui ne peut payer que sa veille reste coupé, il ne fait pas avancer
        // gratuitement le traitement un tick sur deux.
        owner.declareLoad(pos, CentrifugeProcess.load(entry.kind()));
        if (powered && level.getGameTime() % HUM_TICKS == 0) {
            level.playSound(null, pos, SoundEvents.BEEHIVE_WORK, SoundSource.BLOCKS, 0.6f, 1.6f);
        }
        boolean wasRunning = data.running();
        CentrifugeProcess.next(entry.kind(), data, powered, 1);
        if (wasRunning && !data.running()) {
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.2f);
        }
        return powered || !data.running();
    }
}
