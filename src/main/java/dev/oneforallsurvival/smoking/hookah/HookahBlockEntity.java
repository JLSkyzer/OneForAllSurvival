package dev.oneforallsurvival.smoking.hookah;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Ce que garde une chicha : sa couleur et sa charge, enregistrées avec le bloc et rendues avec lui ; et, le temps de la
 * partie seulement, qui tient chaque tuyau (envoyé aux joueurs proches, qui en dessinent le fil).
 */
public final class HookahBlockEntity extends BlockEntity {

    private static final String COLOR = "color";
    private static final String TOBACCO = "tobacco";
    private static final String CHARCOAL = "charcoal";
    private static final String PUFFS = "puffs";
    private static final String HOLDER = "holder_";
    private static final String DRAWS = "draws_";

    @Nullable
    private DyeColor color;
    private HookahCharge charge = HookahCharge.EMPTY;
    private final UUID[] holders;
    private final boolean[] drawing;

    public HookahBlockEntity(BlockPos pos, BlockState state) {
        super(HookahRegistry.BLOCK_ENTITY.get(), pos, state);
        int hoses = state.getBlock() instanceof HookahBlock block ? block.kind().hoses() : 1;
        this.holders = new UUID[hoses];
        this.drawing = new boolean[hoses];
    }

    public HookahKind kind() {
        return getBlockState().getBlock() instanceof HookahBlock block ? block.kind() : HookahKind.SINGLE;
    }

    @Nullable
    public DyeColor color() {
        return color;
    }

    public HookahCharge charge() {
        return charge;
    }

    public int hoses() {
        return holders.length;
    }

    @Nullable
    public UUID holder(int outlet) {
        return holders[outlet];
    }

    public boolean drawing(int outlet) {
        return drawing[outlet];
    }

    public void setColor(DyeColor dye) {
        color = dye;
        refresh();
    }

    public void setCharge(HookahCharge next) {
        charge = next;
        refresh();
    }

    void setHolder(int outlet, @Nullable UUID player) {
        holders[outlet] = player;
        if (player == null) {
            drawing[outlet] = false;
        }
        refresh();
    }

    void setDrawing(int outlet, boolean value) {
        if (drawing[outlet] != value) {
            drawing[outlet] = value;
            refresh();
        }
    }

    /** Met l'apparence du bloc d'accord avec son contenu, puis l'envoie aux joueurs proches. */
    public void refresh() {
        if (level == null || level.isClientSide || isRemoved()) {
            return;
        }
        setChanged();
        BlockState state = level.getBlockState(worldPosition);
        if (!(state.getBlock() instanceof HookahBlock)) {
            return;
        }
        boolean anyDrawing = false;
        for (int i = 0; i < holders.length; i++) {
            state = state.setValue(HookahBlock.taken(i), holders[i] != null);
            anyDrawing |= drawing[i];
        }
        state = state.setValue(HookahBlock.LIT, charge.lit()).setValue(HookahBlock.DRAWING, anyDrawing && charge.lit());
        level.setBlock(worldPosition, state, Block.UPDATE_CLIENTS);
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, HookahBlockEntity hookah) {
        // Après un redémarrage, le bloc peut encore montrer un tuyau pris que plus personne ne tient.
        for (int i = 0; i < hookah.holders.length; i++) {
            if (hookah.holders[i] == null && state.getValue(HookahBlock.taken(i))) {
                hookah.refresh();
                return;
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeContent(tag);
    }

    private void writeContent(CompoundTag tag) {
        if (color != null) {
            tag.putString(COLOR, color.getName());
        }
        if (!charge.empty()) {
            tag.putInt(TOBACCO, charge.tobacco());
            tag.putBoolean(CHARCOAL, charge.charcoal());
            tag.putInt(PUFFS, charge.puffs());
        }
    }

    /** L'objet rendu à la casse : il se repose avec sa couleur et son contenu. */
    void saveToDrop(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        writeContent(tag);
        if (!tag.isEmpty()) {
            stack.addTagElement("BlockEntityTag", tag);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        color = DyeColor.byName(tag.getString(COLOR), null);
        charge = HookahCharge.read(kind(), tag.getInt(TOBACCO), tag.getBoolean(CHARCOAL), tag.getInt(PUFFS));
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        writeContent(tag);
        for (int i = 0; i < holders.length; i++) {
            if (holders[i] != null) {
                tag.putUUID(HOLDER + i, holders[i]);
                tag.putBoolean(DRAWS + i, drawing[i]);
            }
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        DyeColor before = color;
        load(tag);
        for (int i = 0; i < holders.length; i++) {
            holders[i] = tag.hasUUID(HOLDER + i) ? tag.getUUID(HOLDER + i) : null;
            drawing[i] = tag.getBoolean(DRAWS + i);
        }
        // La couleur vit dans le bloc-entité : sans ce rappel, le jeu ne redessinerait pas le bloc.
        if (before != color && level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        handleUpdateTag(tag == null ? new CompoundTag() : tag);
    }

    /** Le fil part jusqu'à plus de 4 blocs du bloc : sa boîte de dessin le couvre. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(5.0D);
    }
}
