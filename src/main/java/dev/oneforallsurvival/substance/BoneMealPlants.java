package dev.oneforallsurvival.substance;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * La poudre d'os sur un bloc d'herbe (feature 129) : Minecraft fait pousser ses herbes et ses fleurs comme d'habitude,
 * puis chaque plante qui vient de pousser a une chance de devenir un plant sauvage de tabac, sinon d'herbe-songe.
 */
public final class BoneMealPlants {

    /** Jusqu'où la poudre d'os fait pousser autour du bloc visé (parcours de {@code GrassBlock}). */
    private static final int REACH = 7;
    private static final int REACH_Y = 4;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onBoneMeal(BonemealEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getResult() != Event.Result.DEFAULT
                || !event.getBlock().is(Blocks.GRASS_BLOCK)
                || !(event.getBlock().getBlock() instanceof BonemealableBlock grass)) {
            return;
        }
        BlockPos center = event.getPos();
        if (!grass.isValidBonemealTarget(level, center, event.getBlock(), false)) {
            return;
        }
        grow(level, center, grass, event.getBlock(), level.random, SubstanceConfig.wildTobaccoChance(),
                SubstanceConfig.wildDreamherbChance());
        // ALLOW : la poudre d'os est consommée et ses particules jouées, sans seconde pousse de Minecraft.
        event.setResult(Event.Result.ALLOW);
    }

    /** Fait la pousse de Minecraft puis change certaines des plantes nouvelles en plants sauvages. */
    public static void grow(ServerLevel level, BlockPos center, BonemealableBlock grass, BlockState state,
            RandomSource random, double tobaccoChance, double dreamherbChance) {
        List<BlockPos> empty = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-REACH, -REACH_Y, -REACH),
                center.offset(REACH, REACH_Y, REACH))) {
            if (level.getBlockState(pos).isAir()) {
                empty.add(pos.immutable());
            }
        }
        grass.performBonemeal(level, random, center, state);
        for (BlockPos pos : empty) {
            BlockState grown = level.getBlockState(pos);
            // Les plantes hautes (deux blocs) restent : leur moitié orpheline tomberait.
            if (!(grown.getBlock() instanceof BushBlock) || grown.getBlock() instanceof DoublePlantBlock) {
                continue;
            }
            if (random.nextDouble() < tobaccoChance) {
                level.setBlock(pos, SubstanceRegistry.WILD_TOBACCO.get().defaultBlockState(), 3);
            } else if (random.nextDouble() < dreamherbChance) {
                level.setBlock(pos, SubstanceRegistry.WILD_DREAMHERB.get().defaultBlockState(), 3);
            }
        }
    }
}
