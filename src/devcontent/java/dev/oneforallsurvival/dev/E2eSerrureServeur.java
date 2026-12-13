package dev.oneforallsurvival.dev;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.police.lock.LockStore;
import dev.oneforallsurvival.police.lock.LockpickService;
import dev.oneforallsurvival.police.poster.WantedPosterBlockEntity;
import dev.oneforallsurvival.police.tape.TapeStore;
import dev.oneforallsurvival.police.warrant.Warrants;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /e2eserrure} : ce que les bancs du lot P3 préparent et relisent au serveur (serrures, effractions, bandes,
 * affiches, mandats). Contenu de développement, jamais dans le jar.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class E2eSerrureServeur {

    private E2eSerrureServeur() {}

    @SubscribeEvent
    public static void onCommandes(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("e2eserrure").requires(s -> s.hasPermission(4))
                // Tous les tirages du crochet valent cette valeur ; « hasard » le rend au jeu.
                .then(Commands.literal("tirages").then(Commands.argument("valeur", DoubleArgumentType.doubleArg(0, 100))
                        .executes(ctx -> {
                            double v = DoubleArgumentType.getDouble(ctx, "valeur");
                            LockpickService.useRolls(() -> v);
                            return dire(ctx, "SERRURE_TIRAGES valeur=" + v);
                        })))
                .then(Commands.literal("hasard").executes(ctx -> {
                    LockpickService.useRolls(null);
                    return dire(ctx, "SERRURE_TIRAGES valeur=hasard");
                }))
                .then(Commands.literal("serrure").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eSerrureServeur::serrure)))
                .then(Commands.literal("coffrefort").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("nom", StringArgumentType.word()).executes(E2eSerrureServeur::coffre))))
                .then(Commands.literal("etal").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("nom", StringArgumentType.word()).executes(E2eSerrureServeur::etal))))
                .then(Commands.literal("poches").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer p = joueur(ctx);
                            return dire(ctx, "SERRURE_POCHES total=" + CoinMath.valueOf(PlayerCoins.held(p))
                                    + " pommes=" + p.getInventory().countItem(Items.APPLE));
                        })))
                .then(Commands.literal("bandes").executes(ctx -> {
                    var bandes = TapeStore.get(ctx.getSource().getLevel()).all();
                    // Le ruban s'attache là où le regard touche : le banc vise ses points réels (milieu, et près d'un bout).
                    String points = "";
                    for (TapeStore.Tape t : bandes) {
                        for (int axe = 0; axe < 3; axe++) {
                            points = points + " m" + "xyz".charAt(axe) + "=" + (t.a()[axe] + t.b()[axe]) / 2
                                    + " b" + "xyz".charAt(axe) + "=" + (t.a()[axe] * 0.92 + t.b()[axe] * 0.08);
                        }
                        break;
                    }
                    return dire(ctx, "SERRURE_BANDES nombre=" + bandes.size() + points + " coupees="
                            + bandes.stream().filter(TapeStore.Tape::cut).count() + " passages="
                            + bandes.stream().flatMap(t -> t.passages().stream())
                                    .map(p -> p.name() + (p.cut() ? ":coupe" : ":franchi"))
                                    .collect(Collectors.joining(",", "[", "]")));
                }))
                .then(Commands.literal("affiche").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eSerrureServeur::affiche)))
                // Fin d'un banc : toutes les bandes de la dimension et tous les mandats en cours s'en vont.
                .then(Commands.literal("ranger").executes(ctx -> {
                    TapeStore bandes = TapeStore.get(ctx.getSource().getLevel());
                    bandes.all().forEach(t -> bandes.remove(t.id()));
                    var serveur = ctx.getSource().getServer();
                    Warrants.active(serveur).forEach(w -> Warrants.revoke(ctx.getSource(), w.id(), ""));
                    return dire(ctx, "SERRURE_RANGE ok=true");
                }))
                .then(Commands.literal("mandats").executes(ctx -> dire(ctx, "SERRURE_MANDATS nombre="
                        + Warrants.active(ctx.getSource().getServer()).size()))));
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList()
                .getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    private static int serrure(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        LockStore store = LockStore.get(ctx.getSource().getLevel());
        LockStore.Lock lock = store.at(pos).orElse(null);
        return dire(ctx, String.format(Locale.ROOT, "SERRURE_ETAT posee=%s forcee=%s force=%s manque=%d",
                lock != null, lock != null && lock.forced(), store.isBreached(pos), store.missing(pos)));
    }

    /** Le coffre-fort posé là devient celui de ce joueur, avec 90 cuivres. */
    private static int coffre(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ServerPlayer p = joueur(ctx);
        ((SafeBlockEntity) level.getBlockEntity(pos)).setOwner(p.getUUID());
        SafeAccounts.get(level.getServer()).deposit(p.getUUID(), Coin.COPPER, 90);
        return dire(ctx, "SERRURE_COFFRE solde=" + SafeAccounts.get(level.getServer()).total(p.getUUID()));
    }

    /** L'étal posé là devient celui de ce joueur, avec trois pommes et 12 cuivres en caisse. */
    private static int etal(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ServerPlayer p = joueur(ctx);
        MarketStallBlockEntity etal = (MarketStallBlockEntity) level.getBlockEntity(pos);
        etal.setOwner(p.getUUID(), p.getGameProfile().getName());
        etal.stock().insertItem(0, new ItemStack(Items.APPLE, 3), false);
        etal.addCash(Coin.COPPER, 12);
        return dire(ctx, "SERRURE_ETAL caisse=" + etal.cashValue());
    }

    private static int affiche(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        var be = ctx.getSource().getLevel().getBlockEntity(pos);
        var montre = be instanceof WantedPosterBlockEntity a ? a.shown() : null;
        return dire(ctx, montre == null ? "SERRURE_AFFICHE ecrite=false"
                : "SERRURE_AFFICHE ecrite=true close=" + montre.closed() + " numero=" + montre.number());
    }
}
