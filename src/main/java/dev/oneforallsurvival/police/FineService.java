package dev.oneforallsurvival.police;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CommerceDelivery;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.debit.DirectDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceItem;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Invoice;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry.Status;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.townhall.TownFines;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/**
 * Les contraventions (feature 60) : une amende est une facture publique de genre {@code fine}, au profit du trésor,
 * présentée aussitôt puis à chaque minuit tant qu'elle reste due. L'avis remis au contrevenant est l'objet facture.
 * Tout se décide ici, côté serveur.
 */
public final class FineService {

    /** Ce qu'a donné une demande de contravention. {@code TOO_MANY} : trop de factures dues chez cette personne. */
    public enum Outcome { DONE, NOT_ALLOWED, TOO_FAR, MASKED, BAD_MOTIF, BAD_AMOUNT, TOO_SOON, TOO_MANY }

    private static final String MESSAGE = "message.oneforallsurvival.fine.";

    /** Tic du serveur de la dernière contravention dressée par chaque policier (en mémoire seulement). */
    private static final Map<UUID, Integer> LAST = new HashMap<>();

    private FineService() {}

    /** Essais seulement : le délai entre deux contraventions de ce policier ne s'applique plus. */
    public static void resetCooldown(UUID officer) {
        LAST.remove(officer);
    }

