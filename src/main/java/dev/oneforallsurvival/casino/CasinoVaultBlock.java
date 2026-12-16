package dev.oneforallsurvival.casino;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.network.NetworkHooks;
import org.slf4j.Logger;

/**
 * Le coffre du casino (feature 110) : un bloc par casino, posé par l'équipe avec l'objet de {@code /casino coffre <nom>}.
 * Incassable pour tous sauf l'équipe (dureté -1, résistance maximale, piston bloqué ; créatif : accroupi). Le contenu, le
 * registre et l'emplacement vivent dans {@link CasinoAccounts}, pas dans le bloc : les PNJ y paient même si la zone n'est pas
 * chargée. Ouvert par les gérants du casino et l'équipe ; accroupi, l'équipe retient le coffre
 * ({@link CasinoSelection}) pour y relier le prochain PNJ ou bloc de jeu.
 */
public final class CasinoVaultBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String MESSAGE = "message.oneforallsurvival.casino.vault.";
    /** Distance maximale du joueur au coffre, au carré (8 blocs). */
    public static final double MAX_DISTANCE_SQR = 64.0D;

    public CasinoVaultBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CasinoVaultBlockEntity(pos, state);
    }

    /** Le casino dont le coffre est noté en {@code pos}, s'il y en a un. */
    public static Optional<String> noted(ServerLevel level, BlockPos pos) {
        return CasinoAccounts.get(level.getServer()).casinoAt(GlobalPos.of(level.dimension(), pos));
    }

    // ---------------------------------------------------------------------------------------------
    // Pose
    // ---------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null || player instanceof FakePlayer) {
            return null;
        }
        if (context.getLevel() instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
            String refusal = placeRefusal(serverPlayer, level, context.getItemInHand());
            if (refusal != null) {
                serverPlayer.displayClientMessage(Component.translatable(MESSAGE + refusal), true);
                serverPlayer.containerMenu.sendAllDataToRemote();
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Pourquoi cette pose est refusée (clé sans préfixe), ou nul : l'équipe, un objet de casino connu, pas de coffre vivant. */
    @Nullable
    static String placeRefusal(ServerPlayer player, ServerLevel level, ItemStack stack) {
        if (!CasinoRules.staff(player)) {
            return "place_denied";
        }
        String name = CasinoVaultItem.casinoOf(stack);
        CasinoAccounts accounts = CasinoAccounts.get(level.getServer());
        if (name == null || !accounts.exists(name)) {
            return "place_unlinked";
        }
        if (hasLive(level.getServer(), name)) {
            return "place_exists";
        }
        return null;
    }

    /** Ce casino a-t-il un coffre vivant ? Chunk non chargé : il compte ; bloc disparu : la note est périmée. */
    public static boolean hasLive(net.minecraft.server.MinecraftServer server, String casino) {
        Optional<GlobalPos> noted = CasinoAccounts.get(server).position(casino);
        if (noted.isEmpty()) {
            return false;
        }
        ServerLevel level = server.getLevel(noted.get().dimension());
        if (level == null) {
            return false;
        }
        BlockPos pos = noted.get().pos();
        return !level.isLoaded(pos) || level.getBlockState(pos).is(CasinoRegistry.VAULT.get());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && placer instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            CasinoAccounts accounts = CasinoAccounts.get(server.getServer());
            Optional<String> casino = accounts.displayName(CasinoVaultItem.casinoOf(stack));
            if (casino.isPresent() && server.getBlockEntity(pos) instanceof CasinoVaultBlockEntity be) {
                be.setCasino(casino.get());
                accounts.setPosition(casino.get(), GlobalPos.of(server.dimension(), pos));
                accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(), player.getUUID(),
                        player.getGameProfile().getName(), CasinoLedger.Kind.PLACED, 0L, pos.toShortString()));
                LOGGER.info("Casino : {} a pose le coffre de {} en {}", player.getGameProfile().getName(),
                        casino.get(), pos.toShortString());
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait
    // ---------------------------------------------------------------------------------------------

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof CasinoVaultBlockEntity be) {
            be.setBreaker(player);
            be.setNotedWhenBroken(noted(server, pos).isPresent());
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (!(be instanceof CasinoVaultBlockEntity vault) || vault.casino() == null) {
            return List.of();
        }
        // Seul le coffre noté d'un casino redonne son objet : un bloc copié ou posé sans lien ne donne rien. Cassé par un
        // joueur, le bloc est déjà retiré (emplacement effacé) quand le butin tombe : le drapeau de playerWillDestroy en
        // témoigne ; par Level.destroyBlock (ou un essai), l'emplacement est encore noté.
        boolean noted = vault.notedWhenBroken();
        if (!noted) {
            net.minecraft.world.phys.Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
            noted = origin != null && noted(params.getLevel(), BlockPos.containing(origin))
                    .filter(name -> name.equalsIgnoreCase(vault.casino())).isPresent();
        }
        return noted ? List.of(CasinoVaultItem.of(vault.casino())) : List.of();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            Optional<String> casino = noted(server, pos);
            if (casino.isPresent()) {
                CasinoAccounts accounts = CasinoAccounts.get(server.getServer());
                accounts.clearPosition(casino.get(), GlobalPos.of(server.dimension(), pos));
                Player breaker = level.getBlockEntity(pos) instanceof CasinoVaultBlockEntity be ? be.breaker() : null;
                String name = breaker == null ? "" : breaker.getGameProfile().getName();
                accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(),
                        breaker == null ? null : breaker.getUUID(), name, CasinoLedger.Kind.REMOVED, 0L,
                        pos.toShortString()));
                LOGGER.info("Casino : coffre de {} retire de {} par {}", casino.get(), pos.toShortString(),
                        breaker == null ? "le jeu" : name);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    // ---------------------------------------------------------------------------------------------
    // Ouverture et sélection
    // ---------------------------------------------------------------------------------------------

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (serverPlayer.isShiftKeyDown() && CasinoRules.staff(serverPlayer)) {
                select(serverPlayer, pos);
            } else {
                open(serverPlayer, pos);
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Accroupi + clic droit : l'équipe retient ce coffre. @return vrai si retenu */
    public static boolean select(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        Optional<String> casino = noted(level, pos);
        if (casino.isEmpty() || !CasinoRules.staff(player)) {
            player.displayClientMessage(Component.translatable(MESSAGE + "not_the_vault"), true);
            return false;
        }
        CasinoSelection.select(player.getUUID(), casino.get());
        player.displayClientMessage(Component.translatable(MESSAGE + "selected", casino.get()), true);
        return true;
    }

    /** Ouvre l'écran du coffre en {@code pos} si le joueur y a droit et si c'est bien le coffre noté du casino. */
    public static boolean open(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(pos).is(CasinoRegistry.VAULT.get())) {
            return false;
        }
        Optional<String> casino = noted(level, pos);
        if (casino.isEmpty()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "not_the_vault"), true);
            return false;
        }
        if (!CasinoRules.mayOpen(player, casino.get())) {
            player.displayClientMessage(Component.translatable(MESSAGE + "open_denied"), true);
            return false;
        }
        CasinoAccounts accounts = CasinoAccounts.get(level.getServer());
        String name = casino.get();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new CasinoVaultMenu(id, inventory, pos, name, accounts),
                        Component.literal(name)),
                buf -> buf.writeBlockPos(pos));
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Casse
    // ---------------------------------------------------------------------------------------------

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return CasinoRules.moveProgress(player, state, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            tellWhyNot(serverPlayer);
        }
    }

    private static void tellWhyNot(ServerPlayer player) {
        String why = CasinoRules.moveRefusal(player);
        if (why != null) {
            player.displayClientMessage(Component.translatable(MESSAGE + why), true);
        }
    }

    /** Filet de sécurité : un bris qui n'est pas permis est annulé, créatif compris. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof CasinoVaultBlock) || !(event.getLevel() instanceof ServerLevel)) {
            return;
        }
        if (CasinoRules.moveRefusal(event.getPlayer()) != null) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                tellWhyNot(player);
            }
        }
    }
}
