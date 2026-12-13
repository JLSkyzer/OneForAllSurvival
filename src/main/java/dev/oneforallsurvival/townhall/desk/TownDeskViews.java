package dev.oneforallsurvival.townhall.desk;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.grid.supplier.PowerClient;
import dev.oneforallsurvival.grid.supplier.PowerCommands;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.warrant.WarrantRules;
import dev.oneforallsurvival.police.warrant.Warrants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/** Les instantanés du bureau, bâtis au serveur à partir de ce que les commandes lisent déjà. Fil du serveur. */
public final class TownDeskViews {

    /** Les lignes du registre du trésor qui font bouger de l'argent. */
    static final Set<TreasuryLedger.Kind> MONEY = Set.of(TreasuryLedger.Kind.TAX, TreasuryLedger.Kind.DEPOSIT,
            TreasuryLedger.Kind.SPEND, TreasuryLedger.Kind.INJECTION, TreasuryLedger.Kind.STAFF_TAKE,
            TreasuryLedger.Kind.SALARY_PAID, TreasuryLedger.Kind.POWER_TAX, TreasuryLedger.Kind.PHONE_TAX,
            TreasuryLedger.Kind.SHORTFALL,
            TreasuryLedger.Kind.LEVY, TreasuryLedger.Kind.FINE);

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
    public static TownDeskStatePacket state(MinecraftServer server, DeskTab tab, int page, @Nullable String query,
            @Nullable TownDesk.Result last) {
        int pages = 1;
        TownDeskView view;
        switch (tab) {
            case TREASURY -> view = treasury(server, query);
            case ANNOUNCEMENTS -> view = announcements(server);
            case TAXES -> view = taxes(server);
            case WARRANTS -> view = warrants(server);
            case NETWORKS -> {
                List<TownDeskView.Network> all = networks(server);
                pages = Math.max(1, (all.size() + TownDeskView.NETWORKS_PER_PAGE - 1)
                        / TownDeskView.NETWORKS_PER_PAGE);
                page = Math.max(0, Math.min(page, pages - 1));
                int from = page * TownDeskView.NETWORKS_PER_PAGE;
                view = new TownDeskView.Networks(all.size(), EconomyConfig.powerPriceUnitFe(),
                        powerCap(PowerSuppliers.get(server)), EconomyConfig.powerMaxSubscription(),
                        OperatorCommands.nextCap(PhoneOperators.get(server)),
                        List.of(powerCapSetting(PowerSuppliers.get(server)),
                                phoneCapSetting(PhoneOperators.get(server))),
                        all.subList(from, Math.min(all.size(), from + TownDeskView.NETWORKS_PER_PAGE)));
                return new TownDeskStatePacket(tab, page, pages, last, view);
            }
            case RECORD -> {
                TownRecord record = TownRecord.get(server);
                pages = record.pageCount();
                page = Math.max(0, Math.min(page, pages - 1));
                view = new TownDeskView.Record(record.page(page).stream().map(RecordText::line).toList());
                return new TownDeskStatePacket(tab, page, pages, last, view);
            }
            default -> throw new IllegalStateException("onglet " + tab);
        }
        return new TownDeskStatePacket(tab, 0, pages, last, view);
    }

