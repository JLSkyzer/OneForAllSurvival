package dev.oneforallsurvival.dev;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.farm.cellar.CellarBlockEntity;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.CellarState;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlock;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

/**
 * Le côté serveur de l'étape « cave » du lot C de l'agriculteur (bout en bout et deux clients ; développement seulement),
 * commandes de console (niveau 4) :
 *
 * <ul>
 *   <li>{@code e2ecave etat <x> <y> <z> <nom>} : à {@code x y z} le tonneau, à {@code x+4 y z} la presse, à
 *       {@code x+2 y z} la meule ; états, produits en sortie, âge et découpe de la meule, ce que porte le joueur ;
 *   <li>{@code e2ecave avancer <x> <y> <z> <ticks>} : le temps du monde écoulé en plus pour le bloc visé (tonneau, presse
 *       ou meule), réglé aussitôt ;
 *   <li>{@code e2ecave ranger <x> <y> <z>} : les trois blocs et les objets au sol retirés.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eCaveServeur {

    private E2eCaveServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2ecave").requires(s -> s.hasPermission(4))
                .then(Commands.literal("etat").then(lieu(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eCaveServeur::etat))))
                .then(Commands.literal("avancer").then(lieu(Commands.argument("ticks", IntegerArgumentType.integer(0))
                        .executes(E2eCaveServeur::avancer))))
                .then(Commands.literal("ranger").then(lieu(null, E2eCaveServeur::ranger))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> lieu(ArgumentBuilder<CommandSourceStack, ?> suite) {
        return lieu(suite, null);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> lieu(ArgumentBuilder<CommandSourceStack, ?> suite,
            Command<CommandSourceStack> fin) {
        var z = Commands.argument("z", IntegerArgumentType.integer());
        if (suite != null) {
            z.then(suite);
        }
        if (fin != null) {
            z.executes(fin);
        }
        return Commands.argument("x", IntegerArgumentType.integer())
                .then(Commands.argument("y", IntegerArgumentType.integer()).then(z));
    }

    private static BlockPos pos(CommandContext<CommandSourceStack> ctx) {
        return new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                IntegerArgumentType.getInteger(ctx, "z"));
    }

    private static int compte(IItemHandler h, Item item) {
        int total = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            if (h.getStackInSlot(i).is(item)) {
                total += h.getStackInSlot(i).getCount();
            }
        }
        return total;
    }

    private static String poste(MinecraftServer srv, BlockPos p, String nom) {
        BlockEntity be = srv.overworld().getBlockEntity(p);
        if (!(be instanceof CellarBlockEntity c)) {
            return nom + "=absent " + nom + "_etat=-1";
        }
        CellarState etat = c.state();
        long reste = c.workUntil() < 0 ? 0 : Math.max(0, c.workUntil() - srv.overworld().getGameTime());
        return nom + "=ok " + nom + "_etat=" + etat.ordinal() + " " + nom + "_reste=" + reste + " " + nom + "_vin="
                + compte(c.inventory(), CellarRegistry.BERRY_WINE.get()) + " " + nom + "_vinaigre="
                + compte(c.inventory(), CellarRegistry.VINEGAR.get()) + " " + nom + "_caille="
                + compte(c.inventory(), CellarRegistry.CURD.get()) + " " + nom + "_meules="
                + compte(c.inventory(), CellarRegistry.CHEESE_WHEEL_ITEM.get()) + " " + nom + "_entrees="
                + (compte(c.inventory(), net.minecraft.world.item.Items.SWEET_BERRIES)
                        + compte(c.inventory(), net.minecraft.world.item.Items.WATER_BUCKET)
                        + compte(c.inventory(), net.minecraft.world.item.Items.MILK_BUCKET));
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        BlockPos tonneau = pos(ctx);
        StringBuilder sb = new StringBuilder("ETAT ");
        sb.append(poste(srv, tonneau, "tonneau")).append(' ').append(poste(srv, tonneau.east(4), "presse")).append(' ');
        BlockPos meule = tonneau.east(2);
        if (srv.overworld().getBlockEntity(meule) instanceof CheeseWheelBlockEntity w) {
            w.settle();
            sb.append("meule=ok meule_age=").append(w.age()).append(" meule_stade=").append(w.stage().ordinal())
                    .append(" meule_coupe=").append(srv.overworld().getBlockState(meule).getValue(CheeseWheelBlock.CUT));
        } else {
            sb.append("meule=absent meule_age=-1 meule_stade=-1 meule_coupe=-1");
        }
        ServerPlayer p = srv.getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
        int vin = 0;
        int vinaigre = 0;
        int caille = 0;
        int meules = 0;
        int jeune = 0;
        int affine = 0;
        int vieux = 0;
        if (p != null) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(CellarRegistry.BERRY_WINE.get())) {
                    vin += s.getCount();
                } else if (s.is(CellarRegistry.VINEGAR.get())) {
                    vinaigre += s.getCount();
                } else if (s.is(CellarRegistry.CURD.get())) {
                    caille += s.getCount();
                } else if (s.is(CellarRegistry.CHEESE_WHEEL_ITEM.get())) {
                    meules += s.getCount();
                } else if (s.is(CellarRegistry.YOUNG_CHEESE.get())) {
                    jeune += s.getCount();
                } else if (s.is(CellarRegistry.AGED_CHEESE.get())) {
                    affine += s.getCount();
                } else if (s.is(CellarRegistry.OLD_CHEESE.get())) {
                    vieux += s.getCount();
                }
            }
        }
        sb.append(" sac_vin=").append(vin).append(" sac_vinaigre=").append(vinaigre).append(" sac_caille=").append(caille)
                .append(" sac_meules=").append(meules).append(" sac_jeune=").append(jeune).append(" sac_affine=")
                .append(affine).append(" sac_vieux=").append(vieux);
        return dire(ctx, sb.toString());
    }

    private static int avancer(CommandContext<CommandSourceStack> ctx) {
        BlockEntity be = ctx.getSource().getServer().overworld().getBlockEntity(pos(ctx));
        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
        if (be instanceof CellarBlockEntity c) {
            c.rewind(ticks);
            c.settle();
        } else if (be instanceof CheeseWheelBlockEntity w) {
            w.rewind(ticks);
            w.settle();
        } else {
            return dire(ctx, "AVANCE rien");
        }
        return dire(ctx, "AVANCE ok");
    }

    private static int ranger(CommandContext<CommandSourceStack> ctx) {
        var niveau = ctx.getSource().getServer().overworld();
        BlockPos tonneau = pos(ctx);
        for (BlockPos p : new BlockPos[] {tonneau, tonneau.east(2), tonneau.east(4)}) {
            niveau.removeBlockEntity(p);
            niveau.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        niveau.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(tonneau).inflate(8)).forEach(e -> e.discard());
        return dire(ctx, "RANGE ok");
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
