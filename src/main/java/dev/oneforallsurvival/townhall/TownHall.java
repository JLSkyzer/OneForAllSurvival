package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import org.slf4j.Logger;

/**
 * La façade que chaque geste du maire (ou de l'équipe qui le remplace) appelle, à côté de sa ligne du journal de
 * l'économie : une décision s'inscrit au registre public ({@link TownRecord}), une dépense du trésor prévient en plus
 * l'équipe quand elle dépasse le seuil ({@link SpendAlert}).
 *
 * <p>{@code decided} et {@code spent} s'appellent <b>après l'effet</b> et <b>jamais sur un refus</b> : un geste refusé
 * n'écrit rien. Fil du serveur.
 */
public final class TownHall {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MESSAGE = "message.oneforallsurvival.townhall.";

    /** La livraison des annonces ({@link AnnouncementDelivery#afterDecision}), posée au chargement du mod. */
    private static BiConsumer<MinecraftServer, TownRecord.Entry> autoAnnouncer = (server, entry) -> {};

    private TownHall() {}

    /** L'écouteur appelé après l'écriture de chaque décision ({@link #decided}), pour les annonces automatiques. */
    public static void setAutoAnnouncer(BiConsumer<MinecraftServer, TownRecord.Entry> announcer) {
        autoAnnouncer = announcer;
    }

    /**
     * Le motif facultatif d'une commande : vide ou absent vaut « sans motif » ({@code Optional.of("")}) ; sinon les
     * règles de {@link TreasuryActionPacket#validReason} ; un motif invalide rend {@code Optional.empty()} (la commande
     * refuse, rien n'est fait).
     */
    public static Optional<String> reason(@Nullable String raw) {
        if (raw == null || raw.strip().isEmpty()) {
            return Optional.of("");
        }
        return TreasuryActionPacket.validReason(raw);
    }

    /**
     * Comme {@link #reason}, et un motif invalide est refusé à la source (clé {@code bad_reason}) : le geste ne se fait
     * pas.
     */
    public static Optional<String> reasonOrRefuse(CommandSourceStack source, @Nullable String raw) {
        Optional<String> reason = reason(raw);
        if (reason.isEmpty()) {
            source.sendFailure(Component.translatable("command.oneforallsurvival.townhall.bad_reason",
                    EconomyConfig.treasuryReasonMax()));
        }
        return reason;
    }

    /** Un texte libre prêt pour le registre : sans caractère de contrôle ni « § » (jamais de mise en forme). */
    static String clean(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        raw.codePoints().forEach(c -> {
            if (!Character.isISOControl(c) && c != 0xA7 && Character.getType(c) != Character.FORMAT) {
                out.appendCodePoint(c);
            }
        });
        return out.toString().strip();
    }

    /** Inscrit une décision prise par la source de la commande (maire ou équipe). */
    public static TownRecord.Entry decided(CommandSourceStack source, RecordSubject subject, String target,
            String before, String after, long amount, String reason) {
        return decided(source.getServer(), RecordAuthor.of(source), subject, target, before, after, amount, reason);
    }

    /** Inscrit une décision prise par ce joueur (un panneau, un paquet). */
    public static TownRecord.Entry decided(ServerPlayer player, RecordSubject subject, String target, String before,
            String after, long amount, String reason) {
        return decided(player.server, RecordAuthor.of(player), subject, target, before, after, amount, reason);
    }

    /**
     * Inscrit une décision d'un auteur donné (déterminé avant l'effet quand celui-ci change son statut), puis prévient
     * l'écouteur des annonces automatiques.
     */
    public static TownRecord.Entry decided(MinecraftServer server, RecordAuthor author, RecordSubject subject,
            String target, String before, String after, long amount, String reason) {
        TownRecord.Entry entry = TownRecord.get(server).add(author, subject, clean(target), clean(before), clean(after),
                amount, null, "", clean(reason), EconomyClock.now());
        autoAnnouncer.accept(server, entry);
        return entry;
    }

    /**
     * Inscrit une dépense du trésor ({@code TREASURY_SPEND}, au {@code beneficiary} qui la reçoit), puis prévient
     * l'équipe connectée si elle franchit le seuil {@code treasurySpendAlert}. Le total du jour de l'auteur se relit du
     * registre avant l'écriture : aucune donnée de plus.
     */
    public static TownRecord.Entry spent(ServerPlayer player, long amount, @Nullable UUID beneficiary,
            String beneficiaryName, String reason) {
        MinecraftServer server = player.server;
        TownRecord record = TownRecord.get(server);
        long now = EconomyClock.now();
        long spentBefore = record.spentToday(player.getUUID(), now);
        String cleaned = clean(reason);
        TownRecord.Entry entry = record.add(RecordAuthor.of(player), RecordSubject.TREASURY_SPEND, "", "", "", amount,
                beneficiary, clean(beneficiaryName), cleaned, now);
        if (SpendAlert.alert(amount, spentBefore, EconomyConfig.treasurySpendAlert())) {
            long total = Long.MAX_VALUE - spentBefore < amount ? Long.MAX_VALUE : spentBefore + amount;
            String name = player.getGameProfile().getName();
            LOGGER.warn("Tresor : depense de {} cuivres par {} ({} aujourd'hui), au-dela du seuil d'alerte de {}",
                    amount, name, total, EconomyConfig.treasurySpendAlert());
            Component notice = Component.translatable(MESSAGE + "spend_alert", CoinMath.format(amount), name,
                    CoinMath.format(total), cleaned);
            for (ServerPlayer staff : server.getPlayerList().getPlayers()) {
                if (!(staff instanceof FakePlayer) && staff.hasPermissions(2)) {
                    staff.sendSystemMessage(notice);
                }
            }
        }
        return entry;
    }
}
