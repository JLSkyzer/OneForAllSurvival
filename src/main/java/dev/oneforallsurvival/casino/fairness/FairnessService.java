package dev.oneforallsurvival.casino.fairness;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.blackjack.BlackjackShoe;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTablePartBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTablePartBlock;
import dev.oneforallsurvival.casino.dice.DiceTables;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteDraw;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTablePartBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import dev.oneforallsurvival.casino.slots.SlotMachine;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachinePartBlock;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import dev.oneforallsurvival.identity.NameVisibility;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;
import org.slf4j.Logger;

/** La triche et le livre d'équité côté serveur (lot C8, features 122 et 123). Fil du serveur seulement. */
public final class FairnessService {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final SecureRandom SECURE = new SecureRandom();
    private static final IntUnaryOperator DEFAULT = SECURE::nextInt;
    private static volatile IntUnaryOperator source = DEFAULT;

    private FairnessService() {}

    /** Remplace le hasard des décisions de triche au blackjack et aux dés (essais du serveur) ; nul : le générateur sûr. */
    public static void useSource(@Nullable IntUnaryOperator replacement) {
        source = replacement == null ? DEFAULT : replacement;
    }

    // --- Les jeux ----------------------------------------------------------------------------------------------------

    /** Un jeu posé : son genre, la place de son bloc principal, son casino. */
    public record GameRef(CasinoGame game, GlobalPos pos, String casino) {}

    /** Le jeu dont {@code clicked} est un bloc (principal ou de collision). */
    public static Optional<GameRef> resolve(ServerLevel level, BlockPos clicked) {
        BlockState state = level.getBlockState(clicked);
        BlockPos main = clicked;
        CasinoGame game;
        if (state.getBlock() instanceof RouletteTableBlock) {
            game = CasinoGame.ROULETTE;
        } else if (state.getBlock() instanceof RouletteTablePartBlock) {
            game = CasinoGame.ROULETTE;
            main = RouletteTablePartBlock.mainOf(clicked, state);
        } else if (state.getBlock() instanceof BlackjackTableBlock) {
            game = CasinoGame.BLACKJACK;
        } else if (state.getBlock() instanceof BlackjackTablePartBlock) {
            game = CasinoGame.BLACKJACK;
            main = BlackjackTablePartBlock.mainOf(clicked, state);
        } else if (state.getBlock() instanceof SlotMachineBlock) {
            game = CasinoGame.SLOTS;
        } else if (state.getBlock() instanceof SlotMachinePartBlock) {
            game = CasinoGame.SLOTS;
            main = SlotMachinePartBlock.mainOf(clicked);
        } else if (state.getBlock() instanceof DiceTableBlock) {
            game = CasinoGame.DICE;
        } else if (state.getBlock() instanceof DiceTablePartBlock) {
            game = CasinoGame.DICE;
            main = DiceTablePartBlock.mainOf(clicked, state);
        } else {
            return Optional.empty();
        }
        return at(level.getServer(), game, GlobalPos.of(level.dimension(), main));
    }

    public static Optional<GameRef> at(MinecraftServer server, CasinoGame game, GlobalPos pos) {
        Optional<String> casino = switch (game) {
            case ROULETTE -> RouletteTables.get(server).at(pos).map(RouletteTables.Entry::casino);
            case BLACKJACK -> BlackjackTables.get(server).at(pos).map(BlackjackTables.Entry::casino);
            case SLOTS -> SlotMachines.get(server).at(pos).map(SlotMachines.Entry::casino);
            case DICE -> DiceTables.get(server).at(pos).map(DiceTables.Entry::casino);
        };
        return casino.flatMap(CasinoAccounts.get(server)::displayName).map(name -> new GameRef(game, pos, name));
    }

    public static FairBook book(MinecraftServer server, GameRef ref) {
        return FairnessData.get(server).book(ref.pos(), ref.casino(), ref.game());
    }

    public static RigSetting setting(MinecraftServer server, GlobalPos pos) {
        FairBook book = FairnessData.get(server).existing(pos);
        return book == null ? RigSetting.NORMAL : book.setting();
    }

    // --- Le réglage --------------------------------------------------------------------------------------------------

    /** Seul un gérant du casino du jeu peut truquer (l'équipe non gérante lit et annule par commande). */
    public static boolean mayRig(ServerPlayer player, GameRef ref) {
        return !(player instanceof FakePlayer) && CasinoAccounts.get(player.server).isManager(ref.casino(), player.getUUID());
    }

    public enum Result { OK, DENIED, NOT_FOR_THIS_GAME, UNKNOWN_PLAYER, NO_CHANGE, TOO_MANY, WAIT }

