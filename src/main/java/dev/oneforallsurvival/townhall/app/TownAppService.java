package dev.oneforallsurvival.townhall.app;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TownBlockRules;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import dev.oneforallsurvival.townhall.desk.TownDeskViews;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * L'appli Mairie au serveur (lot M4, feature 109). L'instantané d'un onglet est celui du bureau
 * ({@link TownDeskViews#state}) ; un geste passe par la même porte ({@link TownDesk#run}) : aucune règle recopiée.
 *
 * <p>Lire demande la session d'un téléphone déverrouillé, chargé, avec du réseau, qui a l'appli. Agir demande en plus
 * d'être maire ou de l'équipe, sur son propre téléphone. <b>Aucune dépense</b> : {@link DeskAction#PAY_PLAYER} est
 * refusé ici, quel que soit le joueur. En lecture : ni mouvements du trésor, ni onglet Réseaux. Fil du serveur.
 */
public final class TownAppService {

    private TownAppService() {}

    /** Fait le geste du paquet s'il en porte un, puis renvoie l'onglet demandé. */
    static void answer(ServerPlayer player, PhoneTownActionPacket packet) {
        PhoneTownStatePacket state = handle(player, packet.session(), packet.desk());
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }

    /** La réponse à une demande de l'appli, geste fait s'il est permis. */
    public static PhoneTownStatePacket handle(ServerPlayer player, int session, TownDeskActionPacket packet) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        PhoneTownStatePacket.Issue issue = issue(gate.gate());
        if (issue != PhoneTownStatePacket.Issue.OK) {
            return PhoneTownStatePacket.refused(session, issue);
        }
        if (!TownApp.installed(player, gate.session().phoneId(), StoreApp.MAIRIE)) {
            return PhoneTownStatePacket.refused(session, PhoneTownStatePacket.Issue.UNKNOWN_APP);
        }
        boolean write = mayWrite(player, gate.held());
        DeskTab tab = DeskTab.values()[packet.tab()];
        if (!tab.onPhone() || !write && tab == DeskTab.NETWORKS
                || packet.action() != null && packet.action().ordinal() >= DeskAction.WARRANT_PLAYER.ordinal()) {
            return PhoneTownStatePacket.refused(session, PhoneTownStatePacket.Issue.NOT_ALLOWED);
        }
        TownDesk.Result last = null;
        if (packet.action() != null) {
            if (PhoneService.throttle(player)) {
                return PhoneTownStatePacket.refused(session, PhoneTownStatePacket.Issue.TOO_FAST);
            }
            last = !write || packet.action() == DeskAction.PAY_PLAYER ? TownDesk.Result.NOT_ALLOWED
                    : TownDesk.run(player, packet.action(), packet.target(), packet.value(), packet.text(),
                            packet.reason());
            if (last == TownDesk.Result.DONE) {
                PhoneNetwork.uplinkSent(player.server, gate.route(), PhoneConfig.antennaMessageFe());
            }
        }
        TownDeskStatePacket state = TownDeskViews.state(player.server, tab, packet.page(), null, last); // aucun nom au téléphone
        long balance = CoinMath.valueOf(TreasuryAccount.get(player.server).balance());
        return new PhoneTownStatePacket(session, PhoneTownStatePacket.Issue.OK, write, balance,
                trimmed(state, write));
    }

    /** Maire ou équipe, sur son propre téléphone. */
    private static boolean mayWrite(ServerPlayer player, PhoneService.Held held) {
        return TownBlockRules.mayOpenTreasury(player) && player.getUUID().equals(held.record().owner());
    }

    /**
     * L'instantané tel que le téléphone le montre : jamais de noms proposés (on ne paie personne d'ici) ; en lecture, ni
     * mouvements du trésor ni annonces encore publiables.
     */
    private static TownDeskStatePacket trimmed(TownDeskStatePacket state, boolean write) {
        TownDeskView view = state.view();
        if (view instanceof TownDeskView.Treasury t) {
            view = new TownDeskView.Treasury(t.owed(), write ? t.moves() : List.of(), t.names());
        } else if (!write && view instanceof TownDeskView.Announcements a) {
            view = new TownDeskView.Announcements(0, a.perDay(), a.titleMax(), a.textMax(), a.notes());
        }
        return new TownDeskStatePacket(state.tab(), state.page(), state.pages(), state.last(), view);
    }

    private static PhoneTownStatePacket.Issue issue(SocialGate.Gate gate) {
        return switch (gate) {
            case OK -> PhoneTownStatePacket.Issue.OK;
            case FAKE_PLAYER, NO_SESSION -> PhoneTownStatePacket.Issue.NO_SESSION;
            case LOCKED -> PhoneTownStatePacket.Issue.LOCKED;
            case NO_BATTERY -> PhoneTownStatePacket.Issue.NO_BATTERY;
            case NO_NETWORK -> PhoneTownStatePacket.Issue.NO_NETWORK;
        };
    }
}
