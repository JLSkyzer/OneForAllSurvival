package dev.oneforallsurvival.casino;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Ce que le bloc retient : le nom de son casino. Le contenu vit dans {@link CasinoAccounts}. Le joueur qui casse est transitoire. */
public final class CasinoVaultBlockEntity extends BlockEntity {

    private static final String TAG_CASINO = "Casino";

    @Nullable
    private String casino;
    @Nullable
    private Player breaker;
    private boolean notedWhenBroken;

    public CasinoVaultBlockEntity(BlockPos pos, BlockState state) {
        super(CasinoRegistry.VAULT_BE.get(), pos, state);
    }

    @Nullable
    public String casino() {
        return casino;
    }

    public void setCasino(@Nullable String casino) {
        this.casino = casino;
        setChanged();
    }

    void setBreaker(@Nullable Player player) {
        this.breaker = player;
    }

    @Nullable
    Player breaker() {
        return breaker;
    }

    void setNotedWhenBroken(boolean noted) {
        this.notedWhenBroken = noted;
    }

    boolean notedWhenBroken() {
        return notedWhenBroken;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (casino != null) {
            tag.putString(TAG_CASINO, casino);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        casino = tag.contains(TAG_CASINO) ? tag.getString(TAG_CASINO) : null;
    }
}
