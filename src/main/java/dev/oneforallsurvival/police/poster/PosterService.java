package dev.oneforallsurvival.police.poster;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.lock.LockProtection;
import dev.oneforallsurvival.police.warrant.Warrants;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Poser, écrire, lire, copier et clore un avis de recherche (feature 63). Fil du serveur. */
public final class PosterService {

    static final String MESSAGE = "message.oneforallsurvival.wanted_poster.";
    /** Les affiches posées et connues depuis le démarrage, pour les passer à « Affaire close » sans attendre. */
    private static final Set<GlobalPos> SEEN = new HashSet<>();

    private PosterService() {}

    public static void placed(ServerPlayer player, BlockPos pos, ItemStack stack) {
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(pos) instanceof WantedPosterBlockEntity poster)) {
            return;
        }
        SEEN.add(GlobalPos.of(level.dimension(), pos.immutable()));
        String number = stack.getTag() == null ? "" : stack.getTag().getString(PosterItem.CASE);
        PosterCases.Case known = PosterCases.get(player.server).byNumber(number);
        if (known != null) {
            poster.show(known);
        } else if (RoleGate.requirePolice(player)) {
            open(player, pos, null);
        }
    }

    /** Le clic sur une affiche : lire ; affiche vierge en main, tirer une copie ; police accroupie, clore. */
    public static void used(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(pos) instanceof WantedPosterBlockEntity poster)) {
            return;
        }
        SEEN.add(GlobalPos.of(level.dimension(), pos.immutable()));
        poster.refresh();
        PosterCases.Case shown = poster.shown();
        if (shown == null) {
            if (RoleGate.requirePolice(player)) {
                open(player, pos, null);
            }
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (held.is(PoliceRegistry.WANTED_POSTER_ITEM.get()) && !shown.closed() && RoleGate.canDoPoliceWork(player)) {
            held.getOrCreateTag().putString(PosterItem.CASE, shown.number());
            say(player, "copied");
            return;
        }
        if (player.isShiftKeyDown() && held.isEmpty() && !shown.closed() && RoleGate.canDoPoliceWork(player)) {
            close(player, shown.number());
            return;
        }
        open(player, pos, shown);
    }

    private static void open(ServerPlayer player, BlockPos pos, PosterCases.Case shown) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), shown == null
                ? new PosterOpenPacket(pos, "", "", "", "", "", "", false)
                : new PosterOpenPacket(pos, shown.number(), shown.text().name(), shown.text().reason(),
                        shown.text().description(), shown.text().reward(), shown.officer(), shown.closed()));
    }

    /** Le formulaire rempli : ouvre l'affaire de cette affiche vierge. Faux, sans effet, sinon. */
    public static boolean submit(ServerPlayer player, BlockPos pos, PosterRules.Text typed) {
        ServerLevel level = player.serverLevel();
        if (!RoleGate.requirePolice(player) || !LockProtection.able(player) || !level.isLoaded(pos)
                || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64
                || !(level.getBlockEntity(pos) instanceof WantedPosterBlockEntity poster) || poster.shown() != null) {
            return false;
        }
        PosterRules.Text text = typed.clean();
        if (!text.complete()) {
            say(player, "incomplete");
            return false;
        }
        int year = Instant.ofEpochMilli(EconomyClock.now()).atZone(ZoneId.systemDefault()).getYear();
        CriminalRecords records = CriminalRecords.get(player.server);
        PosterCases.Case made = new PosterCases.Case(records.nextCaseNumber(year), text,
                player.getGameProfile().getName(), false);
        PosterCases.get(player.server).put(made);
        SEEN.add(GlobalPos.of(level.dimension(), pos.immutable()));
        poster.show(made);
        note(player, made, PoliceAction.POSTER_POST, "Avis de recherche " + made.number() + " : " + text.reason());
        say(player, "posted");
        return true;
    }

    public static boolean close(ServerPlayer player, String number) {
        PosterCases cases = PosterCases.get(player.server);
        PosterCases.Case before = cases.byNumber(number);
        if (before == null || before.closed() || !RoleGate.requirePolice(player) || !LockProtection.able(player)) {
            return false;
        }
        PosterCases.Case closed = new PosterCases.Case(number, before.text(), before.officer(), true);
        cases.put(closed);
        for (GlobalPos at : Set.copyOf(SEEN)) {
            ServerLevel level = player.server.getLevel(at.dimension());
            if (level != null && level.isLoaded(at.pos())
                    && level.getBlockEntity(at.pos()) instanceof WantedPosterBlockEntity poster) {
                poster.refresh();
            }
        }
        note(player, closed, PoliceAction.POSTER_CLOSE, "Avis de recherche " + number + " clos");
        say(player, "closed");
        return true;
    }

    /** Au journal toujours ; au casier quand le nom écrit est celui de quelqu'un que le serveur connaît. */
    private static void note(ServerPlayer officer, PosterCases.Case one, PoliceAction action, String text) {
        var who = Warrants.person(officer.server, one.text().name());
        if (who.isPresent()) {
            CriminalRecords.get(officer.server).note(who.get().getKey(), who.get().getValue(), action, officer, text);
        }
        PoliceJournal.record(officer.createCommandSourceStack(), who.map(w -> w.getKey())
                .orElse(net.minecraft.Util.NIL_UUID), one.text().name(), action, one.number());
    }

    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        SEEN.clear();
    }

    private static void say(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(MESSAGE + key), true);
    }
}
