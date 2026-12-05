package dev.oneforallsurvival.phone.net;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DebitPayee;
import dev.oneforallsurvival.economy.debit.DebitPayees;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.grid.supplier.PowerBillMath;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

/**
 * L'abonnement quotidien du téléphone (lot T6, tâche 2, feature 92), créancier du genre {@value #KIND} du prélèvement
 * automatique ; l'émission est appelée par la clôture du téléphone ({@link OperatorDay}), elle-même inscrite comme
 * émetteur du jour.
 *
 * <p><b>Émission</b> ({@link #issueDay}) : une facture publique par carte active à titulaire nommé, autre que le
 * fondateur en vigueur de son opérateur ({@link PhoneBillingRules}), au tarif du jour qui se clôt, si au moins une
 * antenne de l'opérateur a consommé dans la journée. Chaque carte sous {@code try}. La référence garde le taux de taxe du
 * jour clos : un changement de taxe ne touche que les factures suivantes, même pour une facture représentée.
 *
 * <p><b>Paiement</b> ({@link #receive}) : la taxe (arrondie en dessous) au trésor, le reste à la caisse de l'opérateur.
 * Si la caisse ou le trésor n'a pas la place, rien n'est versé et une exception remonte : le prélèvement rend le montant
 * au débiteur et la facture redevient due ; le fondateur en est prévenu, une fois par opérateur et par jour de clôture.
 * <b>Refus</b> ({@link #refused}, au premier refus de chaque facture) : fondateur prévenu, à sa connexion s'il est
 * absent. Les impayés se lisent dans le registre des factures, jamais en double.
 *
 * <p>Les registres sont ceux du serveur pour {@link #SERVER}, ou ceux donnés au constructeur (essais). Fil du serveur.
 */
public final class PhoneBilling implements DebitPayee {

    /** Le genre des factures d'abonnement ({@code payee} = {@code phone:<référence>}). */
    public static final String KIND = OperatorDay.KIND;

