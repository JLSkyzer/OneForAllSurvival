package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.farm.granary.GranaryBlockEntity;
import dev.oneforallsurvival.farm.granary.GranaryMarket;
import java.util.EnumMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur des essais de l'agriculteur (bout en bout et deux clients ; développement seulement), commandes de
 * console (niveau 4) :
 *
 * <ul>
 *   <li>{@code e2eagri champ <x> <y> <z>} : 3 x 3 de terre labourée en {@code y - 1} et de blé mûr en {@code y} ;
 *   <li>{@code e2eagri etat <x> <y> <z> <nom>} : blé du champ (mûr, repoussé), blé du joueur et au sol, grenier en
 *       {@code x y z} du second triplet, registre, offre de blé, dette, pièces en poche et au coffre-fort (une vente
 *       est payée au coffre-fort d'abord), métier ;
 *   <li>{@code e2eagri tresor <cuivres>} : le trésor mis à ce solde, l'ancien gardé ; {@code e2eagri rendre} le rend,
 *       {@code e2eagri ranger} le rend et retire les offres.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eAgriServeur {

    private static EnumMap<Coin, Long> tresorAvant;

    private E2eAgriServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2eagri").requires(s -> s.hasPermission(4))
                .then(Commands.literal("champ").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .executes(E2eAgriServeur::champ)))))
                .then(Commands.literal("etat").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("gx", IntegerArgumentType.integer())
                                                .then(Commands.argument("gz", IntegerArgumentType.integer())
                                                        .then(Commands.argument("nom", StringArgumentType.word())
                                                                .executes(E2eAgriServeur::etat))))))))
                .then(Commands.literal("tresor").then(Commands.argument("cuivres", IntegerArgumentType.integer(0))
                        .executes(E2eAgriServeur::tresor)))
                .then(Commands.literal("rendre").executes(E2eAgriServeur::rendre))
                .then(Commands.literal("ranger").executes(E2eAgriServeur::ranger)));
    }

    private static int champ(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        BlockPos centre = new BlockPos(IntegerArgumentType.getInteger(ctx, "x"),
                IntegerArgumentType.getInteger(ctx, "y"), IntegerArgumentType.getInteger(ctx, "z"));
        CropBlock ble = (CropBlock) Blocks.WHEAT;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                srv.overworld().setBlock(centre.offset(dx, -1, dz), Blocks.FARMLAND.defaultBlockState(), 3);
                srv.overworld().setBlock(centre.offset(dx, 0, dz), ble.getStateForAge(ble.getMaxAge()), 3);
            }
        }
        return dire(ctx, "CHAMP pose=9");
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        int y = IntegerArgumentType.getInteger(ctx, "y");
        BlockPos centre = new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), y,
                IntegerArgumentType.getInteger(ctx, "z"));
        BlockPos grenier = new BlockPos(IntegerArgumentType.getInteger(ctx, "gx"), y,
                IntegerArgumentType.getInteger(ctx, "gz"));
        ServerPlayer p = srv.getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
        int mur = 0;
        int jeune = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var bloc = srv.overworld().getBlockState(centre.offset(dx, 0, dz));
                if (bloc.getBlock() instanceof CropBlock c) {
                    if (c.isMaxAge(bloc)) {
                        mur++;
                    } else {
                        jeune++;
                    }
                }
            }
        }
        int ausol = srv.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(centre).inflate(4),
                e -> e.getItem().is(Items.WHEAT)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        int ble = 0;
        long pieces = 0;
        long coffre = p == null ? 0L : dev.oneforallsurvival.economy.SafeAccounts.get(srv).total(p.getUUID());
        int faucilles = 0;
        if (p != null) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(Items.WHEAT)) {
                    ble += s.getCount();
                }
                if (BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals("sickle")) {
                    faucilles += s.getCount();
                }
                for (Coin coin : Coin.values()) {
                    if (s.is(EconomyRegistry.coinItem(coin))) {
                        pieces += coin.value() * s.getCount();
                    }
                }
            }
        }
        int stocke = 0;
        int lignes = 0;
        if (srv.overworld().getBlockEntity(grenier) instanceof GranaryBlockEntity g) {
            stocke = g.totals().getOrDefault(Items.WHEAT, 0);
            lignes = g.ledger().size();
        }
        GranaryMarket marche = GranaryMarket.get(srv);
        int voulu = marche.offer("minecraft:wheat").map(GranaryMarket.Offer::remaining).orElse(-1);
        int dette = p == null ? 0 : marche.owed(p.getUUID(), "minecraft:wheat");
        return dire(ctx, "ETAT mur=" + mur + " jeune=" + jeune + " ausol=" + ausol + " ble=" + ble + " faucilles="
                + faucilles + " grenier=" + stocke + " lignes=" + lignes + " voulu=" + voulu + " dette=" + dette
                + " pieces=" + pieces + " coffre=" + coffre + " tresor=" + TreasuryAccount.get(srv).total());
    }

    private static int tresor(CommandContext<CommandSourceStack> ctx) {
        TreasuryAccount compte = TreasuryAccount.get(ctx.getSource().getServer());
        if (tresorAvant == null) {
            tresorAvant = compte.balance();
        }
        compte.balance().forEach(compte::remove);
        compte.add(Coin.COPPER, IntegerArgumentType.getInteger(ctx, "cuivres"));
        return dire(ctx, "TRESOR total=" + compte.total());
    }

    private static int rendre(CommandContext<CommandSourceStack> ctx) {
        TreasuryAccount compte = TreasuryAccount.get(ctx.getSource().getServer());
        if (tresorAvant != null) {
            compte.balance().forEach(compte::remove);
            tresorAvant.forEach(compte::add);
            tresorAvant = null;
        }
        return dire(ctx, "RENDU total=" + compte.total());
    }

    private static int ranger(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        rendre(ctx);
        TreasuryAccount compte = TreasuryAccount.get(srv);
        GranaryMarket marche = GranaryMarket.get(srv);
        for (String id : java.util.List.copyOf(marche.offers().keySet())) {
            marche.removeOffer(id);
        }
        return dire(ctx, "RANGE total=" + compte.total());
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
