package dev.oneforallsurvival.phone.social;

import com.mojang.datafixers.util.Either;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Le contrôle commun d'un geste d'Écho, d'Ombre, des annonces ou de l'App Store (lot T5) : le serveur ne croit rien de
 * la page. Dans cet ordre : vrai joueur (jamais un {@link FakePlayer}, même au nom d'un ayant droit) ; session ouverte
 * de ce numéro, dont le téléphone est toujours dans la main de la session ; écran déverrouillé ; batterie non vide ; et,
 * si le geste en demande, la liaison montante ({@link PhoneNetwork#uplink}) avec sa raison de refus.
 *
 * <p>Le frein des gestes qui écrivent ({@code PhoneService.throttle}) reste à l'appelant : un geste qui lit ne le paie
 * pas (leçon du 2026-12-01). Rien n'est écrit, prélevé ni réservé ici. Fil du serveur seulement ; aucune pile, aucun
 * numéro, aucun nom dans un journal ou un {@code toString}.
 */
public final class SocialGate {

    /** Le résultat du contrôle. */
    public enum Gate {
        OK,
        /** Un joueur simulé (déployeur de Create, automate) : aucun droit, jamais. */
        FAKE_PLAYER,
        /** Pas de session ouverte de ce numéro, ou son téléphone n'est plus dans la main de la session. */
        NO_SESSION,
        /** Le téléphone de la session est verrouillé. */
        LOCKED,
        /** Le téléphone n'a plus de batterie. */
        NO_BATTERY,
        /** Le geste demande du réseau et la liaison montante est refusée ({@link Checked#failure()} dit pourquoi). */
        NO_NETWORK
    }

    /**
     * Ce que le contrôle a établi.
     *
     * @param held la session, le téléphone tenu et son enregistrement ; non nul dès que la session est reconnue
     *        (même verrouillée, vide, sans réseau), nul pour {@link Gate#FAKE_PLAYER} et {@link Gate#NO_SESSION}
     * @param route la liaison montante {@code Route(a, a)} si le réseau était demandé et {@link Gate#OK}, sinon nul
     * @param failure la raison du refus du réseau pour {@link Gate#NO_NETWORK}, sinon nul
     */
    public record Checked(Gate gate, @Nullable PhoneService.Held held, @Nullable RelayPlanner.Route route,
            @Nullable RelayFailure failure) {

        public boolean ok() {
            return gate == Gate.OK;
        }

        /** La session contrôlée, ou nul. */
        @Nullable
        public PhoneSession session() {
            return held == null ? null : held.session();
        }

        /** Rien de la pile ni de l'enregistrement du téléphone ne sort dans un texte. */
        @Override
        public String toString() {
            return "Checked[" + gate + "]";
        }
    }

    private SocialGate() {}

    /**
     * @param needsNetwork vrai pour lire ou écrire sur le réseau (Écho, Ombre, annonces, App Store) ; faux pour un geste
     *        local (Notes)
     */
    public static Checked check(ServerPlayer player, int session, boolean needsNetwork) {
        if (player == null || player instanceof FakePlayer) {
            return refused(Gate.FAKE_PLAYER, null);
        }
        Optional<PhoneService.Held> held = PhoneService.held(player, session);
        if (held.isEmpty()) {
            return refused(Gate.NO_SESSION, null);
        }
        PhoneService.Held h = held.get();
        if (!h.unlocked()) {
            return refused(Gate.LOCKED, h);
        }
        if (PhoneItem.stored(h.phone()) <= 0) {
            return refused(Gate.NO_BATTERY, h);
        }
        if (!needsNetwork) {
            return new Checked(Gate.OK, h, null, null);
        }
        Either<RelayPlanner.Route, RelayFailure> uplink = PhoneNetwork.uplink(player.server, player, h.phone(),
                h.record().airplane());
        if (uplink.right().isPresent()) {
            return new Checked(Gate.NO_NETWORK, h, null, uplink.right().get());
        }
        return new Checked(Gate.OK, h, uplink.left().get(), null);
    }

    private static Checked refused(Gate gate, @Nullable PhoneService.Held held) {
        return new Checked(gate, held, null, null);
    }
}
