package dev.oneforallsurvival.phone.net;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * La clôture de minuit du téléphone (lot T2, tâche 9 ; abonnement : lot T6), émetteur du jour {@value #KIND} du
 * prélèvement ({@link DailyDebit}). Dans cet ordre : les factures d'abonnement du jour qui se clôt
 * ({@link PhoneBilling#issueDay}, à son tarif et à sa taxe), puis la taxe du lendemain
 * ({@link PhoneOperators#applyNextTax}), puis les tarifs du lendemain ({@link PhoneOperators#applyNextTariffs}, plafond
 * du maire appliqué ; le fondateur est prévenu d'un tarif ramené au plafond et les titulaires d'un changement, tout de
 * suite s'ils sont en ligne, sinon à leur connexion), enfin la consommation du jour des antennes
 * ({@link PhoneOperators#closeAntennaDay}), que l'émission a lue pour savoir si le réseau a tourné.
 *
 * <p>L'horloge est celle de {@link DailyDebit} : un jour n'est clos qu'une fois, une horloge qui recule ne clôt rien, et
 * le rattrapage après un arrêt du serveur est borné ({@code payMaxMissedDays}). Le registre est celui du serveur pour
 * {@link #SERVER}, ou celui donné au constructeur (essais). Fil du serveur.
 */
public final class OperatorDay implements DailyDebit.DayIssuer {

    public static final String KIND = "phone";
    public static final OperatorDay SERVER = new OperatorDay(null, PhoneBilling.SERVER);

    private static final Logger LOGGER = LogUtils.getLogger();

    @Nullable
    private final PhoneOperators operators;
    private final PhoneBilling billing;

    /** @param operators le registre des opérateurs, ou nul pour celui du serveur ; factures au registre du serveur */
    public OperatorDay(@Nullable PhoneOperators operators) {
        this(operators, new PhoneBilling(operators, null));
    }

    /**
     * @param operators le registre des opérateurs, ou nul pour celui du serveur
     * @param billing la facturation de l'abonnement, sur ce même registre
     */
    public OperatorDay(@Nullable PhoneOperators operators, PhoneBilling billing) {
        this.operators = operators;
        this.billing = billing;
    }

    /** Inscrit cette clôture comme émetteur du jour du genre {@value #KIND} (remplace la précédente). */
    public static void install(OperatorDay day) {
        DailyDebit.registerIssuer(KIND, day);
    }

    private PhoneOperators registry(MinecraftServer server) {
        return operators != null ? operators : PhoneOperators.get(server);
    }

    @Override
    public void issue(MinecraftServer server, LocalDate day, long now) {
        PhoneOperators registry = registry(server);
        // L'ordre est fixe : le jour clos se facture avant que la taxe et les tarifs du lendemain entrent en vigueur.
        int bills = billing.issueDay(server, day, now).size();
        registry.applyNextTax();
        List<PhoneOperators.DayChange> changes = registry.applyNextTariffs();
        for (PhoneOperators.DayChange change : changes) {
            Optional<PhoneOperator> op = registry.byId(change.operatorId());
            if (op.isEmpty()) {
                continue;
            }
            try {
                announce(server, registry, op.get(), change);
            } catch (RuntimeException e) {
                LOGGER.warn("Telephone : avis du tarif de {} en echec", op.get().name(), e);
            }
        }
        registry.closeAntennaDay();
        LOGGER.info("Telephone : cloture du {} : {} facture(s) d'abonnement, {} tarif(s) change(s), consommation des "
                + "antennes remise a zero", day, bills, changes.size());
    }

    private static void announce(MinecraftServer server, PhoneOperators registry, PhoneOperator op,
            PhoneOperators.DayChange change) {
        if (change.capped()) {
            OperatorActions.notify(server, registry, op.founder(), Component.translatable(
                    OperatorActions.MESSAGE + "tariff_capped", op.name(), CoinMath.format(change.after())));
            LOGGER.info("Telephone : tarif de {} ramene au plafond ({} cuivres)", op.name(), change.after());
        }
        if (change.before() != change.after()) {
            Set<UUID> told = new HashSet<>();
            for (SimCard card : registry.cardsOf(op.id())) {
                if (card.holder() != null && card.state() != SimCard.State.DEACTIVATED && told.add(card.holder())) {
                    OperatorActions.notify(server, registry, card.holder(), Component.translatable(
                            OperatorActions.MESSAGE + "tariff_changed", op.name(), CoinMath.format(change.after())));
                }
            }
        }
    }

    /** À la connexion : les avis du téléphone gardés pendant l'absence (demandes de carte, réponses, tarifs). */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            for (Component notice : PhoneOperators.get(player.server).takeNotices(player.getUUID())) {
                player.sendSystemMessage(notice);
            }
        }
    }
}
