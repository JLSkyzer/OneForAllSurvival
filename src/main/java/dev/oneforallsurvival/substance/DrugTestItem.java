package dev.oneforallsurvival.substance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** L'éthylotest et le test salivaire : un clic droit sur un joueur. Ils se gardent. */
public final class DrugTestItem extends Item {

    private final DrugTestKind kind;

    public DrugTestItem(Properties properties, DrugTestKind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer police && target instanceof ServerPlayer person) {
            DrugTests.test(police, person, kind);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
