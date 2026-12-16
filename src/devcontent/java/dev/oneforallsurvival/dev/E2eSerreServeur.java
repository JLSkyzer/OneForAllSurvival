package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseConfig;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerBlockEntity;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry;
import dev.oneforallsurvival.food.FoodRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'étape de la serre (lot D de l'agriculteur ; développement seulement), commandes de console
 * (niveau 4). {@code <x> <y> <z>} est le coin bas de la serre (le contrôleur est en +1, +1, +1) :
 *
 * <ul>
 *   <li>{@code e2eserre bati <x> <y> <z>} : un abri de verre de 7 x 5 x 7 (sol de pierre, terre labourée et blé sous le
 *       toit, un couloir de pierre pour le joueur, un bloc de lumière), le contrôleur dans le coin ;
 *   <li>{@code e2eserre courant <x> <y> <z> on|off} : le contrôleur plein ou vidé ;
 *   <li>{@code e2eserre vitre <x> <y> <z> casse|pose} : la vitre du mur ouest ({@code +0, +2, +3}) ;
 *   <li>{@code e2eserre eau <x> <y> <z> <mB>} : de l'eau potable dans le réservoir ;
 *   <li>{@code e2eserre reglage <multiplicateur>} : multiplicateur de croissance des essais ({@code 0} : le réglage d'origine) ;
 *   <li>{@code e2eserre etat <x> <y> <z>} : état, relevé du volume, cultures, terres, croissances en plus, eau, énergie ;
 *   <li>{@code e2eserre ranger <x> <y> <z>} : l'abri retiré et le réglage rendu.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eSerreServeur {

    private E2eSerreServeur() {}

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> xyz(
            com.mojang.brigadier.Command<CommandSourceStack> action) {
        return Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("y", IntegerArgumentType.integer())
                .then(Commands.argument("z", IntegerArgumentType.integer()).executes(action)));
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2eserre").requires(s -> s.hasPermission(4))
                .then(Commands.literal("bati").then(xyz(E2eSerreServeur::bati)))
                .then(Commands.literal("etat").then(xyz(E2eSerreServeur::etat)))
                .then(Commands.literal("ranger").then(xyz(E2eSerreServeur::ranger)))
                .then(Commands.literal("courant").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("m", StringArgumentType.word())
                                                .executes(E2eSerreServeur::courant))))))
                .then(Commands.literal("vitre").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("m", StringArgumentType.word())
                                                .executes(E2eSerreServeur::vitre))))))
                .then(Commands.literal("eau").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("mb", IntegerArgumentType.integer(0, 4000))
                                                .executes(E2eSerreServeur::eau))))))
                .then(Commands.literal("reglage").then(Commands.argument("mult", DoubleArgumentType.doubleArg(0, 100))
                        .executes(E2eSerreServeur::reglage))));
    }

    private static BlockPos coin(CommandContext<CommandSourceStack> ctx) {
        return new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                IntegerArgumentType.getInteger(ctx, "z"));
    }

    private static GreenhouseControllerBlockEntity controleur(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        return monde.getBlockEntity(coin(ctx).offset(1, 1, 1)) instanceof GreenhouseControllerBlockEntity be ? be : null;
    }

    private static int bati(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        BlockState verre = Blocks.GLASS.defaultBlockState();
        for (int x = 0; x <= 6; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 6; z++) {
                    boolean bord = x == 0 || x == 6 || z == 0 || z == 6 || y == 0 || y == 4;
                    BlockState s = !bord ? Blocks.AIR.defaultBlockState()
                            : y == 0 ? Blocks.STONE.defaultBlockState() : verre;
                    monde.setBlock(c.offset(x, y, z), s, Block.UPDATE_ALL);
                }
            }
        }
        CropBlock ble = (CropBlock) Blocks.WHEAT;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                if (z == 2) {
                    continue; // le couloir du joueur : de la pierre
                }
                // Une terre labourée n'est pas un bloc plein : le volume la contient, il lui faut un sol plein dessous.
                monde.setBlock(c.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                monde.setBlock(c.offset(x, 0, z), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!(x == 1 && z == 1)) {
                    // Sans mise à jour des formes voisines : le blé posé avant que la lumière soit calculée ne s'arrache pas.
                    monde.setBlock(c.offset(x, 1, z), ble.getStateForAge(0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        monde.setBlock(c.offset(3, 3, 3), Blocks.LIGHT.defaultBlockState(), Block.UPDATE_ALL);
        monde.setBlock(c.offset(1, 1, 1), GreenhouseRegistry.CONTROLLER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        return dire(ctx, "BATI pose=1");
    }

    private static int courant(CommandContext<CommandSourceStack> ctx) {
        GreenhouseControllerBlockEntity be = controleur(ctx);
        if (be == null) {
            return dire(ctx, "COURANT controleur=absent");
        }
        if (StringArgumentType.getString(ctx, "m").equals("off")) {
            be.drainEnergy(Integer.MAX_VALUE);
        } else {
            for (int i = 0; i < 60; i++) {
                be.energy().receiveEnergy(GreenhouseControllerBlockEntity.MAX_RECEIVE, false);
            }
        }
        return dire(ctx, "COURANT energie=" + be.energy().getEnergyStored());
    }

    private static int vitre(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        boolean casse = StringArgumentType.getString(ctx, "m").equals("casse");
        monde.setBlock(coin(ctx).offset(0, 2, 3), (casse ? Blocks.AIR : Blocks.GLASS).defaultBlockState(), Block.UPDATE_ALL);
        return dire(ctx, "VITRE casse=" + casse);
    }

    private static int eau(CommandContext<CommandSourceStack> ctx) {
        GreenhouseControllerBlockEntity be = controleur(ctx);
        if (be == null) {
            return dire(ctx, "EAU controleur=absent");
        }
        be.tank().drain(10000, IFluidHandler.FluidAction.EXECUTE);
        int mb = be.pipes().fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), IntegerArgumentType.getInteger(ctx, "mb")),
                IFluidHandler.FluidAction.EXECUTE);
        return dire(ctx, "EAU verse=" + mb);
    }

    private static int reglage(CommandContext<CommandSourceStack> ctx) {
        double m = DoubleArgumentType.getDouble(ctx, "mult");
        GreenhouseConfig.setForTest(m == 0 ? null : m, null);
        return dire(ctx, "REGLAGE multiplicateur=" + GreenhouseConfig.multiplier());
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        GreenhouseControllerBlockEntity be = controleur(ctx);
        if (be == null) {
            return dire(ctx, "ETAT controleur=absent");
        }
        BlockPos c = coin(ctx);
        int terres = 0;
        int cultures = 0;
        int humide = 0;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                BlockState sol = srv.overworld().getBlockState(c.offset(x, 0, z));
                if (sol.getBlock() instanceof net.minecraft.world.level.block.FarmBlock) {
                    terres++;
                    if (sol.getValue(net.minecraft.world.level.block.FarmBlock.MOISTURE) >= 6) {
                        humide++;
                    }
                }
                if (srv.overworld().getBlockState(c.offset(x, 1, z)).getBlock() instanceof CropBlock) {
                    cultures++;
                }
            }
        }
        BlockPos ouv = be.result().at();
        String ou = ouv == null ? "aucune" : (ouv.getX() - c.getX()) + "," + (ouv.getY() - c.getY()) + ","
                + (ouv.getZ() - c.getZ());
        return dire(ctx, "ETAT etat=" + be.state() + " releve=" + be.result().status() + " ouverture=" + ou + " cultures="
                + cultures + " terres=" + terres + " humides=" + humide + " suivies=" + be.cropCount() + " extras="
                + be.extraGrowths() + " eau=" + be.tank().getFluidAmount() + " energie="
                + be.energy().getEnergyStored());
    }

    private static int ranger(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        for (int x = 0; x <= 6; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 6; z++) {
                    monde.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                BlockPos sol = c.offset(x, -1, z);
                if (monde.getBlockState(sol).is(Blocks.STONE)) {
                    monde.setBlock(sol, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        GreenhouseConfig.setForTest(null, null);
        return dire(ctx, "RANGE serre=retiree");
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
