package dev.oneforallsurvival.dev;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneySink;
import dev.oneforallsurvival.economy.MoneySource;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.phone.net.PhoneBilling;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimCardItem;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Les commandes de console du banc {@code duo-abonnement} (lot T6, tâche 7), rattachées au nœud {@code e2etel duo}
 * (niveau 4, développement seulement) :
 *
 * <ul>
 *   <li>{@code abonnement <nom>} : l'abonnement de ce joueur chez Mairie lu dans les registres, sans rien changer
 *       ({@link RelevesBanc#abonnement}) : factures par jour, payées et dues, taxes figées, caisse, trésor, pièces,
 *       cartes portées ;
 *   <li>{@code abonnement <nom> donner <cuivres>} : les pièces lui sont données, comptées à la source
 *       {@link MoneySource#STAFF} ;
 *   <li>{@code abonnement <nom> vider} : tout ce qu'il porte lui est retiré, compté à la cause {@link MoneySink#STAFF} ;
 *   <li>{@code abonnement <nom> sim} : une SIM sans nom de Mairie (prépayée) dans son inventaire.
 * </ul>
 *
 * <p>Minuit se joue par {@code e2etresor horloge frontiere <secondes>} (F4 du lot T6), aucune commande ajoutée ; la
 * taxe par {@code /operator tax}. Aucun nom, UUID ni numéro dans les réponses ({@link RelevesBanc}).
 */
final class E2eAbonnementServeur {

    private static final String OPERATEUR = E2eTelephone.MAIRIE;
    private static final int CUIVRES_MAX = 1_000_000;

    private E2eAbonnementServeur() {}

    /** Ajoute {@code abonnement} au nœud {@code duo}. */
    static LiteralArgumentBuilder<CommandSourceStack> ajouter(LiteralArgumentBuilder<CommandSourceStack> duo) {
        return duo.then(Commands.literal("abonnement").then(E2eTelephoneServeur.mot("nom")
                .executes(E2eAbonnementServeur::releve)
                .then(Commands.literal("donner").then(Commands.argument("cuivres", IntegerArgumentType.integer(1, CUIVRES_MAX))
                        .executes(E2eAbonnementServeur::donner)))
                .then(Commands.literal("vider").executes(E2eAbonnementServeur::vider))
                .then(Commands.literal("sim").executes(E2eAbonnementServeur::sim))
                .then(Commands.literal("suspendre").executes(ctx -> etat(ctx, SimCard.State.ACTIVE, SimCard.State.SUSPENDED)))
                .then(Commands.literal("reactiver").executes(ctx -> etat(ctx, SimCard.State.SUSPENDED, SimCard.State.ACTIVE)))))
                .then(Commands.literal("abonnements").then(Commands.argument("noms", StringArgumentType.string())
                        .executes(E2eAbonnementServeur::tout)));
    }

    /** Les factures d'abonnement de tous les opérateurs (celles de leur fondateur, sans doublon). */
    static List<InvoiceRegistry.Invoice> factures(MinecraftServer serveur) {
        InvoiceRegistry registre = InvoiceRegistry.get(serveur);
        Set<UUID> fondateurs = new HashSet<>();
        List<InvoiceRegistry.Invoice> out = new java.util.ArrayList<>();
        for (PhoneOperator op : PhoneOperators.get(serveur).all()) {
            if (fondateurs.add(op.founder())) {
                registre.issuedBy(op.founder()).stream().filter(f -> PhoneBilling.ref(f).isPresent()).forEach(out::add);
            }
        }
        return out;
    }

    /**
     * Tous les abonnements de Mairie ({@link RelevesBanc#abonnements}), les débiteurs étiquetés par les noms donnés
     * (séparés par des virgules ; leur UUID découle du nom, comme celui des joueurs simulés).
     */
    private static int tout(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<PhoneOperator> op = PhoneOperators.get(serveur).byName(OPERATEUR);
        if (op.isEmpty()) {
            // Sans Mairie (étape du téléphone absente), le journal dit tout de même ce que les abonnements ont encaissé.
            return E2eTelephoneServeur.dire(ctx, "DUO_ABONNEMENTS operateur=false payeTotal="
                    + EconomyLedger.get(serveur).phonePaidTotal());
        }
        java.util.Map<UUID, String> etiquettes = new java.util.HashMap<>();
        for (String nom : StringArgumentType.getString(ctx, "noms").split(",")) {
            if (!nom.isBlank()) {
                etiquettes.put(E2eTresorServeur.uuidDe(nom.trim()), nom.trim());
            }
        }
        InvoiceRegistry factures = InvoiceRegistry.get(serveur);
        Set<UUID> sansNom = new HashSet<>();
        for (SimCard c : PhoneOperators.get(serveur).cardsOf(op.get().id())) {
            if (c.holder() == null) {
                sansNom.add(c.simId());
            }
        }
        var jour = factures.lastDebitDay();
        return E2eTelephoneServeur.dire(ctx, RelevesBanc.abonnements(factures(serveur), etiquettes, op.get().founder(),
                sansNom, factures::refusals, jour == null ? -1L : jour.toEpochDay(), op.get().tariff(),
                CoinMath.valueOf(op.get().till()), TreasuryAccount.get(serveur).total(),
                SafeAccounts.get(serveur).totalMass(), EconomyLedger.get(serveur).phonePaidTotal()));
    }

    /** Les cartes nominatives de Mairie de ce joueur (son nom, en ligne ou non) passent de {@code de} à {@code vers}. */
    private static int etat(CommandContext<CommandSourceStack> ctx, SimCard.State de, SimCard.State vers) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<PhoneOperator> op = PhoneOperators.get(serveur).byName(OPERATEUR);
        if (op.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT operateur=false");
        }
        UUID abonne = E2eTresorServeur.uuidDe(E2eTelephoneServeur.nom(ctx));
        PhoneOperators registre = PhoneOperators.get(serveur);
        int changees = 0;
        for (SimCard c : registre.cardsOf(op.get().id())) {
            if (abonne.equals(c.holder()) && c.state() == de && registre.setState(c.simId(), vers)) {
                changees++;
            }
        }
        return E2eTelephoneServeur.dire(ctx, "DUO_ABONNEMENT_ETAT changees=" + changees + " vers=" + vers);
    }

    private static Optional<ServerPlayer> joueur(CommandContext<CommandSourceStack> ctx) {
        return E2eTelephoneServeur.joueur(ctx.getSource().getServer(), E2eTelephoneServeur.nom(ctx));
    }

    private static int releve(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> joueur = joueur(ctx);
        Optional<PhoneOperator> op = PhoneOperators.get(serveur).byName(OPERATEUR);
        if (joueur.isEmpty() || op.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT joueur=" + joueur.isPresent() + " operateur=" + op.isPresent());
        }
        PhoneOperators registre = PhoneOperators.get(serveur);
        InvoiceRegistry factures = InvoiceRegistry.get(serveur);
        Set<UUID> sansNom = new HashSet<>();
        List<SimCard.State> cartes = new java.util.ArrayList<>();
        for (SimCard c : registre.cardsOf(op.get().id())) {
            if (c.holder() == null) {
                sansNom.add(c.simId());
            } else if (c.holder().equals(joueur.get().getUUID())) {
                cartes.add(c.state());
            }
        }
        int portees = 0;
        for (ItemStack pile : joueur.get().getInventory().items) {
            portees += pile.getItem() instanceof SimCardItem ? 1 : 0;
        }
        var jour = factures.lastDebitDay();
        return E2eTelephoneServeur.dire(ctx, RelevesBanc.abonnement(factures.issuedBy(op.get().founder()),
                joueur.get().getUUID(), op.get().founder(), sansNom, jour == null ? -1L : jour.toEpochDay(),
                op.get().tariff(), registre.taxPercent(), registre.nextTaxPercent().orElse(-1),
                CoinMath.valueOf(op.get().till()), TreasuryAccount.get(serveur).total(),
                CoinMath.valueOf(PlayerCoins.held(joueur.get())), portees, cartes));
    }

    private static int donner(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> joueur = joueur(ctx);
        if (joueur.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        int cuivres = IntegerArgumentType.getInteger(ctx, "cuivres");
        PlayerCoins.giveOrDrop(joueur.get(), CoinMath.decompose(cuivres));
        EconomyLedger.get(joueur.get().server).created(MoneySource.STAFF, cuivres, null,
                joueur.get().getGameProfile().getName() + " : banc de l'abonnement");
        return E2eTelephoneServeur.dire(ctx, "DUO_ABONNEMENT_DONNE pieces=" + CoinMath.valueOf(PlayerCoins.held(joueur.get())));
    }

    private static int vider(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> joueur = joueur(ctx);
        if (joueur.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        ServerPlayer p = joueur.get();
        long porte = CoinMath.valueOf(PlayerCoins.held(p));
        boolean retire = porte == 0L || PlayerCoins.take(p, porte);
        if (retire && porte > 0L) {
            EconomyLedger.get(p.server).destroyed(MoneySink.STAFF, porte, null,
                    p.getGameProfile().getName() + " : banc de l'abonnement");
        }
        return E2eTelephoneServeur.dire(ctx, "DUO_ABONNEMENT_VIDE retire=" + retire + " pieces="
                + CoinMath.valueOf(PlayerCoins.held(p)));
    }

    private static int sim(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> joueur = joueur(ctx);
        Optional<PhoneOperator> op = PhoneOperators.get(serveur).byName(OPERATEUR);
        if (joueur.isEmpty() || op.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT joueur=" + joueur.isPresent() + " operateur=" + op.isPresent());
        }
        SimCard carte = PhoneOperators.get(serveur).issue(op.get().id(), null, "", joueur.get().getRandom(),
                EconomyClock.now());
        boolean mise = joueur.get().getInventory().add(SimCardItem.create(carte, op.get().name()));
        joueur.get().containerMenu.broadcastChanges();
        return E2eTelephoneServeur.dire(ctx, "DUO_ABONNEMENT_SIM mise=" + mise);
    }
}
