package dev.oneforallsurvival.police.poster;

import dev.oneforallsurvival.police.PoliceRegistry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Une affiche : la copie de son affaire, que le client dessine. La vérité est dans {@link PosterCases} ; la copie est
 * reprise au chargement et à la clôture.
 */
public class WantedPosterBlockEntity extends BlockEntity {

    @Nullable
    private PosterCases.Case shown;

    public WantedPosterBlockEntity(BlockPos pos, BlockState state) {
        super(PoliceRegistry.WANTED_POSTER_BE.get(), pos, state);
    }

    @Nullable
    public PosterCases.Case shown() {
        return shown;
    }

    /** Montre cette affaire, au client aussi, et passe le bloc à son état. */
    void show(PosterCases.Case one) {
        shown = one;
        setChanged();
        if (level instanceof ServerLevel server) {
            BlockState state = getBlockState().setValue(WantedPosterBlock.CLOSED, one.closed());
            server.setBlock(worldPosition, state, 3);
            server.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    /** L'affaire a pu être close pendant que ce morceau dormait. */
    public void refresh() {
        if (level instanceof ServerLevel server && shown != null) {
            PosterCases.Case now = PosterCases.get(server.getServer()).byNumber(shown.number());
            if (now != null && !now.equals(shown)) {
                show(now);
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            // Après le chargement : changer un bloc pendant qu'il se charge bloquerait le serveur.
            server.getServer().tell(new net.minecraft.server.TickTask(server.getServer().getTickCount(), () -> {
                if (!isRemoved() && server.isLoaded(worldPosition)) {
                    refresh();
                }
            }));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (shown != null) {
            PosterCases.write(tag, shown);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        shown = tag.contains("number") ? PosterCases.read(tag) : null;
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
