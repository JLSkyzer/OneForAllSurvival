package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.CasinoVaultBlockEntity;
import dev.oneforallsurvival.casino.ChipMath;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.dice.DiceDraw;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTables;
import dev.oneforallsurvival.casino.roulette.RouletteDraw;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'étape du casino (lot C1 ; développement seulement), commandes de console (niveau 4). Le casino de
 * l'étape s'appelle {@code Etape-Casino}. {@code <x> <y> <z>} est le coin bas d'une salle de pierre de 9 x 5 x 9 :
 *
 * <ul>
 *   <li>{@code e2ecasino bati <x> <y> <z>} : la salle, le casino, son coffre posé en {@code (+1, +1, +1)}, un PNJ vendeur en
 *       {@code (+3,5, +1, +1,5)} et un PNJ racheteur en {@code (+5,5, +1, +1,5)} ;
 *   <li>{@code e2ecasino coffre <cuivres>} : le contenu du coffre ramené à cette valeur exacte ;
 *   <li>{@code e2ecasino joueur <joueur> <cuivres>} : le joueur sans pièce ni jeton, puis cette somme en pièces ;
 *   <li>{@code e2ecasino etat <x> <y> <z> <joueur>} : coffre, jetons vendus et rachetés, circulation, registre, alerte, PNJ,
 *       jetons et pièces du joueur ;
 *   <li>{@code e2ecasino ranger <x> <y> <z>} : la salle et les PNJ retirés (le compte du casino reste) ;
 *   <li>lot C4 (blackjack) : {@code e2ecasino bj <x> <y> <z>} pose la table de blackjack (bloc principal en {@code (+1, +1, +4)},
 *       collision à côté), {@code bjcartes <x> <y> <z> <c1_c2_...>} impose les prochaines cartes du sabot (0 à 51), {@code bjhater}
 *       avance la table à sa prochaine échéance et {@code bjfin} jusqu'au paiement.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eCasinoServeur {

    static final String CASINO = "Etape-Casino";
    /** L'adversaire simulé du duel de dés (lot C5) : un vrai joueur du serveur, mené par ces commandes. */
    static final String ADVERSAIRE = "Adversaire";
    private static JoueurDeTest adversaire;

    private E2eCasinoServeur() {}

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> xyz(
            com.mojang.brigadier.Command<CommandSourceStack> action) {
        return Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("y", IntegerArgumentType.integer())
                .then(Commands.argument("z", IntegerArgumentType.integer()).executes(action)));
    }

    private static <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> xyzPlus(
            com.mojang.brigadier.arguments.ArgumentType<T> type, String nom, com.mojang.brigadier.Command<CommandSourceStack> action) {
        return Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("y", IntegerArgumentType.integer())
                .then(Commands.argument("z", IntegerArgumentType.integer()).then(Commands.argument(nom, type).executes(action))));
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2ecasino").requires(s -> s.hasPermission(4))
                .then(Commands.literal("bati").then(xyz(E2eCasinoServeur::bati)))
                .then(Commands.literal("ranger").then(xyz(E2eCasinoServeur::ranger)))
                .then(Commands.literal("coffre").then(Commands.argument("cuivres", LongArgumentType.longArg(0))
                        .executes(E2eCasinoServeur::coffre)))
                .then(Commands.literal("table").then(xyz(E2eCasinoServeur::table)))
                .then(Commands.literal("hater").then(xyz(E2eCasinoServeur::hater)))
                .then(Commands.literal("bj").then(xyz(E2eCasinoServeur::bj)))
                .then(Commands.literal("bjhater").then(xyz(E2eCasinoServeur::bjHater)))
                .then(Commands.literal("bjfin").then(xyz(E2eCasinoServeur::bjFin)))
                .then(Commands.literal("bjcartes").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("liste", StringArgumentType.word())
                                                .executes(E2eCasinoServeur::bjCartes))))))
                .then(Commands.literal("machine").then(xyz(E2eCasinoServeur::machine)))
                .then(Commands.literal("sous").then(Commands.argument("symboles", StringArgumentType.greedyString())
                        .executes(E2eCasinoServeur::sous)))
                .then(Commands.literal("des").then(xyz(E2eCasinoServeur::des)))
                .then(Commands.literal("desadv").then(xyzPlus(LongArgumentType.longArg(0), "n", E2eCasinoServeur::desAdversaire)))
                .then(Commands.literal("desmiser").then(xyzPlus(IntegerArgumentType.integer(1, 50), "n", E2eCasinoServeur::desMiser)))
                .then(Commands.literal("deslancer").then(xyz(E2eCasinoServeur::desLancer)))
                .then(Commands.literal("deshater").then(xyz(E2eCasinoServeur::desHater)))
                .then(Commands.literal("destirage").then(Commands.argument("faces", StringArgumentType.greedyString())
                        .executes(E2eCasinoServeur::desTirage)))
                .then(Commands.literal("tirage").then(Commands.argument("numero", IntegerArgumentType.integer(-1, 36))
                        .executes(E2eCasinoServeur::tirage)))
                .then(Commands.literal("jetons").then(Commands.argument("joueur", EntityArgument.player())
                        .then(Commands.argument("unites", LongArgumentType.longArg(0)).executes(E2eCasinoServeur::jetons))))
                .then(Commands.literal("cinq").then(Commands.argument("joueur", EntityArgument.player())
                        .then(Commands.argument("n", LongArgumentType.longArg(0)).executes(E2eCasinoServeur::cinq))))
                .then(Commands.literal("joueur").then(Commands.argument("joueur", EntityArgument.player())
                        .then(Commands.argument("cuivres", LongArgumentType.longArg(0)).executes(E2eCasinoServeur::joueur))))
                // Lot C8 : les PV d'équité joints au casier d'un joueur connecté.
                .then(Commands.literal("pv").then(Commands.argument("joueur", EntityArgument.player())
                        .executes(E2eCasinoServeur::pv)))
                .then(Commands.literal("etat").then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("joueur", StringArgumentType.word())
                                                .executes(E2eCasinoServeur::etat)))))));
    }

    private static BlockPos coin(CommandContext<CommandSourceStack> ctx) {
        return new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                IntegerArgumentType.getInteger(ctx, "z"));
    }

    private static AABB zone(BlockPos c) {
        return new AABB(c.getX(), c.getY(), c.getZ(), c.getX() + 9, c.getY() + 5, c.getZ() + 9);
    }

    private static int bati(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        CasinoAccounts comptes = CasinoAccounts.get(ctx.getSource().getServer());
        comptes.create(CASINO);
        retirerPnj(monde, c);
        for (int x = 0; x <= 8; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 8; z++) {
                    boolean bord = x == 0 || x == 8 || z == 0 || z == 8 || y == 0 || y == 4;
                    monde.setBlock(c.offset(x, y, z), bord ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL);
                }
            }
        }
        monde.setBlock(c.offset(4, 4, 4), Blocks.GLOWSTONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos coffre = c.offset(1, 1, 1);
        BlockState etat = CasinoRegistry.VAULT.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH);
        monde.setBlock(coffre, etat, Block.UPDATE_ALL);
        if (monde.getBlockEntity(coffre) instanceof CasinoVaultBlockEntity be) {
            be.setCasino(CASINO);
        }
        comptes.setPosition(CASINO, GlobalPos.of(monde.dimension(), coffre));
        CasinoNpcEntity.spawn(monde, new Vec3(c.getX() + 3.5, c.getY() + 1, c.getZ() + 1.5), 0.0F, CasinoNpcEntity.VENDOR, CASINO);
        CasinoNpcEntity.spawn(monde, new Vec3(c.getX() + 5.5, c.getY() + 1, c.getZ() + 1.5), 0.0F, CasinoNpcEntity.BUYER, CASINO);
        ctx.getSource().sendSuccess(() -> Component.literal("ok bati=1"), false);
        return 1;
    }

    /** Le bloc principal de la table de l'étape : au milieu du fond de la salle, face au nord (vers le joueur). */
    private static BlockPos tablePos(BlockPos c) {
        return c.offset(4, 1, 5);
    }

    /** La table de roulette de l'étape, posée comme le fait la pose d'un joueur (bloc principal, collisions, note). */
    private static int table(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos main = tablePos(coin(ctx));
        monde.setBlock(main, CasinoRegistry.ROULETTE_TABLE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.NORTH), Block.UPDATE_ALL);
        RouletteTableBlock.build(monde, main, net.minecraft.core.Direction.NORTH, CASINO);
        ctx.getSource().sendSuccess(() -> Component.literal("ok table=1"), false);
        return 1;
    }

    /** Le bloc principal de la table de blackjack de l'étape : face au nord, sa collision à l'est. */
    private static BlockPos bjPos(BlockPos c) {
        return c.offset(1, 1, 4);
    }

    private static int bj(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos main = bjPos(coin(ctx));
        monde.setBlock(main, CasinoRegistry.BLACKJACK_TABLE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.NORTH), Block.UPDATE_ALL);
        BlackjackTableBlock.build(monde, main, net.minecraft.core.Direction.NORTH, CASINO);
        ctx.getSource().sendSuccess(() -> Component.literal("ok bj=1"), false);
        return 1;
    }

    private static int bjCartes(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        var entree = BlackjackTables.get(ctx.getSource().getServer()).at(GlobalPos.of(monde.dimension(), bjPos(coin(ctx))));
        if (entree.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ok bjcartes=0"), false);
            return 0;
        }
        String[] morceaux = StringArgumentType.getString(ctx, "liste").split("_");
        int[] cartes = new int[morceaux.length];
        for (int i = 0; i < morceaux.length; i++) {
            cartes[i] = Integer.parseInt(morceaux[i]);
        }
        entree.get().table().shoe().stack(cartes);
        ctx.getSource().sendSuccess(() -> Component.literal("ok bjcartes=" + cartes.length), false);
        return 1;
    }

    /** Avance la table de blackjack à sa prochaine échéance (distribution, tour, banque ou paiement). */
    private static int bjHater(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        GlobalPos pos = GlobalPos.of(monde.dimension(), bjPos(coin(ctx)));
        BlackjackTables tables = BlackjackTables.get(ctx.getSource().getServer());
        var entree = tables.at(pos);
        if (entree.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ok bjhate=0"), false);
            return 0;
        }
        BlackjackTable table = entree.get().table();
        tables.tickAt(ctx.getSource().getServer(), pos, table.deadline());
        ctx.getSource().sendSuccess(() -> Component.literal("ok bjhate=1 phase=" + table.phase()), false);
        return 1;
    }

    /** Joue la table jusqu'au paiement (les joueurs encore à leur tour restent). */
    private static int bjFin(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        GlobalPos pos = GlobalPos.of(monde.dimension(), bjPos(coin(ctx)));
        BlackjackTables tables = BlackjackTables.get(ctx.getSource().getServer());
        var entree = tables.at(pos);
        if (entree.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ok bjfin=0"), false);
            return 0;
        }
        BlackjackTable table = entree.get().table();
        for (int i = 0; i < 60 && table.phase() != BlackjackTable.Phase.IDLE; i++) {
            tables.tickAt(ctx.getSource().getServer(), pos, table.deadline());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ok bjfin=1 phase=" + table.phase()), false);
        return 1;
    }

    /** Le bloc principal de la machine à sous de l'étape : contre le mur ouest, face à l'est (vers le joueur). */
    private static BlockPos machinePos(BlockPos c) {
        return c.offset(1, 1, 5);
    }

    /** La machine à sous de l'étape, posée comme le fait la pose d'un joueur (bloc principal, collision, note). */
    private static int machine(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos main = machinePos(coin(ctx));
        monde.setBlock(main, CasinoRegistry.SLOT_MACHINE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.EAST), Block.UPDATE_ALL);
        SlotMachineBlock.build(monde, main, net.minecraft.core.Direction.EAST, CASINO);
        ctx.getSource().sendSuccess(() -> Component.literal("ok machine=1"), false);
        return 1;
    }

    /** Impose les trois symboles du prochain tour (ex. {@code BAR,BAR,BAR}) ; {@code aucun} remet le générateur sûr. */
    private static int sous(CommandContext<CommandSourceStack> ctx) {
        String texte = StringArgumentType.getString(ctx, "symboles");
        if (texte.equalsIgnoreCase("aucun")) {
            SlotMachines.useSource(null);
            ctx.getSource().sendSuccess(() -> Component.literal("ok sous=aucun"), false);
            return 1;
        }
        SlotSymbol[] voulus = new SlotSymbol[3];
        String[] noms = texte.split(",");
        for (int i = 0; i < 3; i++) {
            voulus[i] = SlotSymbol.valueOf(noms[i].toUpperCase(java.util.Locale.ROOT));
        }
        int[] jets = new int[6];
        var odds = SlotMachines.currentOdds();
        for (int i = 0; i < 3; i++) {
            int curseur = 0;
            for (SlotSymbol s : SlotSymbol.values()) {
                if (s == voulus[i]) {
                    jets[i] = curseur;
                }
                curseur += odds.weight(s);
            }
        }
        int[] rang = {0};
        SlotMachines.useSource(bound -> rang[0] < jets.length ? jets[rang[0]++] % bound : 0);
        ctx.getSource().sendSuccess(() -> Component.literal("ok sous=" + texte), false);
        return 1;
    }

    /** Le bloc principal de la table de dés de l'étape : au fond à gauche de la salle, face au nord (l'autre bloc est à sa droite). */
    private static BlockPos desPos(BlockPos c) {
        return c.offset(1, 1, 3);
    }

    /** La table de dés de l'étape, posée comme le fait la pose d'un joueur (bloc principal, collision, note). */
    private static int des(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos main = desPos(coin(ctx));
        monde.setBlock(main, CasinoRegistry.DICE_TABLE.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.NORTH), Block.UPDATE_ALL);
        DiceTableBlock.build(monde, main, net.minecraft.core.Direction.NORTH, CASINO);
        ctx.getSource().sendSuccess(() -> Component.literal("ok des=1"), false);
        return 1;
    }

    private static GlobalPos desGlobale(CommandContext<CommandSourceStack> ctx) {
        return GlobalPos.of(ctx.getSource().getServer().overworld().dimension(), desPos(coin(ctx)));
    }

    /** L'adversaire entre dans la salle avec ce nombre d'unités de jetons (il repart d'un sac vide). */
    private static int desAdversaire(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        if (adversaire == null || !adversaire.connecte()) {
            adversaire = JoueurDeTest.rejoindre(monde, ADVERSAIRE, Vec3.atBottomCenterOf(c.offset(7, 1, 7)));
        }
        ServerPlayer p = adversaire.joueur();
        p.getInventory().clearContent();
        // Des jetons de 5 seulement : c'est ce que {@code desmiser} pose, quel que soit le nombre d'unites.
        java.util.EnumMap<ChipValue, Long> sac = new java.util.EnumMap<>(ChipValue.class);
        sac.put(ChipValue.FIVE, LongArgumentType.getLong(ctx, "n") / 5L);
        CasinoTrade.giveChips(p, sac);
        ctx.getSource().sendSuccess(() -> Component.literal("ok desadv=1"), false);
        return 1;
    }

    /** L'adversaire pose ce nombre de jetons de 5. */
    private static int desMiser(CommandContext<CommandSourceStack> ctx) {
        DiceTables.Outcome sortie = adversaire == null ? DiceTables.Outcome.NO_TABLE : DiceTables.get(ctx.getSource().getServer())
                .bet(adversaire.joueur(), desGlobale(ctx), ChipValue.FIVE, IntegerArgumentType.getInteger(ctx, "n"));
        ctx.getSource().sendSuccess(() -> Component.literal("ok desmiser=" + sortie), false);
        return 1;
    }

    /** L'adversaire lance ses deux dés (tirage du serveur, imposé ou non par {@code destirage}). */
    private static int desLancer(CommandContext<CommandSourceStack> ctx) {
        DiceTables.Outcome sortie = adversaire == null ? DiceTables.Outcome.NO_TABLE : DiceTables.get(ctx.getSource().getServer())
                .throwDice(adversaire.joueur(), desGlobale(ctx));
        ctx.getSource().sendSuccess(() -> Component.literal("ok deslancer=" + sortie), false);
        return 1;
    }

    /** Avance la table de dés à sa prochaine échéance (offre expirée, délai de lancer, égalité, paiement). */
    private static int desHater(CommandContext<CommandSourceStack> ctx) {
        GlobalPos pos = desGlobale(ctx);
        DiceTables tables = DiceTables.get(ctx.getSource().getServer());
        var entree = tables.at(pos);
        if (entree.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ok deshate=0"), false);
            return 0;
        }
        DiceTable table = entree.get().table();
        tables.tickAt(ctx.getSource().getServer(), pos, table.deadline());
        ctx.getSource().sendSuccess(() -> Component.literal("ok deshate=1 phase=" + table.phase()), false);
        return 1;
    }

    /** Impose les prochains dés (faces de 1 à 6, séparées par des espaces) ; {@code reset} remet le générateur sûr. */
    private static int desTirage(CommandContext<CommandSourceStack> ctx) {
        String texte = StringArgumentType.getString(ctx, "faces").strip();
        if (texte.equals("reset")) {
            DiceDraw.useSource(null);
        } else {
            java.util.ArrayDeque<Integer> file = new java.util.ArrayDeque<>();
            for (String f : texte.split("\\s+")) {
                file.add(Integer.parseInt(f));
            }
            DiceDraw.useSource(bound -> file.isEmpty() ? 0 : file.removeFirst() - 1);
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ok destirage=" + texte.replace(' ', '_')), false);
        return 1;
    }

    /** Remplace le tirage (numéro de 0 à 36) ; -1 remet le générateur sûr. */
    private static int tirage(CommandContext<CommandSourceStack> ctx) {
        int numero = IntegerArgumentType.getInteger(ctx, "numero");
        RouletteDraw.useSource(numero < 0 ? null : bound -> numero);
        ctx.getSource().sendSuccess(() -> Component.literal("ok tirage=" + numero), false);
        return 1;
    }

    /** Avance la table à la prochaine échéance (tirage, puis paiement) sans attendre le compte à rebours. */
    private static int hater(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        GlobalPos pos = GlobalPos.of(monde.dimension(), tablePos(coin(ctx)));
        RouletteTables tables = RouletteTables.get(ctx.getSource().getServer());
        var entree = tables.at(pos);
        if (entree.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ok hate=0"), false);
            return 0;
        }
        RouletteTable table = entree.get().table();
        // Mises ouvertes : le compte à rebours finit maintenant (un lancer daté du futur ferait bégayer la roue).
        table.hasten(monde.getGameTime());
        tables.tickAt(ctx.getSource().getServer(), pos, table.deadline(), null);
        ctx.getSource().sendSuccess(() -> Component.literal("ok hate=1 phase=" + table.phase()), false);
        return 1;
    }

    private static int jetons(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
        CasinoTrade.giveChips(p, ChipMath.fewest(LongArgumentType.getLong(ctx, "unites")));
        ctx.getSource().sendSuccess(() -> Component.literal("ok jetons=1"), false);
        return 1;
    }

    /** N jetons de 5 (le duel de dés se joue avec eux : le bac de {@code jetons} rend les plus gros jetons d'abord). */
    private static int cinq(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
        java.util.EnumMap<ChipValue, Long> sac = new java.util.EnumMap<>(ChipValue.class);
        sac.put(ChipValue.FIVE, LongArgumentType.getLong(ctx, "n"));
        CasinoTrade.giveChips(p, sac);
        ctx.getSource().sendSuccess(() -> Component.literal("ok cinq=1"), false);
        return 1;
    }

    private static void retirerPnj(ServerLevel monde, BlockPos c) {
        for (CasinoNpcEntity pnj : monde.getEntitiesOfClass(CasinoNpcEntity.class, zone(c).inflate(2.0D))) {
            pnj.discard();
        }
    }

    private static int ranger(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        retirerPnj(monde, c);
        SlotMachines.useSource(null);
        SlotMachines.get(ctx.getSource().getServer()).remove(ctx.getSource().getServer(),
                GlobalPos.of(monde.dimension(), machinePos(c)));
        DiceDraw.useSource(null);
        if (adversaire != null && adversaire.connecte()) {
            adversaire.quitter();
        }
        adversaire = null;
        CasinoAccounts comptes = CasinoAccounts.get(ctx.getSource().getServer());
        comptes.position(CASINO).ifPresent(p -> comptes.clearPosition(CASINO, p));
        for (int x = 0; x <= 8; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 8; z++) {
                    monde.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ok ranger=1"), false);
        return 1;
    }

    private static int coffre(CommandContext<CommandSourceStack> ctx) {
        CasinoAccounts comptes = CasinoAccounts.get(ctx.getSource().getServer());
        long cible = LongArgumentType.getLong(ctx, "cuivres");
        for (Coin coin : Coin.values()) {
            comptes.remove(CASINO, coin, comptes.count(CASINO, coin));
        }
        CoinMath.decompose(cible).forEach((coin, n) -> comptes.add(CASINO, coin, n));
        ctx.getSource().sendSuccess(() -> Component.literal("ok coffre=" + comptes.total(CASINO)), false);
        return 1;
    }

    private static int joueur(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
        PlayerCoins.remove(p, PlayerCoins.held(p));
        CasinoTrade.held(p).forEach((valeur, n) -> {
            long reste = n;
            for (int i = 0; i < p.getInventory().getContainerSize() && reste > 0; i++) {
                ItemStack pile = p.getInventory().getItem(i);
                if (pile.getItem() == valeur.item()) {
                    int pris = (int) Math.min(reste, pile.getCount());
                    pile.shrink(pris);
                    reste -= pris;
                }
            }
        });
        PlayerCoins.giveOrDrop(p, CoinMath.decompose(LongArgumentType.getLong(ctx, "cuivres")));
        ctx.getSource().sendSuccess(() -> Component.literal("ok joueur=1"), false);
        return 1;
    }

    private static int pv(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
        long pv = dev.oneforallsurvival.police.CriminalRecords.get(ctx.getSource().getServer()).lines(p.getUUID()).stream()
                .filter(l -> l.action() == dev.oneforallsurvival.police.PoliceAction.FAIRNESS_NOTE).count();
        ctx.getSource().sendSuccess(() -> Component.literal("pv=" + pv), false);
        return 1;
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) {
        ServerLevel monde = ctx.getSource().getServer().overworld();
        BlockPos c = coin(ctx);
        CasinoAccounts comptes = CasinoAccounts.get(ctx.getSource().getServer());
        ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "joueur"));
        boolean existe = comptes.exists(CASINO);
        StringBuilder sb = new StringBuilder();
        sb.append("casino=").append(existe ? 1 : 0);
        if (existe) {
            sb.append(" bloc=").append(monde.getBlockState(c.offset(1, 1, 1)).is(CasinoRegistry.VAULT.get()) ? 1 : 0);
            sb.append(" note=").append(comptes.position(CASINO).map(g -> g.pos().equals(c.offset(1, 1, 1)) ? 1 : 0).orElse(0));
            sb.append(" coffre=").append(comptes.total(CASINO));
            sb.append(" vendus=").append(comptes.sold(CASINO));
            sb.append(" rachetes=").append(comptes.redeemed(CASINO));
            sb.append(" circ=").append(comptes.circulationUnits(CASINO));
            sb.append(" lignes=").append(comptes.ledger(CASINO).size());
            sb.append(" refus=").append(comptes.ledger(CASINO).latest(CasinoLedger.Kind.REFUSED, 1000).size());
            sb.append(" ventes=").append(comptes.ledger(CASINO).latest(CasinoLedger.Kind.SALE, 1000).size());
            sb.append(" rachats=").append(comptes.ledger(CASINO).latest(CasinoLedger.Kind.BUYBACK, 1000).size());
            sb.append(" alertes=").append(comptes.ledger(CASINO).latest(CasinoLedger.Kind.ALERT, 1000).size());
            sb.append(" lancers=").append(comptes.rounds(CASINO));
            sb.append(" mises=").append(comptes.staked(CASINO));
            sb.append(" payes=").append(comptes.paid(CASINO));
            sb.append(" regLancers=").append(comptes.ledger(CASINO).latest(CasinoLedger.Kind.ROUND, 1000).size());
            var table = RouletteTables.get(ctx.getSource().getServer())
                    .at(GlobalPos.of(monde.dimension(), tablePos(c)));
            sb.append(" tbloc=").append(monde.getBlockState(tablePos(c)).is(CasinoRegistry.ROULETTE_TABLE.get()) ? 1 : 0);
            sb.append(" tnote=").append(table.isPresent() ? 1 : 0);
            // Lot C8 : le réglage secret de la table, lu côté serveur.
            var reglage = dev.oneforallsurvival.casino.fairness.FairnessService.setting(ctx.getSource().getServer(),
                    GlobalPos.of(monde.dimension(), tablePos(c)));
            sb.append(" truque=").append(reglage.mode().name()).append(':').append(reglage.strength().name());
            if (table.isPresent()) {
                RouletteTable t = table.get().table();
                sb.append(" tphase=").append(t.phase().name());
                sb.append(" tmises=").append(t.stakedTotal());
                sb.append(" tnum=").append(t.winning());
                sb.append(" tmin=").append(t.min());
                sb.append(" tmax=").append(t.max());
                if (p != null) {
                    sb.append(" tmoi=").append(t.stakedBy(p.getUUID()));
                    sb.append(" tattente=").append(RouletteTables.get(ctx.getSource().getServer()).pendingUnits(p.getUUID()));
                }
            }
        }
        if (existe) {
            var bj = BlackjackTables.get(ctx.getSource().getServer()).at(GlobalPos.of(monde.dimension(), bjPos(c)));
            sb.append(" bbloc=").append(monde.getBlockState(bjPos(c)).is(CasinoRegistry.BLACKJACK_TABLE.get()) ? 1 : 0);
            sb.append(" bnote=").append(bj.isPresent() ? 1 : 0);
            if (bj.isPresent()) {
                BlackjackTable t = bj.get().table();
                sb.append(" bphase=").append(t.phase().name());
                sb.append(" bmises=").append(t.stakedTotal());
                sb.append(" bmin=").append(t.min());
                sb.append(" bmax=").append(t.max());
                if (p != null) {
                    sb.append(" bmoi=").append(t.stakedBy(p.getUUID()));
                    sb.append(" battente=").append(BlackjackTables.get(ctx.getSource().getServer()).pendingUnits(p.getUUID()));
                }
            }
            var machine = SlotMachines.get(ctx.getSource().getServer()).at(GlobalPos.of(monde.dimension(), machinePos(c)));
            sb.append(" mbloc=").append(monde.getBlockState(machinePos(c)).is(CasinoRegistry.SLOT_MACHINE.get()) ? 1 : 0);
            sb.append(" mnote=").append(machine.isPresent() ? 1 : 0);
            if (machine.isPresent()) {
                sb.append(" mphase=").append(machine.get().machine().phase().name());
                sb.append(" mcagnotte=").append(machine.get().machine().poolUnits());
                sb.append(" mmin=").append(machine.get().machine().min());
                sb.append(" mmax=").append(machine.get().machine().max());
                int[] arrets = machine.get().machine().lastStops();
                sb.append(" mstops=").append(arrets[0]).append(',').append(arrets[1]).append(',').append(arrets[2]);
                if (p != null) {
                    sb.append(" mattente=").append(SlotMachines.get(ctx.getSource().getServer()).pendingUnits(p.getUUID()));
                }
            }
        }
        var des = DiceTables.get(ctx.getSource().getServer()).at(GlobalPos.of(monde.dimension(), desPos(c)));
        sb.append(" dbloc=").append(monde.getBlockState(desPos(c)).is(CasinoRegistry.DICE_TABLE.get()) ? 1 : 0);
        sb.append(" dnote=").append(des.isPresent() ? 1 : 0);
        if (des.isPresent()) {
            DiceTable t = des.get().table();
            sb.append(" dphase=").append(t.phase().name());
            sb.append(" dpot=").append(t.pot());
            sb.append(" dgagnant=").append(t.winner());
            sb.append(" degal=").append(t.ties());
            sb.append(" dlances=").append((t.seat(0) != null && t.seat(0).thrown() ? 1 : 0) + (t.seat(1) != null && t.seat(1).thrown() ? 1 : 0));
            if (p != null) {
                sb.append(" dmoi=").append(t.stakedBy(p.getUUID()));
            }
            if (adversaire != null && adversaire.connecte()) {
                sb.append(" dadv=").append(t.stakedBy(adversaire.uuid()));
                sb.append(" dadvj=").append(CasinoTrade.held(adversaire.joueur()).entrySet().stream()
                        .mapToLong(e -> e.getKey().units() * e.getValue()).sum());
            }
        }
        sb.append(" pnj=").append(monde.getEntitiesOfClass(CasinoNpcEntity.class, zone(c).inflate(1.0D)).size());
        if (p != null) {
            sb.append(" jetons=").append(CasinoTrade.held(p).entrySet().stream()
                    .mapToLong(e -> e.getKey().units() * e.getValue()).sum());
            sb.append(" pieces=").append(SafeAccounts.saturatedValue(PlayerCoins.held(p)));
        }
        String texte = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
