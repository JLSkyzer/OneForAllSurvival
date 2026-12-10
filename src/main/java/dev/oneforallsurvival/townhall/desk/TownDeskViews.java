package dev.oneforallsurvival.townhall.desk;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/** Les instantanés du bureau, bâtis au serveur à partir de ce que les commandes lisent déjà. Fil du serveur. */
public final class TownDeskViews {

    /** Les lignes du registre du trésor qui font bouger de l'argent. */
    private static final Set<TreasuryLedger.Kind> MONEY = Set.of(TreasuryLedger.Kind.TAX, TreasuryLedger.Kind.DEPOSIT,
            TreasuryLedger.Kind.SPEND, TreasuryLedger.Kind.INJECTION, TreasuryLedger.Kind.STAFF_TAKE,
            TreasuryLedger.Kind.SALARY_PAID, TreasuryLedger.Kind.POWER_TAX, TreasuryLedger.Kind.PHONE_TAX,
            TreasuryLedger.Kind.LEVY);

    private TownDeskViews() {}

    /**
     * Fait le geste du paquet s'il en porte un, puis renvoie l'instantané de son onglet. Rien du tout (ni effet, ni
     * réponse) pour un joueur qui n'a pas le bureau ouvert et valide.
     */
    static void answer(ServerPlayer player, TownDeskActionPacket packet) {
        if (TownDesk.check(player) != TownDesk.Result.DONE) {
            return;
        }
        TownDesk.Result last = packet.action() == null ? null : TownDesk.apply(player, packet.action(),
                packet.target(), packet.value(), packet.text(), packet.reason());
        TownDeskStatePacket state = state(player.server, DeskTab.values()[packet.tab()], packet.page(),
                packet.action() == null ? packet.target() : "", last);
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }

    /** L'instantané d'un onglet, page bornée. */
    public static TownDeskStatePacket state(MinecraftServer server, DeskTab tab, int page, String query,
            @Nullable TownDesk.Result last) {
        int pages = 1;
        TownDeskView view;
        switch (tab) {
            case TREASURY -> view = treasury(server, query);
            case ANNOUNCEMENTS -> view = announcements(server);
            case RECORD -> {
                TownRecord record = TownRecord.get(server);
                pages = record.pageCount();
                page = Math.max(0, Math.min(page, pages - 1));
                view = new TownDeskView.Record(record.page(page).stream().map(RecordText::line).toList());
                return new TownDeskStatePacket(tab, page, pages, last, view);
            }
            default -> view = new TownDeskView.Empty(tab);
        }
        return new TownDeskStatePacket(tab, 0, pages, last, view);
    }

    private static TownDeskView.Treasury treasury(MinecraftServer server, String query) {
        TreasuryAccount account = TreasuryAccount.get(server);
        List<TownDeskView.Move> moves = new ArrayList<>();
        TreasuryLedger ledger = account.ledger();
        for (int page = 0; page < ledger.pageCount() && moves.size() < TownDeskView.MAX_MOVES; page++) {
            for (TreasuryLedger.Line line : ledger.page(page)) {
                if (MONEY.contains(line.kind()) && moves.size() < TownDeskView.MAX_MOVES) {
                    moves.add(new TownDeskView.Move(line.epochMillis(), line.kind().name(), line.amount(),
                            line.actorName(), line.reason()));
                }
            }
        }
        long owed = dev.oneforallsurvival.economy.payroll.Payroll.get(server).owedTotal();
        return new TownDeskView.Treasury(owed, moves, names(server, query));
    }

    /** Les noms connus qui commencent par {@code query} (casse ignorée) : les connectés d'abord, puis les absents. */
    private static List<String> names(MinecraftServer server, String query) {
        String wanted = query.strip().toLowerCase(Locale.ROOT);
        Set<String> online = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof FakePlayer)) {
                online.add(player.getGameProfile().getName());
            }
        }
        Set<String> known = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        known.addAll(UsernameCache.getMap().values());
        Set<String> out = new LinkedHashSet<>(online);
        out.addAll(known);
        return out.stream().filter(n -> n.toLowerCase(Locale.ROOT).startsWith(wanted))
                .limit(TownDeskView.MAX_NAMES).toList();
    }

    private static TownDeskView.Announcements announcements(MinecraftServer server) {
        Announcements store = Announcements.get(server);
        int perDay = EconomyConfig.mayorAnnouncementsPerDay();
        int left = Math.max(0, perDay - store.manualToday(EconomyClock.now()));
        List<TownDeskView.Note> notes = store.recent(TownDeskView.MAX_NOTES).stream()
                .map(a -> new TownDeskView.Note(a.epochMillis(), RecordText.author(a.author()), a.title(), a.text()))
                .toList();
        return new TownDeskView.Announcements(left, perDay, EconomyConfig.announcementTitleMax(),
                EconomyConfig.announcementTextMax(), notes);
    }
}
