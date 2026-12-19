package dev.oneforallsurvival.lore;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * L'identifiant du document que porte un bloc posé (NBT {@code "document"}), synchronisé au client. Un identifiant que le
 * catalogue ne connaît plus est gardé tel quel : le bloc indique alors « document introuvable ».
 */
public final class LoreDocumentBlockEntity extends BlockEntity {

    static final String TAG_DOCUMENT = "document";

    private String documentId = "";

    public LoreDocumentBlockEntity(BlockPos pos, BlockState state) {
        super(LoreRegistry.DOCUMENT_BE.get(), pos, state);
    }

    public String documentId() {
        return documentId;
    }

    public void setDocumentId(String id) {
        this.documentId = id == null ? "" : id;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString(TAG_DOCUMENT, documentId);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        documentId = tag.getString(TAG_DOCUMENT);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_DOCUMENT, documentId);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
