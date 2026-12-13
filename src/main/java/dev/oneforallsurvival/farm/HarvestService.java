package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;

/**
 * La récolte en zone : seules les cultures mûres, le butin de leur table de butin avec l'outil (la fortune
 * s'applique), la replantation avec une graine prise dans ce butin, et les protections du serveur respectées (le même
 * évènement qu'une casse à la main).
 */
public final class HarvestService {

    /** Cultures prises en charge sans être des {@code CropBlock} : cacao, verrues, baies. */
    public static final TagKey<Block> HARVESTABLE = tag("sickle_harvestable");
    /** Vivaces : le plant reste, seul son âge revient en arrière. */
    public static final TagKey<Block> PERENNIAL = tag("sickle_perennial");
    /** Grappes posées sur un pied (le riz) : on les retire, le pied repousse seul. */
    public static final TagKey<Block> NO_REPLANT = tag("sickle_no_replant");

    private HarvestService() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, new ResourceLocation("oneforallsurvival", name));
    }

    /** La propriété d'âge, lue sous son nom commun ; les cultures de Farmer's Delight la nomment aussi « age ». */
    private static Optional<IntegerProperty> age(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty integer && property.getName().equals("age")) {
                return Optional.of(integer);
            }
        }
        return Optional.empty();
    }

    public static boolean supported(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.is(HARVESTABLE) && age(state).isPresent();
    }

    public static boolean mature(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (!state.is(HARVESTABLE)) {
            return false;
        }
        return age(state).map(a -> state.getValue(a) >= a.getPossibleValues().stream().mapToInt(Integer::intValue)
                .max().orElse(Integer.MAX_VALUE)).orElse(false);
    }

    /**
     * La case visée est-elle une culture, ou le pied d'une grappe ? Sinon l'outil laisse le clic à son cours (un
     * coffre s'ouvre, une porte aussi).
     */
    public static boolean aims(net.minecraft.world.level.Level level, BlockPos pos) {
        return supported(level.getBlockState(pos)) || level.getBlockState(pos.above()).is(NO_REPLANT);
    }

    /** Les cases mûres de la zone, sans rien toucher (les grappes de riz se cherchent une case plus haut). */
    public static List<BlockPos> ripe(net.minecraft.world.level.Level level, BlockPos center, int radius) {
        List<BlockPos> cases = new ArrayList<>();
        for (int[] d : HarvestRules.square(radius)) {
            BlockPos pos = center.offset(d[0], 0, d[1]);
            if (mature(level.getBlockState(pos))) {
                cases.add(pos);
            } else if (level.getBlockState(pos.above()).is(NO_REPLANT) && mature(level.getBlockState(pos.above()))) {
                cases.add(pos.above());
            }
        }
        return cases;
    }

    /** Récolte la zone ; rend le nombre de cases récoltées. */
    public static int harvest(ServerPlayer player, BlockPos center, ItemStack tool, int radius) {
        ServerLevel level = player.serverLevel();
        boolean bonus = !(player instanceof FakePlayer)
                && RoleGate.isFarmer(RoleSavedData.get(level.getServer()).book(), player.getUUID());
        int done = 0;
        for (BlockPos pos : ripe(level, center, radius)) {
            if (one(player, level, pos, tool, bonus)) {
                done++;
            }
        }
        return done;
    }

    private static boolean one(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack tool, boolean bonus) {
        BlockState state = level.getBlockState(pos);
        if (!mature(state) || !level.mayInteract(player, pos)
                || ForgeHooks.onBlockBreakEvent(level, player.gameMode.getGameModeForPlayer(), player, pos) == -1) {
            return false;
        }
        Item seed = state.getBlock().getCloneItemStack(level, pos, state).getItem();
        BlockEntity entity = level.getBlockEntity(pos);
        List<ItemStack> drops = new ArrayList<>(Block.getDrops(state, level, pos, entity, player, tool));
        if (bonus && level.random.nextDouble() < FarmConfig.farmerBonusChance()) {
            drops.stream().filter(s -> !s.isEmpty() && !s.is(seed)).findFirst()
                    .or(() -> drops.stream().filter(s -> !s.isEmpty()).findFirst())
                    .map(s -> s.copyWithCount(1)).ifPresent(drops::add);
        }
        level.levelEvent(2001, pos, Block.getId(state));
        replant(level, pos, state, seed, drops);
        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) {
                Block.popResource(level, pos, drop);
            }
        }
        return true;
    }

    private static void replant(ServerLevel level, BlockPos pos, BlockState state, Item seed, List<ItemStack> drops) {
        Optional<IntegerProperty> age = age(state);
        if (state.is(NO_REPLANT) || age.isEmpty()) {
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
            return;
        }
        int min = age.get().getPossibleValues().stream().mapToInt(Integer::intValue).min().orElse(0);
        if (state.is(PERENNIAL)) {
            // Le plant reste : la graine tombée à côté du fruit ne sert à rien, on la retire ; un fruit qui est sa
            // propre graine (les baies) n'est pas touché.
            if (drops.stream().anyMatch(s -> !s.isEmpty() && !s.is(seed))) {
                takeOne(drops, seed);
            }
            int back = HarvestRules.perennialAge(state.getBlock() instanceof SweetBerryBushBlock, min);
            level.setBlock(pos, state.setValue(age.get(), back), Block.UPDATE_ALL);
        } else if (takeOne(drops, seed)) {
            level.setBlock(pos, state.setValue(age.get(), min), Block.UPDATE_ALL);
        } else {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static boolean takeOne(List<ItemStack> drops, Item item) {
        for (ItemStack drop : drops) {
            if (!drop.isEmpty() && drop.is(item)) {
                drop.shrink(1);
                return true;
            }
        }
        return false;
    }
}