    /** La facturation du serveur, sur ses registres ; inscrite au démarrage du mod. */
    public static final PhoneBilling SERVER = new PhoneBilling(null, null);

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MESSAGE = "message.oneforallsurvival.operator.";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);

    /** Version du format de la référence, écrite en tête. */
    static final String VERSION = "1";

    private static final int FIELDS = 7;

    /**
     * La référence d'une facture d'abonnement, tout ce qui la décrit, figé à l'émission. Écrite
     * {@code 1/<opérateur>/<carte>/<taxe>/<jour>/<tarif>/<numéro>/<nom de l'opérateur>} (le nom vient en dernier : il
     * peut contenir « / »).
     *
     * @param taxPercent la taxe du jour facturé, retenue au paiement quel que soit le jour où il arrive
     * @param epochDay le jour facturé
     */
    public record Ref(String operatorId, UUID simId, int taxPercent, long epochDay, long tariff, String number,
            String operatorName) {

        public String encode() {
            return String.join("/", VERSION, operatorId, simId.toString(), Integer.toString(taxPercent),
                    Long.toString(epochDay), Long.toString(tariff), number, operatorName);
        }

        /** Relit une référence ; vide si elle est abîmée (la facture est alors annulée à sa présentation). */
        public static Optional<Ref> parse(@Nullable String text) {
            if (text == null || !text.startsWith(VERSION + "/")) {
                return Optional.empty();
            }
            String[] parts = text.substring(VERSION.length() + 1).split("/", FIELDS);
            if (parts.length != FIELDS || parts[0].isEmpty() || parts[5].isEmpty()) {
                return Optional.empty();
            }
            try {
                return Optional.of(new Ref(parts[0], UUID.fromString(parts[1]), Integer.parseInt(parts[2]),
                        Long.parseLong(parts[3]), Long.parseLong(parts[4]), parts[5], parts[6]));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }

        public LocalDate day() {
            return LocalDate.ofEpochDay(epochDay);
        }
    }

    @Nullable
    private final PhoneOperators operators;
    @Nullable
    private final InvoiceRegistry invoices;

    /** Par opérateur, le dernier jour de clôture où son fondateur a appris que sa caisse (ou le trésor) est pleine. */
    private final Map<String, LocalDate> tillWarned = new ConcurrentHashMap<>();

    /**
     * @param operators le registre des opérateurs, ou nul pour celui du serveur
     * @param invoices le registre des factures, ou nul pour celui du serveur
     */
    public PhoneBilling(@Nullable PhoneOperators operators, @Nullable InvoiceRegistry invoices) {
        this.operators = operators;
        this.invoices = invoices;
    }

    /** Inscrit cette facturation comme créancier du genre {@value #KIND} (remplace la précédente). */
    public static void install(PhoneBilling billing) {
        DebitPayees.register(KIND, billing);
    }

    private PhoneOperators operators(MinecraftServer server) {
        return operators != null ? operators : PhoneOperators.get(server);
    }

    private InvoiceRegistry invoices(MinecraftServer server) {
        return invoices != null ? invoices : InvoiceRegistry.get(server);
    }

    /** La référence d'une facture d'abonnement ; vide pour une autre facture ou une référence abîmée. */
    public static Optional<Ref> ref(Invoice invoice) {
        return KIND.equals(invoice.payeeKind()) ? Ref.parse(invoice.payeeRef()) : Optional.empty();
    }

    // ---------------------------------------------------------------------------------------------
    // Émission (clôture du jour)
    // ---------------------------------------------------------------------------------------------

    /**
     * Émet les factures du jour {@code day}, avec les tarifs, la taxe, les fondateurs et la consommation des antennes
     * tels qu'ils sont à cet instant : à appeler avant de faire entrer en vigueur ceux du lendemain. Une carte en erreur
     * n'arrête pas les autres, et sa facture, si elle était émise, est annulée.
     *
     * @return les factures émises
     */
    public List<Invoice> issueDay(MinecraftServer server, LocalDate day, long now) {
        PhoneOperators registry = operators(server);
        InvoiceRegistry bills = invoices(server);
        List<Invoice> out = new ArrayList<>();
        for (PhoneOperator op : registry.all()) {
            boolean ran = registry.antennasOf(op.id()).stream().anyMatch(antenna -> antenna.feToday() > 0L);
            for (SimCard card : registry.cardsOf(op.id())) {
                Invoice issued = null;
                try {
                    if (!PhoneBillingRules.bills(card, op.founder(), op.tariff(), ran)) {
                        continue;
                    }
                    Ref ref = new Ref(op.id(), card.simId(), registry.taxPercent(), day.toEpochDay(), op.tariff(),
                            card.number(), op.name());
                    // Le motif brut gardé au registre est neutre ; le papier affiche le motif traduit (describe).
                    issued = bills.issuePublic(KIND, ref.encode(), op.founder(), op.founderName(), card.holder(),
                            card.holderName(), op.tariff(), op.name() + " " + DAY.format(day), now);
                    out.add(issued);
                    LOGGER.info("Telephone : facture d'abonnement {} emise pour le {}", issued.shortId(), day);
                } catch (RuntimeException e) {
                    if (issued != null) {
                        bills.cancel(issued.id(), now);
                    }
                    LOGGER.warn("Telephone : facture d'abonnement du {} en echec chez l'operateur {}", day, op.id(), e);
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Créancier
    // ---------------------------------------------------------------------------------------------

    /** L'opérateur de la référence existe-t-il encore ? Sinon la facture est annulée à sa présentation. */
    @Override
    public boolean exists(MinecraftServer server, String ref) {
        return Ref.parse(ref).map(r -> operators(server).byId(r.operatorId()).isPresent()).orElse(false);
    }

    @Override
    public void receive(MinecraftServer server, Invoice invoice, long amount) {
        Ref ref = Ref.parse(invoice.payeeRef())
                .orElseThrow(() -> new IllegalStateException("reference abimee : facture " + invoice.shortId()));
        PhoneOperators registry = operators(server);
        PhoneOperator op = registry.byId(ref.operatorId())
                .orElseThrow(() -> new IllegalStateException("operateur disparu : " + ref.operatorId()));
        long tax = PowerBillMath.tax(amount, ref.taxPercent());
        EnumMap<Coin, Long> toTreasury = CoinMath.decompose(tax);
        EnumMap<Coin, Long> toTill = CoinMath.decompose(amount - tax);
        TreasuryAccount treasury = TreasuryAccount.get(server);
        boolean room = true;
        for (Map.Entry<Coin, Long> part : toTill.entrySet()) {
            room &= registry.tillRoom(op.id(), part.getKey()) >= part.getValue();
        }
        for (Map.Entry<Coin, Long> part : toTreasury.entrySet()) {
            room &= treasury.room(part.getKey()) >= part.getValue();
        }
        if (!room) {
            // Rien n'est versé : le prélèvement rend le montant au débiteur et la facture redevient due.
            warnTillFull(server, registry, op, invoice);
            throw new IllegalStateException("caisse de l'operateur " + op.id() + " ou tresor plein pour la facture "
                    + invoice.shortId());
        }
        if (tax > 0L) {
            treasury.credit(toTreasury, TreasuryLedger.Kind.PHONE_TAX, invoice.debtor(), invoice.debtorName(),
                    "taxe sur le téléphone, facture " + invoice.shortId() + " (" + op.name() + ")");
            EconomyLedger.get(server).transferred(MoneyTransfer.PHONE_TAX, tax, invoice.debtor(),
                    "taxe sur le téléphone " + invoice.shortId() + " " + invoice.debtorName() + " -> trésor");
        }
        toTill.forEach((coin, count) -> registry.deposit(op.id(), coin, count));
        EconomyLedger.get(server).phonePaid(amount);
    }

    /**
     * Un avis par opérateur et par jour de clôture, quel que soit le nombre de cartes : un avis par facture remplirait la
     * file des avis d'un fondateur absent ({@link PhoneOperators#MAX_NOTICES}).
     */
    private void warnTillFull(MinecraftServer server, PhoneOperators registry, PhoneOperator op, Invoice invoice) {
        LocalDate day = EconomyCalendar.payDay(invoice.settledAt(), EconomyCalendar.configuredZone(),
                EconomyConfig.payHour());
        if (!day.equals(tillWarned.put(op.id(), day))) {
            OperatorActions.notify(server, registry, op.founder(),
                    Component.translatable(MESSAGE + "till_full", op.name(), invoice.shortId()));
        }
    }

    @Override
    public void refused(MinecraftServer server, Invoice invoice, long now) {
        Optional<Ref> ref = Ref.parse(invoice.payeeRef());
        if (ref.isEmpty()) {
            return;
        }
        PhoneOperators registry = operators(server);
        registry.byId(ref.get().operatorId()).ifPresent(op -> OperatorActions.notify(server, registry, op.founder(),
                Component.translatable(MESSAGE + "founder_unpaid", op.name(), SimNumbers.format(ref.get().number()),
                        invoice.debtorName(), invoice.shortId(), CoinMath.format(invoice.amount()))));
    }

    @Override
    public Component describe(Invoice invoice) {
        Optional<Ref> ref = Ref.parse(invoice.payeeRef());
        if (ref.isEmpty()) {
            return Component.literal(invoice.reason());
        }
        Ref r = ref.get();
        return Component.translatable(MESSAGE + "bill", r.operatorName(), SimNumbers.format(r.number()),
                DAY.format(r.day()), CoinMath.format(r.tariff()));
    }
}
