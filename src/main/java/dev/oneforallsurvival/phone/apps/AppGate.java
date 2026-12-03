package dev.oneforallsurvival.phone.apps;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/**
 * Le contrôle d'un geste d'une appli de l'App Store, dans cet ordre : session, téléphone en main, déverrouillé, batterie
 * ({@link SocialGate}, faux joueur refusé en première ligne) ; <b>appli installée sur ce téléphone</b>
 * ({@link AppOutcome#UNKNOWN_APP} sinon : un écran verrouillé n'apprend donc rien des applis) ; puis le réseau si le
 * geste en demande. Rien n'est écrit ici.
 */
final class AppGate {

    /** Ce que le contrôle a établi ; {@code held} n'est rempli qu'avec {@link AppOutcome#OK}, {@code route} avec le réseau. */
    record Checked(AppOutcome outcome, @Nullable PhoneService.Held held, @Nullable RelayPlanner.Route route) {

        boolean ok() {
            return outcome == AppOutcome.OK;
        }

        /** Le {@code phone_id} de la session ; seulement avec {@link AppOutcome#OK}. */
        UUID phone() {
            return held.session().phoneId();
        }

        @Override
        public String toString() {
            return "Checked[" + outcome + "]";
        }
    }

    private AppGate() {}

    static Checked check(ServerPlayer player, int session, StoreApp app, boolean needsNetwork) {
        SocialGate.Checked local = SocialGate.check(player, session, false);
        if (!local.ok()) {
            return refused(of(local.gate()));
        }
        if (!PhoneApps.get(player.server).isInstalled(local.held().session().phoneId(), app)) {
            return refused(AppOutcome.UNKNOWN_APP);
        }
        if (!needsNetwork) {
            return new Checked(AppOutcome.OK, local.held(), null);
        }
        SocialGate.Checked online = SocialGate.check(player, session, true);
        if (!online.ok()) {
            return refused(of(online.gate()));
        }
        return new Checked(AppOutcome.OK, online.held(), online.route());
    }

    private static AppOutcome of(SocialGate.Gate gate) {
        return switch (gate) {
            case OK -> AppOutcome.OK;
            case FAKE_PLAYER, NO_SESSION -> AppOutcome.NO_SESSION;
            case LOCKED -> AppOutcome.LOCKED;
            case NO_BATTERY -> AppOutcome.NO_BATTERY;
            case NO_NETWORK -> AppOutcome.NO_NETWORK;
        };
    }

    private static Checked refused(AppOutcome outcome) {
        return new Checked(outcome, null, null);
    }
}
