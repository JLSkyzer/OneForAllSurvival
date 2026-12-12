package dev.oneforallsurvival.phone.store;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneySink;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialThrottle;
import dev.oneforallsurvival.townhall.app.TownApp;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * L'App Store côté serveur (lot T5, tâche 6) : le catalogue que l'équipe a publié, l'achat en pièces de l'inventaire,
 * l'installation sur le téléphone de la session. La page n'en fait rien d'autre que demander.
 *
 * <p>Un téléchargement (achat comme réinstallation) retire {@code antennaDownloadFe} à l'antenne qui le relaie, une
 * fois, après tout refus possible.
 *
 * <p>Le serveur fait foi. {@link #buy} vérifie dans cet ordre, sans rien écrire ni prélever avant la dernière :
 * session, téléphone en main, déverrouillé, batterie, réseau ({@link SocialGate}) ; appli connue et publiée
 * ({@code UNKNOWN}, même réponse pour hors catalogue, retirée et identifiant mal formé) ; déjà installée
 * ({@code ALREADY}) ; déjà payée sur ce téléphone (réinstallation gratuite) ; prix attendu ({@code PRICE_CHANGED}) ;
 * frein ({@code TOO_FAST}) ; pièces assez nombreuses ({@code NOT_ENOUGH}) ; monnaie qui tient dans l'inventaire
 * ({@code NO_ROOM_FOR_CHANGE}, fait F7 : {@code take} seul lâcherait la monnaie au sol). Le paiement et l'installation
 * se font dans le même appel, sur le fil du serveur, après toutes les vérifications : deux paquets d'achat du même tic
 * se traitent l'un après l'autre, le second voit {@code ALREADY}. Les pièces payées disparaissent ({@link
 * MoneySink#APP_STORE}), sans remboursement ; l'achat est lié au {@code phone_id}.
 *
 * <p>Aucun identifiant de téléphone, nom ni UUID dans un journal du serveur ; l'achat est au journal de modération
 * (auteur réel), que l'équipe seule lit.
 */
public final class StoreService {

    private static final int MAX_THROTTLE_KEYS = 10_000;
    private static final long MINUTE = 60_000L;
    private static final SocialThrottle<UUID> BUYS = new SocialThrottle<>(MINUTE, MAX_THROTTLE_KEYS);

    /** Les issues d'un achat. */
    public enum Buy {
        INSTALLED, ALREADY, UNKNOWN, PRICE_CHANGED, NOT_ENOUGH, NO_ROOM_FOR_CHANGE, NO_NETWORK, TOO_FAST,
        NO_SESSION, LOCKED, NO_BATTERY
    }

    /** Une ligne du catalogue vue par un téléphone. */
    public record StoreView(StoreApp app, long price, boolean installed, boolean owned) {}

    private StoreService() {}

    /** Remet à zéro le frein des achats (essais, arrêt du serveur). */
    public static void resetThrottles() {
        BUYS.clear();
    }

    /** Les applis publiées, vues depuis ce téléphone ; vide si la session ou le réseau est refusé. */
    public static List<StoreView> catalogue(ServerPlayer player, int session) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        if (!gate.ok()) {
            return List.of();
        }
        MinecraftServer server = player.server;
        UUID phone = gate.held().session().phoneId();
        StoreCatalog catalog = StoreCatalog.get(server);
        PhoneApps apps = PhoneApps.get(server);
        List<StoreView> out = new ArrayList<>();
        for (StoreApp app : catalog.apps()) {
            OptionalLong price = catalog.price(app);
            if (price.isPresent()) {
                out.add(new StoreView(app, price.getAsLong(), TownApp.installed(player, phone, app),
                        apps.owned(phone, app)));
            }
        }
        return out;
    }

    /** Achète (ou réinstalle, si déjà payée sur ce téléphone) l'appli, au prix que la page affichait. */
    public static Buy buy(ServerPlayer player, int session, String appId, long expectedPrice) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        switch (gate.gate()) {
            case FAKE_PLAYER, NO_SESSION -> {
                return Buy.NO_SESSION;
            }
            case LOCKED -> {
                return Buy.LOCKED;
            }
            case NO_BATTERY -> {
                return Buy.NO_BATTERY;
            }
            case NO_NETWORK -> {
                return Buy.NO_NETWORK;
            }
            default -> { }
        }
        MinecraftServer server = player.server;
        UUID phone = gate.held().session().phoneId();
        Optional<StoreApp> found = StoreApp.fromId(appId);
        StoreCatalog catalog = StoreCatalog.get(server);
        if (found.isEmpty() || !catalog.published(found.get())) {
            return Buy.UNKNOWN;
        }
        StoreApp app = found.get();
        PhoneApps apps = PhoneApps.get(server);
        if (TownApp.installed(player, phone, app)) {
            return Buy.ALREADY;
        }
        long price = catalog.price(app).orElse(-1L);
        if (price < 0L) {
            return Buy.UNKNOWN;
        }
        boolean owned = apps.owned(phone, app);
        if (!owned && price != expectedPrice) {
            return Buy.PRICE_CHANGED;
        }
        if (!BUYS.allow(player.getUUID(), EconomyClock.now(), PhoneConfig.storeBuysPerMinute())) {
            return Buy.TOO_FAST;
        }
        if (owned) {
            apps.install(phone, app, false);
            PhoneNetwork.uplinkSent(server, gate.route(), PhoneConfig.antennaDownloadFe());
            return Buy.INSTALLED;
        }
        if (price == 0L) {
            apps.install(phone, app, true);
            PhoneNetwork.uplinkSent(server, gate.route(), PhoneConfig.antennaDownloadFe());
            return Buy.INSTALLED;
        }
        if (!PlayerCoins.canTake(player, price)) {
            return PlayerCoins.canPay(player, price) ? Buy.NO_ROOM_FOR_CHANGE : Buy.NOT_ENOUGH;
        }
        if (!PlayerCoins.take(player, price)) {
            return Buy.NOT_ENOUGH;
        }
        EconomyLedger.get(server).destroyed(MoneySink.APP_STORE, price, player.getUUID(), "achat d'une appli");
        apps.install(phone, app, true);
        // Le téléchargement est relayé par l'antenne, payé une fois, après tout refus possible.
        PhoneNetwork.uplinkSent(server, gate.route(), PhoneConfig.antennaDownloadFe());
        ModerationLog.get(server).add(new ModerationLog.Line(EconomyClock.now(), ModerationLog.Family.STORE,
                ModerationLog.Kind.PURCHASED, targetOf(app), player.getUUID(), player.getGameProfile().getName(), null));
        return Buy.INSTALLED;
    }

    /** Désinstalle l'appli du téléphone de la session ; l'achat reste noté (la réinstaller est gratuite). */
    public static boolean uninstall(ServerPlayer player, int session, String appId) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        Optional<StoreApp> app = StoreApp.fromId(appId);
        if (!gate.ok() || app.isEmpty()
                || app.get() == StoreApp.MAIRIE && TownApp.auto(player, gate.held().session().phoneId())) {
            return false;
        }
        return PhoneApps.get(player.server).uninstall(gate.held().session().phoneId(), app.get());
    }

    /** Les applis installées sur le téléphone de la session ; vide si la session est refusée. */
    public static Set<StoreApp> installed(ServerPlayer player, int session) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        if (!gate.ok()) {
            return Set.of();
        }
        return TownApp.installedApps(player, gate.held().session().phoneId());
    }

    /** Le téléphone est remis à zéro par l'équipe : ses applis et achats s'effacent. */
    public static void onPhoneErased(MinecraftServer server, UUID phoneId) {
        PhoneApps.get(server).erase(phoneId);
    }

    /** L'identifiant, au journal de modération, de ce dont il s'agit : toujours le même pour une appli. */
    public static UUID targetOf(StoreApp app) {
        return UUID.nameUUIDFromBytes(("oneforallsurvival:store:" + app.id()).getBytes(StandardCharsets.UTF_8));
    }

    // ---------------------------------------------------------------------------------------------
    // Équipe (commandes de /phone store)
    // ---------------------------------------------------------------------------------------------

    /** Le résultat d'une publication par l'équipe. */
    public enum Publish { PUBLISHED, PRICE_CHANGED, SAME, BAD_PRICE }

    /**
     * Publie l'appli à ce prix, ou change son prix. Hors bornes ({@link StoreCatalog#MIN_PRICE} à
     * {@link StoreCatalog#MAX_PRICE}) : rien n'est écrit. Chaque changement est au journal de modération.
     */
    public static Publish publish(MinecraftServer server, StoreApp app, long price, UUID staff) {
        if (!StoreCatalog.validPrice(app, price)) {
            return Publish.BAD_PRICE;
        }
        StoreCatalog catalog = StoreCatalog.get(server);
        OptionalLong old = catalog.price(app);
        if (old.isPresent() && old.getAsLong() == price) {
            return Publish.SAME;
        }
        catalog.publish(app, price);
        log(server, old.isPresent() ? ModerationLog.Kind.PRICE_SET : ModerationLog.Kind.PUBLISHED, app, staff);
        return old.isPresent() ? Publish.PRICE_CHANGED : Publish.PUBLISHED;
    }

    /** Retire l'appli du catalogue (les téléphones qui l'ont la gardent). Faux si elle n'y était pas. */
    public static boolean withdraw(MinecraftServer server, StoreApp app, UUID staff) {
        if (!StoreCatalog.get(server).withdraw(app)) {
            return false;
        }
        log(server, ModerationLog.Kind.WITHDRAWN, app, staff);
        return true;
    }

    private static void log(MinecraftServer server, ModerationLog.Kind kind, StoreApp app, UUID staff) {
        ModerationLog.get(server).add(new ModerationLog.Line(EconomyClock.now(), ModerationLog.Family.STORE, kind,
                targetOf(app), null, "", staff));
    }
}
