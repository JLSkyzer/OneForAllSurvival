package dev.oneforallsurvival.townhall.desk;

import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CommerceDelivery;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.townhall.TownHall;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Le versement du trésor à un joueur, présent ou absent (feature 104) : tout ou rien, aucune pièce créée ni détruite.
 * Le trésor est débité exactement du montant (monnaie rendue au trésor), puis la somme arrive comme un salaire
 * ({@link CommerceDelivery#payToSafeFirst} : coffre-fort, inventaire, sinon en attente), puis la dépense est notée au
 * registre du trésor, au journal de l'économie et au registre public. Le bénéficiaire est prévenu, à sa connexion s'il
 * est absent. Le maire peut se verser une prime : le jeu montre, le RP juge. Fil du serveur.
 *
 * <p>Le droit n'est pas contrôlé ici : {@link TownDesk#apply} l'a fait.
 */
public final class TownPayment {

    private static final String NOTICE = "message.oneforallsurvival.townhall.paid";

    private TownPayment() {}

    /** Un joueur connu : son identifiant et son nom exact. */
    private record Payee(UUID id, String name) {}

    /**
     * Le joueur de ce nom (casse ignorée) : le connecté qui le porte, sinon le seul joueur déjà venu sous ce nom
     * ({@link UsernameCache}). Vide si le nom est inconnu ou porté par plusieurs absents.
     */
    private static Optional<Payee> find(MinecraftServer server, String raw) {
        String wanted = raw.strip();
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        ServerPlayer online = server.getPlayerList().getPlayerByName(wanted);
        if (online != null) {
            return online instanceof FakePlayer ? Optional.empty()
                    : Optional.of(new Payee(online.getUUID(), online.getGameProfile().getName()));
        }
        List<Payee> found = new ArrayList<>();
        for (Map.Entry<UUID, String> known : UsernameCache.getMap().entrySet()) {
            if (known.getValue().equalsIgnoreCase(wanted)) {
                found.add(new Payee(known.getKey(), known.getValue()));
            }
        }
        return found.size() == 1 ? Optional.of(found.get(0)) : Optional.empty();
    }

    /** Verse {@code amount} cuivres du trésor à {@code playerName}, au motif donné (obligatoire). */
    public static TownDesk.Result pay(ServerPlayer author, String playerName, long amount, String reason) {
        Optional<String> why = TreasuryActionPacket.validReason(reason);
        if (why.isEmpty()) {
            return TownDesk.Result.BAD_REASON;
        }
        if (amount <= 0L) {
            return TownDesk.Result.BAD_VALUE;
        }
        MinecraftServer server = author.server;
        Optional<Payee> payee = find(server, playerName);
        if (payee.isEmpty()) {
            return TownDesk.Result.NOT_FOUND;
        }
        TreasuryAccount account = TreasuryAccount.get(server);
        if (!account.payValue(amount)) {
            return TownDesk.Result.INSUFFICIENT;
        }
        UUID to = payee.get().id();
        String toName = payee.get().name();
        CommerceDelivery.payToSafeFirst(server, to, amount);
        String authorName = author.getGameProfile().getName();
        account.note(new TreasuryLedger.Line(System.currentTimeMillis(), author.getUUID(), authorName,
                TreasuryLedger.Kind.SPEND, amount, "Versement à " + toName + " : " + why.get()));
        EconomyLedger.get(server).transferred(MoneyTransfer.TREASURY_SPEND, amount, author.getUUID(),
                authorName + " à " + toName + " : " + why.get());
        TownHall.spent(author, amount, to, toName, why.get());

        Component notice = Component.translatable(NOTICE, CoinMath.format(amount), why.get());
        ServerPlayer online = server.getPlayerList().getPlayer(to);
        if (online != null) {
            online.sendSystemMessage(notice);
        } else {
            TownPaymentNotices.get(server).add(to, amount, why.get());
        }
        author.sendSystemMessage(Component.translatable(NOTICE + "_sent", CoinMath.format(amount), toName));
        return TownDesk.Result.DONE;
    }
}