    public static Result rig(ServerPlayer manager, GameRef ref, RigSetting.Mode mode, RigSetting.Strength strength,
            String targetName) {
        if (!mayRig(manager, ref)) {
            return Result.DENIED;
        }
        if (!ref.game().allows(mode)) {
            return Result.NOT_FOR_THIS_GAME;
        }
        RigSetting next;
        if (mode == RigSetting.Mode.PLAYER) {
            Optional<GameProfile> target = profile(manager.server, targetName.strip());
            if (target.isEmpty()) {
                return Result.UNKNOWN_PLAYER;
            }
            next = new RigSetting(mode, strength, target.get().getId(), target.get().getName());
        } else {
            next = new RigSetting(mode, strength, null, "");
        }
        FairBook book = book(manager.server, ref);
        if (next.equals(book.setting())) {
            return Result.NO_CHANGE;
        }
        // La trace pleine n'empêche jamais de revenir à la normale.
        if (!book.change(next, System.currentTimeMillis(), manager.getUUID(), manager.getGameProfile().getName(), "",
                !next.rigged())) {
            return Result.TOO_MANY;
        }
        FairnessData.get(manager.server).setDirty();
        LOGGER.info("Casino {} : reglage {} {} change par {} : {} {} {}", ref.casino(), ref.game().id(),
                ref.pos().pos().toShortString(), manager.getGameProfile().getName(), next.mode(), next.strength(),
                next.targetName());
        return Result.OK;
    }

