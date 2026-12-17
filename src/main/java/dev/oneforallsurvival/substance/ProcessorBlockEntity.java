package dev.oneforallsurvival.substance;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * L'alambic et le labo (features 133 et 135), sans écran : un clic droit avec un ingrédient le verse, la main vide lit
 * où on en est ou reprend le produit, accroupi main vide reprend les ingrédients. Le travail part dès que la recette est
 * complète. L'alambic ne travaille qu'avec de la chaleur : un feu en dessous, ou un charbon mis dans son foyer (un par
 * fournée).
 */
public final class ProcessorBlockEntity extends BlockEntity {

    private final List<ItemStack> contents = new ArrayList<>();
    private ItemStack output = ItemStack.EMPTY;
    private int progress;
    private int total;
    /** Un charbon qui chauffe la fournée en cours (alambic). */
    private boolean fuelled;

    public ProcessorBlockEntity(BlockPos pos, BlockState state) {
        super(SubstanceRegistry.PROCESSOR_BE.get(), pos, state);
    }

    public ProcessingStation station() {
        return getBlockState().getBlock() instanceof ProcessorBlock block ? block.station() : ProcessingStation.STILL;
    }

    public ItemStack output() {
        return output;
    }

    public int progress() {
        return progress;
    }

    public int total() {
        return total;
    }

    public List<ItemStack> contents() {
        return contents;
    }

    private List<ProcessingRecipe> recipes() {
        return level.getRecipeManager().getAllRecipesFor(SubstanceRegistry.PROCESSING_TYPE.get()).stream()
                .filter(r -> r.station() == station()).toList();
    }

    private int have(ProcessingRecipe.Entry entry) {
        return contents.stream().filter(entry::accepts).mapToInt(ItemStack::getCount).sum();
    }

    /** Vrai si tout ce qui est déjà versé entre dans cette recette. */
    private boolean compatible(ProcessingRecipe recipe) {
        return contents.stream().allMatch(s -> recipe.entries().stream().anyMatch(e -> e.accepts(s)));
    }

    @Nullable
    private ProcessingRecipe complete() {
        if (contents.isEmpty()) {
            return null;
        }
        for (ProcessingRecipe recipe : recipes()) {
            if (compatible(recipe) && recipe.entries().stream().allMatch(e -> have(e) >= e.count())) {
                return recipe;
            }
        }
        return null;
    }

    /** Verse de la pile tenue ce qu'une recette attend encore. Vrai si quelque chose a été pris. */
    private boolean pour(ServerPlayer player, ItemStack held) {
        for (ProcessingRecipe recipe : recipes()) {
            if (!compatible(recipe)) {
                continue;
            }
            for (ProcessingRecipe.Entry entry : recipe.entries()) {
                int missing = entry.count() - have(entry);
                if (missing <= 0 || !entry.accepts(held)) {
                    continue;
                }
                int taken = Math.min(missing, held.getCount());
                contents.add(held.copyWithCount(taken));
                if (!player.getAbilities().instabuild) {
                    held.shrink(taken);
                }
                return true;
            }
        }
        return false;
    }

    /** Le clic droit d'un joueur. */
    public void use(ServerPlayer player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            if (!output.isEmpty()) {
                player.setItemInHand(hand, output);
                output = ItemStack.EMPTY;
                changed();
            } else if (player.isShiftKeyDown() && progress == 0 && !contents.isEmpty()) {
                contents.forEach(stack -> give(player, stack));
                contents.clear();
                changed();
            } else {
                player.displayClientMessage(status(), true);
            }
            return;
        }
        if (station() == ProcessingStation.STILL && held.is(ItemTags.COALS)) {
            if (fuelled) {
                player.displayClientMessage(Component.translatable("message.oneforallsurvival.processor.fuelled"), true);
                return;
            }
            fuelled = true;
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.6F, 1.0F);
            changed();
            player.displayClientMessage(status(), true);
            return;
        }
        if (progress > 0 || !output.isEmpty()) {
            player.displayClientMessage(status(), true);
            return;
        }
        if (pour(player, held)) {
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.7F, 0.9F);
            changed();
            player.displayClientMessage(status(), true);
        } else {
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.processor.refused"), true);
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private boolean heated() {
        if (station() != ProcessingStation.STILL || fuelled) {
            return true;
        }
        BlockState below = level.getBlockState(worldPosition.below());
        return below.is(net.minecraft.tags.BlockTags.FIRE) || CampfireBlock.isLitCampfire(below);
    }

    /** Où on en est, en une ligne. */
    public Component status() {
        String key = "message.oneforallsurvival.processor." + station().key() + ".";
        if (!output.isEmpty()) {
            return Component.translatable("message.oneforallsurvival.processor.ready", output.getHoverName());
        }
        if (progress > 0) {
            if (!heated()) {
                return Component.translatable("message.oneforallsurvival.processor.cold");
            }
            return Component.translatable(key + "working", (total - progress + 19) / 20);
        }
        if (contents.isEmpty()) {
            return Component.translatable(key + "empty");
        }
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        for (int i = 0; i < contents.size(); i++) {
            if (i > 0) {
                list.append(", ");
            }
            list.append(contents.get(i).getCount() + " x ").append(contents.get(i).getHoverName());
        }
        return Component.translatable("message.oneforallsurvival.processor.holds", list);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, ProcessorBlockEntity be) {
        ProcessingRecipe recipe = be.output.isEmpty() ? be.complete() : null;
        boolean working = recipe != null && be.heated();
        if (working) {
            be.total = recipe.ticks();
            be.progress++;
            be.setChanged();
            if (be.progress >= recipe.ticks()) {
                be.finish(recipe);
            } else if (level.getGameTime() % 40 == 0) {
                level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4F, 0.8F);
            }
        }
        if (state.getValue(ProcessorBlock.LIT) != working) {
            level.setBlock(pos, state.setValue(ProcessorBlock.LIT, working), 3);
        }
    }

    private void finish(ProcessingRecipe recipe) {
        for (ProcessingRecipe.Entry entry : recipe.entries()) {
            int due = entry.count();
            for (ItemStack stack : contents) {
                if (due > 0 && entry.accepts(stack)) {
                    int used = Math.min(due, stack.getCount());
                    stack.shrink(used);
                    due -= used;
                }
            }
        }
        contents.removeIf(ItemStack::isEmpty);
        output = recipe.result();
        progress = 0;
        total = 0;
        fuelled = false;
        changed();
    }

    /** Le bloc disparaît : ce qu'il contient tombe. */
    void dropContents() {
        contents.forEach(s -> Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                worldPosition.getZ(), s));
        if (!output.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), output);
        }
        contents.clear();
        output = ItemStack.EMPTY;
    }

    private void changed() {
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        contents.forEach(s -> list.add(s.save(new CompoundTag())));
        tag.put("contents", list);
        tag.put("output", output.save(new CompoundTag()));
        tag.putInt("progress", progress);
        tag.putInt("total", total);
        tag.putBoolean("fuelled", fuelled);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        contents.clear();
        for (Tag entry : tag.getList("contents", Tag.TAG_COMPOUND)) {
            ItemStack stack = ItemStack.of((CompoundTag) entry);
            if (!stack.isEmpty()) {
                contents.add(stack);
            }
        }
        output = ItemStack.of(tag.getCompound("output"));
        progress = tag.getInt("progress");
        total = tag.getInt("total");
        fuelled = tag.getBoolean("fuelled");
    }
}