    /**
     * Le carnet s'ouvre sur {@code target} : mêmes refus que la contravention (métier, à terre, distance, visage caché),
     * puis l'écran avec les motifs du barème.
     */
    public static void open(ServerPlayer officer, ServerPlayer target) {
        if (!mayWork(officer) || officer.getUUID().equals(target.getUUID()) || target.hasDisconnected()
                || !PoliceRestraints.mayAct(officer, target)) {
            return;
        }
        if (officer.level() != target.level() || officer.distanceTo(target) > PoliceConfig.actionReach()) {
            tell(officer, Component.translatable(PoliceRestraints.KEY + "too_far", PoliceLog.visibleName(target)));
            return;
        }
        if (NameVisibility.hidesName(target)) {
            tell(officer, Component.translatable(MESSAGE + "masked"));
            return;
        }
        List<FineOpenPacket.Motif> motifs = TownFines.get(officer.server).motifs().stream()
                .filter(m -> m.amount() > 0L)
                .map(m -> new FineOpenPacket.Motif(m.id(), m.label(), m.amount()))
                .toList();
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> officer), new FineOpenPacket(target.getId(),
                PoliceLog.visibleName(target).getString(), motifs, PoliceConfig.freeFineMaxAmount()));
    }

    /** La demande de l'écran : sans le carnet en main, rien. */
    public static void receive(ServerPlayer officer, FineIssuePacket packet) {
        if (!officer.getMainHandItem().is(PoliceRegistry.FINE_BOOK.get())
                && !officer.getOffhandItem().is(PoliceRegistry.FINE_BOOK.get())) {
            return;
        }
        if (officer.serverLevel().getEntity(packet.target()) instanceof ServerPlayer target) {
            issue(officer, target, packet.motif(), packet.label(), packet.amount());
        }
    }

    /**
     * {@code officer} dresse une contravention à {@code target}. {@code motifId} vide : motif libre
     * {@code freeLabel} / {@code freeAmount} ; sinon le montant est celui du barème et le reste est ignoré.
     */
    public static Outcome issue(ServerPlayer officer, ServerPlayer target, String motifId, String freeLabel,
            long freeAmount) {
        if (!mayWork(officer) || officer.getUUID().equals(target.getUUID()) || target.hasDisconnected()
                || !PoliceRestraints.mayAct(officer, target)) {
            return Outcome.NOT_ALLOWED;
        }
        if (officer.level() != target.level() || officer.distanceTo(target) > PoliceConfig.actionReach()) {
            tell(officer, Component.translatable(PoliceRestraints.KEY + "too_far", PoliceLog.visibleName(target)));
            return Outcome.TOO_FAR;
        }
        // La prélever dirait qui se cache : la cagoule s'ôte d'abord, à la fouille.
        if (NameVisibility.hidesName(target)) {
            tell(officer, Component.translatable(MESSAGE + "masked"));
            return Outcome.MASKED;
        }
        MinecraftServer server = officer.server;
        String label;
        long amount;
        if (motifId == null || motifId.isEmpty()) {
            label = FineRules.cleanLabel(freeLabel).orElse(null);
            if (label == null) {
                tell(officer, Component.translatable(MESSAGE + "bad_motif"));
                return Outcome.BAD_MOTIF;
            }
            amount = freeAmount;
            if (!FineRules.freeAmountOk(amount, PoliceConfig.freeFineMaxAmount())) {
                tell(officer, Component.translatable(MESSAGE + "bad_amount",
                        CoinMath.format(PoliceConfig.freeFineMaxAmount())));
                return Outcome.BAD_AMOUNT;
            }
        } else {
            TownFines.Motif motif = TownFines.get(server).motif(motifId).orElse(null);
            if (motif == null) {
                tell(officer, Component.translatable(MESSAGE + "bad_motif"));
                return Outcome.BAD_MOTIF;
            }
            label = motif.label();
            amount = motif.amount();
            if (amount <= 0L) {
                tell(officer, Component.translatable(MESSAGE + "free_motif", label));
                return Outcome.BAD_AMOUNT;
            }
        }
        int tick = server.getTickCount();
        Integer last = LAST.get(officer.getUUID());
        // Un écart négatif : le compteur est reparti de zéro (autre monde du même jeu).
        if (last != null && tick - last >= 0 && tick - last < PoliceConfig.fineCooldownSeconds() * 20) {
            tell(officer, Component.translatable(MESSAGE + "too_soon"));
            return Outcome.TOO_SOON;
        }
        InvoiceRegistry registry = InvoiceRegistry.get(server);
        long due = registry.owedBy(target.getUUID()).stream()
                .filter(i -> i.status() == Status.DUE && FinePayee.KIND.equals(i.payeeKind())).count();
        if (due >= EconomyConfig.invoiceMaxDuePerDebtor()) {
            tell(officer, Component.translatable(MESSAGE + "too_many", PoliceLog.visibleName(target)));
            return Outcome.TOO_MANY;
        }
        LAST.put(officer.getUUID(), tick);

        long now = EconomyClock.now();
        Invoice invoice = registry.issuePublic(FinePayee.KIND, FinePayee.REF, FinePayee.TREASURY_ID,
                FinePayee.TREASURY_NAME, target.getUUID(), target.getGameProfile().getName(), amount,
                FineRules.reason(label), now);
        // « Impayée » avant le prélèvement, qui écrit « payée » s'il aboutit.
        PoliceLog.gesture(officer, target, PoliceAction.FINE, recordText(invoice, "impayée"));
        officer.sendSystemMessage(Component.translatable(MESSAGE + "issued", invoice.shortId(),
                PoliceLog.visibleName(target), label, CoinMath.format(amount)));
        target.sendSystemMessage(Component.translatable(MESSAGE + "issued_you", invoice.shortId(), label,
                CoinMath.format(amount)));
        DirectDebit.present(server, registry, invoice, now);
        Invoice after = registry.get(invoice.id()).orElse(invoice);
        if (after.status() == Status.PAID) {
            officer.sendSystemMessage(Component.translatable(MESSAGE + "paid_officer", invoice.shortId()));
        }
        CommerceDelivery.giveBack(target, List.of(notice(after)));
        return Outcome.DONE;
    }

    /** L'avis de contravention : l'objet facture de l'amende, sous son nom à lui. */
    static ItemStack notice(Invoice invoice) {
        ItemStack stack = InvoiceItem.of(invoice);
        stack.setHoverName(Component.translatable("item.oneforallsurvival.fine_notice")
                .withStyle(style -> style.withItalic(false)));
        return stack;
    }

    /**
     * Note « payée à la main » la contravention due de numéro {@code shortId} : aucune pièce ne bouge, elle n'est plus
     * prélevée. Faux si le joueur n'y a pas droit ou si ce numéro ne désigne pas une contravention due.
     */
    public static boolean settleByHand(ServerPlayer officer, String shortId) {
        if (!mayWork(officer)) {
            return false;
        }
        MinecraftServer server = officer.server;
        InvoiceRegistry registry = InvoiceRegistry.get(server);
        String wanted = shortId.trim().toLowerCase(Locale.ROOT);
        List<Invoice> found = registry.duePublic().stream()
                .filter(i -> FinePayee.KIND.equals(i.payeeKind()))
                .filter(i -> i.shortId().equals(wanted) || i.id().toString().equals(wanted))
                .toList();
        if (found.size() != 1) {
            return false;
        }
        Invoice invoice = found.get(0);
        if (!registry.settlePublicByHand(invoice.id(), FinePayee.TREASURY_ID, EconomyClock.now())) {
            return false;
        }
        CriminalRecords records = CriminalRecords.get(server);
        String text = recordText(invoice, "payée à la main");
        records.remember(invoice.debtor(), invoice.debtorName());
        records.add(invoice.debtor(), CriminalRecords.draft(officer, PoliceAction.FINE_SETTLED, text));
        PoliceJournal.record(officer.createCommandSourceStack(), invoice.debtor(), invoice.debtorName(),
                PoliceAction.FINE_SETTLED, text);
        ServerPlayer debtor = server.getPlayerList().getPlayer(invoice.debtor());
        if (debtor != null) {
            debtor.sendSystemMessage(Component.translatable(MESSAGE + "settled_you", invoice.shortId()));
        }
        return true;
    }

    /** La ligne du casier d'une contravention, dans son état. */
    static String recordText(Invoice invoice, String state) {
        return "contravention " + invoice.shortId() + " : " + FineRules.label(invoice.reason()) + ", "
                + invoice.amount() + " cuivres, " + state;
    }

    /** Le métier ou l'équipe, jamais un faux joueur, ni à terre, ni étourdi, ni menotté. */
    private static boolean mayWork(ServerPlayer officer) {
        return !(officer instanceof FakePlayer) && RoleGate.requirePolice(officer)
                && !DownedService.isDowned(officer)
                && PoliceRestraints.may(officer, RestraintRules.Gesture.USE_ITEM);
    }

    private static void tell(ServerPlayer player, Component message) {
        player.displayClientMessage(message, false);
    }
}