    private static Optional<GameProfile> profile(MinecraftServer server, String name) {
        if (name.isEmpty() || name.length() > 16) {
            return Optional.empty();
        }
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            return Optional.of(online.getGameProfile());
        }
        return server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
    }

    /** L'équipe remet à la normale tous les jeux de ce casino ; rend leur nombre. La trace le note. */
    public static int cancel(MinecraftServer server, String casino, @Nullable UUID staff, String staffName) {
        int count = 0;
        for (Map.Entry<GlobalPos, FairBook> e : FairnessData.get(server).all()) {
            FairBook book = e.getValue();
            if (book.casino.equalsIgnoreCase(casino) && !book.removed() && book.setting().rigged()) {
                book.change(RigSetting.NORMAL, System.currentTimeMillis(), staff, staffName, "staff", true);
                count++;
            }
        }
        if (count > 0) {
            FairnessData.get(server).setDirty();
        }
        return count;
    }

    // --- Les tirages truqués -----------------------------------------------------------------------------------------

    public static int rouletteNumber(MinecraftServer server, GlobalPos pos, String casino, RouletteTable table) {
        RigSetting setting = setting(server, pos);
        if (!setting.rigged()) {
            return RouletteDraw.next();
        }
        long[] all = new long[RouletteBet.NUMBERS];
        long[] target = new long[RouletteBet.NUMBERS];
        for (UUID player : table.players()) {
            long[] own = GameScores.roulettePayouts(table.betsOf(player));
            for (int n = 0; n < all.length; n++) {
                all[n] += own[n];
                if (setting.favours(player)) {
                    target[n] += own[n];
                }
            }
        }
        return Rigging.roulette(setting, all, target, RouletteDraw::nextInt);
    }

    public static SlotSymbol[] slotSymbols(MinecraftServer server, GlobalPos pos, String casino, UUID player,
            SlotOdds honest, int jackpotPermille, IntUnaryOperator random) {
        return Rigging.slots(setting(server, pos), player, honest, jackpotPermille, random);
    }

    public static IntSupplier diceFaces(MinecraftServer server, GlobalPos pos, String casino, UUID player,
            IntSupplier faces) {
        return Rigging.dice(setting(server, pos), player, faces, source);
    }

    /** Tire la carte de {@code owner} (nul : la banque), truquée ou non, et note son écart à un tirage honnête. */
    public static int blackjackCard(MinecraftServer server, GlobalPos pos, String casino, BlackjackShoe shoe,
            @Nullable UUID owner, List<Integer> hand) {
        if (shoe.remaining() == 0) {
            return shoe.draw();
        }
        FairnessData data = FairnessData.get(server);
        FairBook book = data.book(pos, casino, CasinoGame.BLACKJACK);
        int[] counts = shoe.counts();
        int offset = Rigging.cardOffset(book.setting(), owner, hand, shoe.remaining(), shoe::peek, source);
        int card = shoe.draw(offset);
        book.card(owner, GameScores.card(counts, hand, card));
        data.setDirty();
        return card;
    }

    // --- Les parties payées ------------------------------------------------------------------------------------------

    public static void recordRoulette(MinecraftServer server, GlobalPos pos, String casino, RouletteTable table) {
        if (table.phase() != RouletteTable.Phase.RESULT || table.players().isEmpty()) {
            return;
        }
        int number = table.round().number();
        long[] all = new long[RouletteBet.NUMBERS];
        long stake = 0L;
        List<FairBook.Part> parts = new ArrayList<>();
        for (UUID player : table.players()) {
            long[] own = GameScores.roulettePayouts(table.betsOf(player));
            for (int n = 0; n < all.length; n++) {
                all[n] += own[n];
            }
            FairMath.Score score = GameScores.roulette(own, number);
            stake += table.stakedBy(player);
            parts.add(new FairBook.Part(player, shownName(server, player), table.stakedBy(player), own[number],
                    score.dev(), score.var()));
        }
        FairMath.Score total = GameScores.roulette(all, number);
        add(server, pos, casino, CasinoGame.ROULETTE, new FairBook.Played(System.currentTimeMillis(), stake, all[number],
                GameScores.mean(all), total.dev(), total.var(), parts));
    }

    public static void recordSlots(MinecraftServer server, GlobalPos pos, String casino, SlotMachine.Settlement done) {
        FairMath.Score score = GameScores.slots(SlotMachines.settings().odds(), done.symbols());
        FairMath.Score reels = GameScores.slotReels(SlotMachines.settings().odds(), done.symbols());
        double expected = done.staked() * SlotMachines.announcedReturn() / 10_000.0D;
        add(server, pos, casino, CasinoGame.SLOTS, new FairBook.Played(System.currentTimeMillis(), done.staked(),
                done.paid(), expected, score.dev(), score.var(), List.of(new FairBook.Part(done.player(),
                        shownName(server, done.player()), done.staked(), done.paid(), score.dev(), score.var())),
                reels.dev(), reels.var()));
    }

    public static void recordDice(MinecraftServer server, GlobalPos pos, String casino, DiceTable.Round round) {
        // Un abandon n'a pas deux totaux à comparer.
        if (round.refund() || round.forfeit() || round.shares().size() != 2) {
            return;
        }
        GameScores.Duel duel = GameScores.dice(round.totals()[0], round.totals()[1]);
        long stake = 0L;
        long paid = 0L;
        List<FairBook.Part> parts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            DiceTable.Share share = round.shares().get(i);
            FairMath.Score own = i == 0 ? duel.first() : duel.second();
            stake += share.staked();
            paid += share.paid();
            parts.add(new FairBook.Part(share.player(), shownName(server, share.player()), share.staked(), share.paid(),
                    own.dev(), own.var()));
        }
        add(server, pos, casino, CasinoGame.DICE, new FairBook.Played(System.currentTimeMillis(), stake, paid,
                stake - round.commission(), duel.game().dev(), duel.game().var(), parts));
    }

    public static void recordBlackjack(MinecraftServer server, GlobalPos pos, String casino, BlackjackTable.Round round) {
        FairnessData data = FairnessData.get(server);
        FairBook book = data.book(pos, casino, CasinoGame.BLACKJACK);
        long stake = 0L;
        long paid = 0L;
        FairMath.Score total = FairMath.Score.ZERO.minus(book.bankCards());
        List<FairBook.Part> parts = new ArrayList<>();
        for (BlackjackTable.Share share : round.shares()) {
            FairMath.Score own = book.cardsOf(share.player());
            total = total.plus(own);
            stake += share.staked();
            paid += share.paid();
            parts.add(new FairBook.Part(share.player(), shownName(server, share.player()), share.staked(), share.paid(),
                    own.dev(), own.var()));
        }
        book.clearCards();
        add(server, pos, casino, CasinoGame.BLACKJACK,
                new FairBook.Played(System.currentTimeMillis(), stake, paid, -1.0D, total.dev(), total.var(), parts));
    }

    private static void add(MinecraftServer server, GlobalPos pos, String casino, CasinoGame game, FairBook.Played round) {
        String name = CasinoAccounts.get(server).displayName(casino).orElse(casino);
        FairnessData data = FairnessData.get(server);
        data.book(pos, name, game).add(round);
        data.setDirty();
    }

    /** Le nom noté pour ce joueur ; vide s'il le cache (le mod ne désigne pas un masqué). */
    private static String shownName(MinecraftServer server, UUID player) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            return NameVisibility.hidesName(online) ? "" : online.getGameProfile().getName();
        }
        return server.getProfileCache() == null ? ""
                : server.getProfileCache().get(player).map(GameProfile::getName).orElse("");
    }

    /** Le prix d'un jeton, pour l'écran du rapport. */
    public static long chipPrice() {
        return CasinoConfig.chipPrice();
    }
}
