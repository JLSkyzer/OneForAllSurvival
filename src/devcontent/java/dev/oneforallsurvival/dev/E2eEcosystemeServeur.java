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
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.shadow.ShadowBook;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreCatalog;
import dev.oneforallsurvival.phone.store.StoreService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les commandes de console du banc à deux clients pour le lot T5 ({@code e2etel duo …}, niveau 4, développement
 * seulement), rattachées à l'arbre d'{@link E2eTelephoneServeur} :
 *
 * <ul>
 *   <li>{@code pieces <nom>} : les pièces que porte le joueur ; {@code pieces <nom> <cuivres>} les lui donne d'abord
 *       (comptées à la source {@link MoneySource#STAFF}, comme {@code /eco give}) ;
 *   <li>{@code store <appli> <prix>} : l'équipe publie l'appli ou change son prix ({@link StoreService#publish}) ;
 *   <li>{@code applis <nom>} : applis et achats du téléphone en main, catalogue, achats au registre, total du puits ;
 *   <li>{@code echo <nom>} : ce qu'Écho garde du joueur ; {@code echo <nom> retirer} : l'équipe retire sa dernière
 *       publication ({@link EchoService#remove}), sans qu'un identifiant passe par un client ;
 *   <li>{@code ombre <nom>} : ce qu'Ombre garde du téléphone en main ; {@code ombre <nom> pseudo <attendu>} et
 *       {@code ombre <nom> canal <nom du canal>} comparent sans rien répéter.
 * </ul>
 *
 * <p>L'horloge se décale par {@code e2etresor horloge <minutes>} (F2 du lot T5), aucune commande ajoutée. Les réponses
 * viennent de {@link RelevesBanc} : ni texte, ni pseudo, ni nom de canal, ni UUID.
 */
final class E2eEcosystemeServeur {

    private static final int CUIVRES_MAX = 1_000_000;

    private E2eEcosystemeServeur() {}

    /** Ajoute les sous-commandes du lot T5 au nœud {@code duo}. */
    static LiteralArgumentBuilder<CommandSourceStack> ajouter(LiteralArgumentBuilder<CommandSourceStack> duo) {
        return duo
                .then(Commands.literal("pieces").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> pieces(ctx, 0))
                        .then(Commands.argument("cuivres", IntegerArgumentType.integer(1, CUIVRES_MAX))
                                .executes(ctx -> pieces(ctx, IntegerArgumentType.getInteger(ctx, "cuivres"))))))
                .then(Commands.literal("store").then(Commands.argument("appli", StringArgumentType.word())
                        .then(Commands.argument("prix", IntegerArgumentType.integer(1, CUIVRES_MAX))
                                .executes(E2eEcosystemeServeur::store))))
                .then(Commands.literal("applis").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eEcosystemeServeur::applis)))
                .then(Commands.literal("echo").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eEcosystemeServeur::echo)
                        .then(Commands.literal("retirer").executes(E2eEcosystemeServeur::echoRetirer))))
                .then(Commands.literal("ombre").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> surLeTelephone(ctx, (joueur, phone) -> RelevesBanc.ombre(book(ctx), phone,
                                joueur.getUUID(), EconomyClock.now(), PhoneConfig.shadowKeepHours())))
                        .then(Commands.literal("pseudo").then(Commands.argument("attendu", StringArgumentType.string())
                                .executes(ctx -> surLeTelephone(ctx, (joueur, phone) -> RelevesBanc.pseudo(book(ctx),
                                        phone, StringArgumentType.getString(ctx, "attendu"))))))
                        .then(Commands.literal("canal").then(Commands.argument("canal", StringArgumentType.string())
                                .executes(ctx -> surLeTelephone(ctx, (joueur, phone) -> RelevesBanc.canal(book(ctx),
                                        phone, StringArgumentType.getString(ctx, "canal"), EconomyClock.now(),
                                        PhoneConfig.shadowKeepHours())))))));
    }

    private static ShadowBook book(CommandContext<CommandSourceStack> ctx) {
        return ShadowBook.get(ctx.getSource().getServer());
    }

    private static Optional<ServerPlayer> cible(CommandContext<CommandSourceStack> ctx) {
        return E2eTelephoneServeur.joueur(ctx.getSource().getServer(), E2eTelephoneServeur.nom(ctx));
    }

    /** Une réponse calculée sur le joueur nommé et le téléphone qu'il a en main ; {@code ABSENT} sinon. */
    private static int surLeTelephone(CommandContext<CommandSourceStack> ctx,
            BiFunction<ServerPlayer, UUID, String> reponse) {
        Optional<ServerPlayer> joueur = cible(ctx);
        Optional<UUID> phone = joueur.flatMap(p -> PhoneItem.phoneId(p.getMainHandItem()));
        if (phone.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        return E2eTelephoneServeur.dire(ctx, reponse.apply(joueur.get(), phone.get()));
    }

    private static int pieces(CommandContext<CommandSourceStack> ctx, int cuivres) {
        Optional<ServerPlayer> joueur = cible(ctx);
        if (joueur.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        ServerPlayer p = joueur.get();
        if (cuivres > 0) {
            PlayerCoins.giveOrDrop(p, CoinMath.decompose(cuivres));
            EconomyLedger.get(p.server).created(MoneySource.STAFF, cuivres, null,
                    p.getGameProfile().getName() + " : banc d'essai");
        }
        return E2eTelephoneServeur.dire(ctx, "DUO_PIECES pieces=" + CoinMath.valueOf(PlayerCoins.held(p)));
    }

    private static int store(CommandContext<CommandSourceStack> ctx) {
        Optional<StoreApp> appli = StoreApp.fromId(StringArgumentType.getString(ctx, "appli"));
        if (appli.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "REFUS appli inconnue");
        }
        var issue = StoreService.publish(ctx.getSource().getServer(), appli.get(),
                IntegerArgumentType.getInteger(ctx, "prix"), EchoService.CONSOLE);
        return E2eTelephoneServeur.dire(ctx, "DUO_STORE appli=" + appli.get().id() + " issue=" + issue);
    }

    private static int applis(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        EconomyLedger registre = EconomyLedger.get(serveur);
        List<EconomyLedger.Entry> lignes = new ArrayList<>();
        for (int page = 0; page < registre.pageCount(); page++) {
            lignes.addAll(registre.entries(page));
        }
        return surLeTelephone(ctx, (joueur, phone) -> RelevesBanc.applis(PhoneApps.get(serveur),
                StoreCatalog.get(serveur), phone, joueur.getUUID(), lignes)
                + " puits=" + registre.totalDestroyed(MoneySink.APP_STORE));
    }

    private static int echo(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> joueur = cible(ctx);
        if (joueur.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        return E2eTelephoneServeur.dire(ctx, RelevesBanc.echo(EchoBook.get(ctx.getSource().getServer()),
                joueur.get().getUUID(), EconomyClock.now()));
    }

    private static int echoRetirer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> joueur = cible(ctx);
        if (joueur.isEmpty()) {
            return E2eTelephoneServeur.dire(ctx, "ABSENT");
        }
        boolean retiree = RelevesBanc.derniere(EchoBook.get(serveur), joueur.get().getUUID())
                .map(id -> EchoService.remove(serveur, id, EchoService.CONSOLE)).orElse(false);
        return E2eTelephoneServeur.dire(ctx, "DUO_ECHO_RETRAIT retiree=" + retiree);
    }
}
