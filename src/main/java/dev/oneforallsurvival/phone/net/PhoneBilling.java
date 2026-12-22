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
import dev.oneforallsurvival.economy.debit.DirectDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceService.PayResult;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.grid.supplier.PowerBillMath;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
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
 * <b>Refus</b> ({@link #refused}, au premier refus de chaque facture) : fondateur prévenu ; absent, il ne garde qu'un de
 * ces avis par opérateur et reçoit à sa connexion le rappel des impayés ({@link #announceFounder}). Les impayés se
 * lisent dans le registre des factures ({@link #unpaidByCard}), jamais en double ; la suppression de l'opérateur les
 * annule ({@link #cancelDue}).
 *
 * <p>Les registres sont ceux du serveur pour {@link #SERVER}, ou ceux donnés au constructeur (essais). Fil du serveur.
 */
public final class PhoneBilling implements DebitPayee {

    /** Le genre des factures d'abonnement ({@code payee} = {@code phone:<référence>}). */
    public static final String KIND = OperatorDay.KIND;

    /** La facturation du serveur, sur ses registres ; inscrite au démarrage du mod. */
    public static final PhoneBilling SERVER = new PhoneBilling(null, null);

    /** La facturation inscrite : celle que lisent la connexion d'un joueur et les vues. */
    private static volatile PhoneBilling installed = SERVER;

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
        installed = billing;
        DebitPayees.register(KIND, billing);
    }

    /** La facturation inscrite ({@link #install}) : celle dont les vues lisent les impayés. */
    public static PhoneBilling installed() {
        return installed;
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
    // Impayés, rappel au fondateur, annulation
    // ---------------------------------------------------------------------------------------------

    /** Les factures d'abonnement dues à cet opérateur. */
    private static List<Invoice> due(InvoiceRegistry invoices, String operatorId) {
        List<Invoice> out = new ArrayList<>();
        for (Invoice invoice : invoices.duePublic()) {
            if (ref(invoice).map(r -> r.operatorId().equals(operatorId)).orElse(false)) {
                out.add(invoice);
            }
        }
        return out;
    }

    /**
     * Les impayés de cet opérateur carte par carte : la somme des factures dues de chaque carte dont le débiteur est son
     * titulaire (qui ne change jamais ; « Remplacer la carte » garde la ligne, donc ses impayés). Une carte sans impayé
     * n'y figure pas.
     *
     * @return identifiant de carte → total dû, en cuivres
     */
    public Map<UUID, Long> unpaidByCard(MinecraftServer server, String operatorId) {
        PhoneOperators registry = operators(server);
        Map<UUID, Long> out = new HashMap<>();
        for (Invoice invoice : due(invoices(server), operatorId)) {
            UUID simId = ref(invoice).orElseThrow().simId();
            if (registry.card(simId).map(card -> invoice.debtor().equals(card.holder())).orElse(false)) {
                out.merge(simId, invoice.amount(), PhoneBilling::saturatedAdd);
            }
        }
        return out;
    }

    /** Les impayés de cette carte, en cuivres (voir {@link #unpaidByCard}). */
    public long unpaid(MinecraftServer server, SimCard card) {
        return unpaidByCard(server, card.operatorId()).getOrDefault(card.simId(), 0L);
    }

    /** Rappelle au fondateur qui se connecte les impayés de ses abonnés (nombre et total), s'il y en a. */
    public void announceFounder(ServerPlayer player) {
        Optional<PhoneOperator> op = operators(player.server).byFounder(player.getUUID());
        if (op.isEmpty()) {
            return;
        }
        List<Invoice> dues = due(invoices(player.server), op.get().id());
        if (dues.isEmpty()) {
            return;
        }
        long total = 0L;
        for (Invoice invoice : dues) {
            total = saturatedAdd(total, invoice.amount());
        }
        player.sendSystemMessage(Component.translatable(MESSAGE + "founder_unpaid_summary", op.get().name(),
                dues.size(), CoinMath.format(total)));
    }

    /** Branché sur la connexion : les impayés des abonnés du fondateur qui se connecte. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            installed.announceFounder(player);
        }
    }

    /**
     * Annule les factures d'abonnement dues à cet opérateur (suppression) : aucune pièce ne bouge.
     *
     * @return débiteur → nombre de ses factures annulées
     */
    public static Map<UUID, Integer> cancelDue(InvoiceRegistry invoices, String operatorId, long now) {
        Map<UUID, Integer> out = new LinkedHashMap<>();
        for (Invoice invoice : due(invoices, operatorId)) {
            if (invoices.cancel(invoice.id(), now)) {
                out.merge(invoice.debtor(), 1, Integer::sum);
            }
        }
        return out;
    }

    static long saturatedAdd(long a, long b) {
        long sum = a + b;
        return sum < a ? Long.MAX_VALUE : sum;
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
        reactivateIfSettled(server, registry, op, ref.simId());
    }

    /**
     * Une carte suspendue dont le dernier impayé vient d'être réglé se réactive d'elle-même : le titulaire (qui paie par
     * le téléphone, le papier de la facture ou le prélèvement) n'a pas à attendre le fondateur. La facture réglée est
     * déjà marquée payée quand le créancier la reçoit : elle ne compte plus dans les impayés.
     */
    private void reactivateIfSettled(MinecraftServer server, PhoneOperators registry, PhoneOperator op, UUID simId) {
        SimCard card = registry.card(simId).orElse(null);
        if (card == null || card.state() != SimCard.State.SUSPENDED || unpaid(server, card) > 0L
                || !registry.setState(simId, SimCard.State.ACTIVE)) {
            return;
        }
        String number = SimNumbers.format(card.number());
        LOGGER.info("Telephone : carte {} de {} reactivee, impaye regle", number, op.name());
        if (card.holder() != null) {
            OperatorActions.notify(server, registry, card.holder(),
                    Component.translatable(MESSAGE + "sim_reactivated", number, op.name()));
        }
        OperatorActions.notify(server, registry, op.founder(),
                Component.translatable(MESSAGE + "founder_reactivated", op.name(), number));
    }

    /** Ce qu'a donné {@link #payUnpaid}. */
    public enum PayOutcome { PAID, NOTHING_DUE, CANNOT_PAY, NO_ROOM }

    /**
     * Le titulaire règle les impayés de sa carte avec ce qu'il porte (tout ou rien par facture, de la plus ancienne à la
     * plus récente, monnaie rendue dans l'inventaire) ; la carte suspendue dont plus rien n'est dû se réactive
     * ({@link #receive}). S'arrête à la première facture qu'il ne peut pas payer.
     */
    public PayOutcome payUnpaid(ServerPlayer player, SimCard card) {
        if (card.holder() == null || !card.holder().equals(player.getUUID())) {
            return PayOutcome.NOTHING_DUE;
        }
        InvoiceRegistry bills = invoices(player.server);
        List<Invoice> mine = new ArrayList<>();
        for (Invoice invoice : due(bills, card.operatorId())) {
            if (ref(invoice).map(r -> r.simId().equals(card.simId())).orElse(false)
                    && invoice.debtor().equals(player.getUUID())) {
                mine.add(invoice);
            }
        }
        if (mine.isEmpty()) {
            return PayOutcome.NOTHING_DUE;
        }
        mine.sort(java.util.Comparator.comparingLong(Invoice::issuedAt));
        for (Invoice invoice : mine) {
            PayResult result = DirectDebit.payNow(player, invoice);
            if (result == PayResult.NO_ROOM) {
                return PayOutcome.NO_ROOM;
            }
            if (result != PayResult.PAID_TO_INVENTORY && result != PayResult.ALREADY_SETTLED) {
                return PayOutcome.CANNOT_PAY;
            }
        }
        return PayOutcome.PAID;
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
        registry.byId(ref.get().operatorId()).ifPresent(op -> {
            // Un fondateur absent n'en garde qu'un par opérateur : un avis par facture chasserait ses autres avis de la
            // file ({@link PhoneOperators#MAX_NOTICES}) ; à sa connexion, le rappel des impayés dit le reste.
            if (server.getPlayerList().getPlayer(op.founder()) == null
                    && registry.hasNotice(op.founder(), MESSAGE + "founder_unpaid", op.name())) {
                return;
            }
            OperatorActions.notify(server, registry, op.founder(), Component.translatable(MESSAGE + "founder_unpaid",
                    op.name(), SimNumbers.format(ref.get().number()), invoice.debtorName(), invoice.shortId(),
                    CoinMath.format(invoice.amount())));
        });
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
