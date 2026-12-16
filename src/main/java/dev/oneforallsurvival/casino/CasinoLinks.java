package dev.oneforallsurvival.casino;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Relier un bloc de jeu (ou un PNJ) à son coffre, à la pose et sans commande (cahier du casino, « Relier un bloc à son
 * coffre »). Les blocs de jeu des lots suivants appellent {@link #resolve} dans leur pose :
 * <ul>
 *   <li>un joueur au statut casino : le bloc est relié au coffre de son statut ;</li>
 *   <li>un membre de l'équipe sans statut : le coffre qu'il a retenu ({@link CasinoSelection}) ;</li>
 *   <li>sinon la pose est refusée, avec un message qui dit quoi faire.</li>
 * </ul>
 */
public final class CasinoLinks {

    public static final String MESSAGE = "message.oneforallsurvival.casino.link.";

    /** @param casino le casino relié, ou vide si refusé ; @param refusalKey la clé du message de refus, ou nulle */
    public record Link(Optional<String> casino, String refusalKey) {
        public boolean linked() {
            return casino.isPresent();
        }
    }

    private CasinoLinks() {}

    public static Link resolve(ServerPlayer player) {
        if (player == null || player instanceof FakePlayer) {
            return new Link(Optional.empty(), MESSAGE + "no_player");
        }
        CasinoAccounts accounts = CasinoAccounts.get(player.server);
        Optional<String> status = accounts.casinoOf(player.getUUID());
        if (status.isPresent()) {
            return new Link(status, null);
        }
        if (CasinoRules.staff(player)) {
            Optional<String> chosen = CasinoSelection.of(player.getUUID()).flatMap(accounts::displayName);
            if (chosen.isPresent()) {
                return new Link(chosen, null);
            }
            return new Link(Optional.empty(), MESSAGE + "select_first");
        }
        return new Link(Optional.empty(), MESSAGE + "no_status");
    }
}
