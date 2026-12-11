package dev.oneforallsurvival.police;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DebitPayee;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * Le créancier des contraventions (genre {@code fine}) : le trésor de la ville. Un prélèvement payé le crédite (ligne
 * {@code FINE}) et écrit « payée » au casier du contrevenant.
 */
public final class FinePayee implements DebitPayee {

    public static final String KIND = "fine";
    /** Un seul trésor : la référence ne désigne personne d'autre. */
    public static final String REF = "town";
    /** L'émetteur des factures d'amende : aucun joueur ne porte cet identifiant. */
    public static final UUID TREASURY_ID =
            UUID.nameUUIDFromBytes("oneforallsurvival:treasury".getBytes(StandardCharsets.UTF_8));
    public static final String TREASURY_NAME = "Trésor de la ville";

    public static final FinePayee INSTANCE = new FinePayee();

    private FinePayee() {}

    @Override
    public boolean exists(MinecraftServer server, String ref) {
        return true;
    }

    @Override
    public void receive(MinecraftServer server, Invoice invoice, long amount) {
        TreasuryAccount treasury = TreasuryAccount.get(server);
        EnumMap<Coin, Long> coins = CoinMath.decompose(amount);
        for (Map.Entry<Coin, Long> part : coins.entrySet()) {
            if (treasury.room(part.getKey()) < part.getValue()) {
                // Le prélèvement rend alors le montant au débiteur et la facture redevient due.
                throw new IllegalStateException("tresor plein pour la facture " + invoice.shortId());
            }
        }
        String label = FineRules.label(invoice.reason());
        treasury.credit(coins, TreasuryLedger.Kind.FINE, invoice.debtor(), invoice.debtorName(),
                "contravention " + invoice.shortId() + " (" + label + ")");
        CriminalRecords records = CriminalRecords.get(server);
        records.remember(invoice.debtor(), invoice.debtorName());
        records.add(invoice.debtor(), new CriminalRecords.Line(0L, EconomyClock.now(), PoliceAction.FINE_PAID,
                TREASURY_ID, TREASURY_NAME, FineService.recordText(invoice, "payée")));
    }

    /** La facture reste due et le casier dit déjà « impayée » : le trésor n'a rien à apprendre. */
    @Override
    public void refused(MinecraftServer server, Invoice invoice, long now) {}

    @Override
    public Component describe(Invoice invoice) {
        return Component.translatable("message.oneforallsurvival.fine.reason", FineRules.label(invoice.reason()));
    }
}
