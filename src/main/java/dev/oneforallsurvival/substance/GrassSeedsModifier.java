package dev.oneforallsurvival.substance;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

/**
 * Les graines dans l'herbe (feature 129) : casser de l'herbe ou de la grande herbe peut donner une graine de tabac ou
 * d'herbe-songe, en plus de ce que donne la table de Minecraft, qui n'est pas touchée. Rien à la cisaille (elle prend
 * l'herbe elle-même). La grande herbe n'a qu'un tirage pour ses deux moitiés.
 */
public final class GrassSeedsModifier extends LootModifier {

    public static final Codec<GrassSeedsModifier> CODEC = RecordCodecBuilder.create(
            instance -> codecStart(instance).apply(instance, GrassSeedsModifier::new));

    public GrassSeedsModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        BlockState state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
        if (state == null || !(state.is(Blocks.GRASS) || state.is(Blocks.TALL_GRASS))) {
            return loot;
        }
        ItemStack tool = context.getParamOrNull(LootContextParams.TOOL);
        if (tool != null && tool.is(Items.SHEARS)) {
            return loot;
        }
        if (state.is(Blocks.TALL_GRASS) && !otherHalfPresent(state, context)) {
            return loot;
        }
        if (context.getRandom().nextDouble() < SubstanceConfig.tobaccoSeedChance()) {
            loot.add(new ItemStack(SubstanceRegistry.TOBACCO_SEEDS.get()));
        }
        if (context.getRandom().nextDouble() < SubstanceConfig.dreamSeedChance()) {
            loot.add(new ItemStack(SubstanceRegistry.DREAMHERB_SEEDS.get()));
        }
        return loot;
    }

    /** La même règle que la table de la grande herbe : sa moitié voisine est encore là. */
    private static boolean otherHalfPresent(BlockState state, LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) {
            return false;
        }
        DoubleBlockHalf half = state.getValue(DoublePlantBlock.HALF);
        BlockPos pos = BlockPos.containing(origin);
        BlockState other = context.getLevel().getBlockState(half == DoubleBlockHalf.LOWER ? pos.above() : pos.below());
        return other.is(Blocks.TALL_GRASS) && other.getValue(DoublePlantBlock.HALF) != half;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
