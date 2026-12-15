package dev.oneforallsurvival.police.recorder;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.recorder.RecorderLog.Entry;
import dev.oneforallsurvival.police.recorder.RecorderLog.Kind;
import dev.oneforallsurvival.police.recorder.RecorderOpenPacket.Line;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import dev.oneforallsurvival.role.RoleGate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * La lecture et le réglage d'un enregistreur de passage, côté serveur (lot P5, tâche 6). Le propriétaire, les policiers et
 * l'équipe lisent ; le propriétaire et l'équipe règlent la zone. Un policier qui lit un enregistreur qui n'est pas le sien
 * laisse une ligne au journal (cahier du policier, §4). Les paquets du client ne sont jamais crus : distance, droit et
 * bornes sont relus ici.
 */
public final class RecorderService {

    public static final String MESSAGE = "message.oneforallsurvival.recorder.";
    /** Distance à laquelle on lit ou règle un enregistreur : celle d'un bloc qu'on a cliqué. */
    static final double REACH = 8.0;

    private RecorderService() {}

    private static PassageRecorderBlockEntity recorderAt(ServerPlayer player, BlockPos pos) {
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH) {
            return null;
        }
        return player.level().isLoaded(pos) && player.level().getBlockEntity(pos) instanceof PassageRecorderBlockEntity r
                ? r : null;
    }

    private static boolean isOwner(ServerPlayer player, PassageRecorderBlockEntity recorder) {
        return player.getUUID().equals(recorder.owner());
    }

    /** Lire. Refus (ni propriétaire, ni policier, ni équipe) : un message à la barre d'action. */
    public static boolean open(ServerPlayer reader, BlockPos pos) {
        PassageRecorderBlockEntity recorder = recorderAt(reader, pos);
        if (recorder == null) {
            return false;
        }
        boolean owner = isOwner(reader, recorder);
        boolean police = RoleGate.canDoPoliceWork(reader);
        boolean staff = reader.hasPermissions(2);
        if (!RecorderRules.mayRead(owner, police, staff)) {
            reader.displayClientMessage(Component.translatable(MESSAGE + "refused"), true);
            return false;
        }
        if (RecorderRules.journalsRead(owner, police)) {
            PoliceJournal.record(reader, null, PoliceAction.RECORDER_READ,
                    "enregistreur " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        }
        send(reader, recorder, owner, staff);
        return true;
    }

    /** Régler la zone. Renvoie vrai si elle a changé. */
    public static boolean set(ServerPlayer sender, BlockPos pos, Zone wanted) {
        PassageRecorderBlockEntity recorder = recorderAt(sender, pos);
        if (recorder == null) {
            return false;
        }
        boolean owner = isOwner(sender, recorder);
        boolean staff = sender.hasPermissions(2);
        if (!RecorderRules.mayConfigure(owner, staff)) {
            sender.displayClientMessage(Component.translatable(MESSAGE + "no_configure"), true);
            return false;
        }
        Zone before = recorder.zone();
        recorder.setZone(wanted);
        send(sender, recorder, owner, staff);
        return !before.equals(recorder.zone());
    }

    private static void send(ServerPlayer to, PassageRecorderBlockEntity recorder, boolean owner, boolean staff) {
        ZoneId zone = ZoneId.systemDefault();
        List<Entry> entries = recorder.log().entries();
        List<Line> lines = new ArrayList<>(entries.size());
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            String from = RecorderRules.format(e.from(), zone);
            String until = e.kind() == Kind.GAP ? RecorderRules.format(e.to(), zone) : "";
            lines.add(new Line(e.kind(), from, until, e.name(), e.masked()));
        }
        Zone max = new Zone(AlertConfig.recorderMaxX(), AlertConfig.recorderMaxY(), AlertConfig.recorderMaxZ());
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new RecorderOpenPacket(
                recorder.getBlockPos(), recorder.ownerName(), recorder.state().ordinal(), recorder.zone(), max,
                RecorderRules.mayConfigure(owner, staff), lines));
    }
}
