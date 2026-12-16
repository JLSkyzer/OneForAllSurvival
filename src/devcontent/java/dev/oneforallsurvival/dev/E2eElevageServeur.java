package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.farm.FeederBlockEntity;
import dev.oneforallsurvival.farm.TroughBlock;
import dev.oneforallsurvival.farm.TroughBlockEntity;
import dev.oneforallsurvival.farm.care.AnimalCare;
import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.food.SmokerBlockEntity;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'étape « éleveur » du lot B de l'agriculteur (bout en bout et deux clients ; développement
 * seulement), commandes de console (niveau 4). Les animaux de l'essai portent l'étiquette {@code e2eelev}, sans
 * intelligence ({@code NoAI}), pour ne pas s'éloigner de leur enclos.
 *
 * <ul>
 *   <li>{@code e2eelev faim <ticks>} : les animaux de l'essai ont mangé il y a ce nombre de ticks vécus ;
 *   <li>{@code e2eelev etat <x> <y> <z> <nom>} : vivants, états (rassasiés, normaux, affamés), plus petite et plus
 *       grande faim, blé et graines de la mangeoire en {@code (x-2, y, z+2)}, eau et niveau de l'abreuvoir en
 *       {@code (x+2, y, z+2)}, rations fumées du joueur ;
 *   <li>{@code e2eelev accelerer <x> <y> <z> <n>} : le fumoir en {@code (x, y, z)} joue {@code n} ticks de travail ;
 *   <li>{@code e2eelev loin <x> <z> poser|decharger|recharger|etat} : une vache dans une zone éloignée, rendue
 *       déchargée puis rechargée, pour prouver que sa faim se fige ;
 *   <li>{@code e2eelev ranger <x> <z>} : retire les animaux de l'essai (zone éloignée comprise).
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eElevageServeur {

    private static final String ETIQUETTE = "e2eelev";
    private static final String ETIQUETTE_LOIN = "e2eelevloin";

    /** Vrai une fois la vache lointaine posée (le serveur redémarré à la relance repart à faux). */
    private static boolean vacheLointainePosee;

    private E2eElevageServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2eelev").requires(s -> s.hasPermission(4))
                .then(Commands.literal("faim").then(Commands.argument("ticks", LongArgumentType.longArg(0))
                        .executes(E2eElevageServeur::faim)))
                .then(Commands.literal("etat").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("nom", StringArgumentType.word())
                                                .executes(E2eElevageServeur::etat))))))
                .then(Commands.literal("accelerer").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 100_000))
                                                .executes(E2eElevageServeur::accelerer))))))
                .then(Commands.literal("loin").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .then(Commands.argument("action", StringArgumentType.word())
                                        .executes(E2eElevageServeur::loin)))))
                .then(Commands.literal("ranger").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(E2eElevageServeur::ranger)))));
    }

    private static List<Animal> animaux(ServerLevel level, String etiquette) {
        return level.getEntitiesOfClass(Animal.class, new AABB(-3.0E7, -64, -3.0E7, 3.0E7, 400, 3.0E7),
                a -> a.getTags().contains(etiquette));
    }

    private static int faim(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getServer().overworld();
        long ticks = LongArgumentType.getLong(ctx, "ticks");
        List<Animal> liste = animaux(level, ETIQUETTE);
        for (Animal a : liste) {
            AnimalCare.setSinceMeal(a, ticks);
            AnimalCare.refresh(level, a);
        }
        return dire(ctx, "FAIM animaux=" + liste.size() + " ticks=" + ticks);
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer srv = ctx.getSource().getServer();
        ServerLevel level = srv.overworld();
        int y = IntegerArgumentType.getInteger(ctx, "y");
        int x = IntegerArgumentType.getInteger(ctx, "x");
        int z = IntegerArgumentType.getInteger(ctx, "z");
        int sated = 0;
        int normal = 0;
        int hungry = 0;
        long min = Long.MAX_VALUE;
        long max = -1;
        List<Animal> liste = animaux(level, ETIQUETTE);
        for (Animal a : liste) {
            if (!a.isAlive()) {
                continue;
            }
            Hunger h = AnimalCare.hunger(a);
            if (h == Hunger.SATED) {
                sated++;
            } else if (h == Hunger.NORMAL) {
                normal++;
            } else {
                hungry++;
            }
            long s = AnimalCare.sinceMeal(a);
            min = Math.min(min, s);
            max = Math.max(max, s);
        }
        int ble = 0;
        int graines = 0;
        if (level.getBlockEntity(new BlockPos(x - 2, y, z + 2)) instanceof FeederBlockEntity m) {
            for (int i = 0; i < m.getContainerSize(); i++) {
                ItemStack s = m.getItem(i);
                if (s.is(Items.WHEAT)) {
                    ble += s.getCount();
                } else if (s.is(Items.WHEAT_SEEDS)) {
                    graines += s.getCount();
                }
            }
        }
        int eau = -1;
        int niveau = -1;
        BlockPos abreuvoir = new BlockPos(x + 2, y, z + 2);
        if (level.getBlockEntity(abreuvoir) instanceof TroughBlockEntity t) {
            eau = t.tank().getFluidAmount();
            niveau = level.getBlockState(abreuvoir).getValue(TroughBlock.FILL);
        }
        int fumees = 0;
        ServerPlayer p = srv.getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
        if (p != null) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(FoodRegistry.SALTED_SMOKED_MEAT.get()) || s.is(FoodRegistry.SMOKED_MEAT.get())) {
                    fumees += s.getCount();
                }
            }
        }
        return dire(ctx, "ETAT vivants=" + (sated + normal + hungry) + " sated=" + sated + " normal=" + normal + " hungry=" + hungry
                + " min=" + (min == Long.MAX_VALUE ? -1 : min) + " max=" + max + " ble=" + ble + " graines=" + graines
                + " eau=" + eau + " niveau=" + niveau + " fumees=" + fumees);
    }

    private static int accelerer(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getServer().overworld();
        BlockPos pos = new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                IntegerArgumentType.getInteger(ctx, "z"));
        int n = IntegerArgumentType.getInteger(ctx, "n");
        if (!(level.getBlockEntity(pos) instanceof SmokerBlockEntity be)) {
            return dire(ctx, "ACCELERE fumoir=absent");
        }
        for (int i = 0; i < n; i++) {
            be.tick();
        }
        return dire(ctx, "ACCELERE ticks=" + n + " progression=" + be.progress(0));
    }

    private static int loin(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getServer().overworld();
        int x = IntegerArgumentType.getInteger(ctx, "x");
        int z = IntegerArgumentType.getInteger(ctx, "z");
        String action = StringArgumentType.getString(ctx, "action");
        BlockPos pos = new BlockPos(x, 100, z);
        switch (action) {
            case "poser" -> {
                level.setChunkForced(x >> 4, z >> 4, true);
                if (!level.hasChunkAt(pos)) {
                    return dire(ctx, "LOIN chargee=0");
                }
                // Le relevé du client répète « poser » à chaque image : une vache posée dans un chunk tout juste forcé n'est
                // comptée qu'un instant plus tard, d'où le drapeau (passe intégrée du 16/12 : 24 vaches au lieu d'une).
                if (!vacheLointainePosee && animaux(level, ETIQUETTE_LOIN).isEmpty()) {
                    vacheLointainePosee = true;
                    level.setBlock(pos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                    net.minecraft.world.entity.animal.Cow vache = net.minecraft.world.entity.EntityType.COW.create(level);
                    vache.moveTo(x + 0.5, 100, z + 0.5);
                    vache.setNoAi(true);
                    vache.addTag(ETIQUETTE_LOIN);
                    vache.setPersistenceRequired();
                    level.addFreshEntity(vache);
                    AnimalCare.setSinceMeal(vache, 80_000L);
                }
            }
            case "decharger" -> level.setChunkForced(x >> 4, z >> 4, false);
            case "recharger" -> level.setChunkForced(x >> 4, z >> 4, true);
            default -> {
            }
        }
        boolean chargee = level.hasChunkAt(pos);
        List<Animal> liste = chargee ? animaux(level, ETIQUETTE_LOIN) : List.of();
        long since = liste.isEmpty() ? -1 : AnimalCare.sinceMeal(liste.get(0));
        return dire(ctx, "LOIN chargee=" + (chargee ? 1 : 0) + " vaches=" + liste.size() + " since=" + since);
    }

    private static int ranger(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getServer().overworld();
        int x = IntegerArgumentType.getInteger(ctx, "x");
        int z = IntegerArgumentType.getInteger(ctx, "z");
        level.setChunkForced(x >> 4, z >> 4, true);
        int n = 0;
        for (Animal a : animaux(level, ETIQUETTE)) {
            a.discard();
            n++;
        }
        for (Animal a : animaux(level, ETIQUETTE_LOIN)) {
            a.discard();
            n++;
        }
        level.setChunkForced(x >> 4, z >> 4, false);
        return dire(ctx, "RANGE retires=" + n);
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