    private static TownDeskView.Mandates warrants(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        return new TownDeskView.Mandates(PoliceConfig.warrantMinutes(), Warrants.active(server).stream()
                .map(w -> new TownDeskView.Mandate(w.id(), w.zone(), w.label(),
                        WarrantRules.minutesLeft(w.expires(), now), w.reason()))
                .toList());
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
        return new TownDeskView.Treasury(owed, moves, query == null ? List.of() : names(server, query));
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

    private static long powerCap(PowerSuppliers registry) {
        return registry.nextPriceCap().orElse(registry.priceCap());
    }

    private static long next(Optional<? extends Number> value) {
        return value.map(Number::longValue).orElse(-1L);
    }

    /** Le plafond du prix du courant, tel que les onglets Taxes et Réseaux le montrent. */
    private static TownDeskView.Setting powerCapSetting(PowerSuppliers power) {
        return new TownDeskView.Setting(DeskAction.POWER_CAP, "", Long.toString(EconomyConfig.powerPriceUnitFe()),
                power.priceCap(), next(power.nextPriceCap()), PowerCommands.MAX_CAP);
    }

    /** Le plafond du forfait, de même. */
    private static TownDeskView.Setting phoneCapSetting(PhoneOperators phone) {
        return new TownDeskView.Setting(DeskAction.PHONE_CAP, "", "", phone.tariffCap(), next(phone.nextTariffCap()),
                PhoneConfig.phoneTariffMax());
    }

    /**
     * Le tarif de demain, plafond appliqué : celui qui est demandé (ou l'actuel), ramené à {@code cap} comme la clôture
     * le fera ; -1 s'il ne change rien.
     */
    private static long tomorrow(long current, @Nullable Long asked, long cap) {
        long after = Math.min(asked == null ? current : asked, cap);
        return after == current ? -1L : after;
    }

    /** Les six réglages puis chaque motif d'amende, avec la borne que la commande appliquera. */
    private static TownDeskView.Taxes taxes(MinecraftServer server) {
        TownTaxes taxes = TownTaxes.get(server);
        PowerSuppliers power = PowerSuppliers.get(server);
        PhoneOperators phone = PhoneOperators.get(server);
        List<TownDeskView.Setting> out = new ArrayList<>();
        out.add(new TownDeskView.Setting(DeskAction.SALES_TAX, "", "", taxes.salesPercent(),
                next(taxes.nextSalesPercent()), EconomyConfig.salesTaxMaxPercent()));
        out.add(new TownDeskView.Setting(DeskAction.POWER_TAX, "", "", power.taxPercent(),
                next(power.nextTaxPercent()), EconomyConfig.powerTaxMaxPercent()));
        out.add(new TownDeskView.Setting(DeskAction.PHONE_TAX, "", "", phone.taxPercent(),
                next(phone.nextTaxPercent()), PhoneConfig.phoneTaxMaxPercent()));
        // Le libellé porte la part exemptée : l'écran la dit au survol de la ligne.
        out.add(new TownDeskView.Setting(DeskAction.WEALTH_TAX, "",
                Long.toString(EconomyConfig.wealthTaxExemption()), taxes.wealthPercent(),
                next(taxes.nextWealthPercent()), EconomyConfig.wealthTaxMaxPercent()));
        out.add(powerCapSetting(power));
        out.add(phoneCapSetting(phone));
        for (TownFines.Motif motif : TownFines.get(server).motifs()) {
            out.add(new TownDeskView.Setting(DeskAction.FINE, motif.id(), motif.label(), motif.amount(),
                    motif.next().isPresent() ? motif.next().getAsLong() : -1L, EconomyConfig.fineMaxAmount()));
        }
        return new TownDeskView.Taxes(out);
    }

    /** Les fournisseurs de courant puis les opérateurs, dans l'ordre de leur fondation. */
    private static List<TownDeskView.Network> networks(MinecraftServer server) {
        List<TownDeskView.Network> out = new ArrayList<>();
        PowerSuppliers power = PowerSuppliers.get(server);
        long priceCap = powerCap(power);
        for (PowerSupplier s : power.all()) {
            int connected = 0;
            int waiting = 0;
            for (PowerClient client : power.clients(s.id())) {
                if (client.state().passes()) {
                    connected++;
                } else {
                    waiting++;
                }
            }
            out.add(new TownDeskView.Network(true, s.name(), s.founderName(), connected, waiting, 0,
                    s.tillValue(), s.price(), tomorrow(s.price(), s.nextPrice(), priceCap), s.subscription(),
                    s.nextSubscription() == null ? -1L : s.nextSubscription()));
        }
        PhoneOperators phone = PhoneOperators.get(server);
        long tariffCap = OperatorCommands.nextCap(phone);
        for (PhoneOperator o : phone.all()) {
            out.add(new TownDeskView.Network(false, o.name(), o.founderName(), phone.activeCards(o.id()),
                    phone.requestsOf(o.id()).size(), phone.antennasOf(o.id()).size(), CoinMath.valueOf(o.till()),
                    o.tariff(), tomorrow(o.tariff(), o.nextTariff(), tariffCap), -1L, -1L));
        }
        return out;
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
