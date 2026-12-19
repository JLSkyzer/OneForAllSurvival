package dev.oneforallsurvival.lore;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * L'objet unique des documents de lore : l'identifiant est dans le NBT {@code "document"}. Posé, il crée le bloc avec
 * la forme par défaut du document. Son nom est le titre du document (qui commence par l'identifiant).
 */
public final class LoreDocumentItem extends BlockItem {

    public LoreDocumentItem(net.minecraft.world.level.block.Block block, Properties properties) {
        super(block, properties);
    }

    /** La pile du document {@code document}. */
    public static ItemStack stackFor(LoreDocument document) {
        ItemStack pile = new ItemStack(LoreRegistry.DOCUMENT_ITEM.get());
        pile.getOrCreateTag().putString(LoreDocumentBlockEntity.TAG_DOCUMENT, document.id());
        return pile;
    }

    /** L'identifiant porté par la pile, vide s'il n'y en a pas. */
    public static String documentId(ItemStack pile) {
        return pile.hasTag() ? pile.getTag().getString(LoreDocumentBlockEntity.TAG_DOCUMENT) : "";
    }

    @Override
    public Component getName(ItemStack pile) {
        Optional<LoreDocument> document = LoreCatalog.get().find(documentId(pile));
        return document.isPresent() ? Component.literal(document.get().title()) : super.getName(pile);
    }

    @Nullable
    @Override
    protected BlockState getPlacementState(BlockPlaceContext context) {
        BlockState etat = super.getPlacementState(context);
        if (etat == null) {
            return null;
        }
        Optional<LoreDocument> document = LoreCatalog.get().find(documentId(context.getItemInHand()));
        return document.isPresent() ? etat.setValue(LoreDocumentBlock.SHAPE, document.get().shape()) : etat;
    }

    @Override
    protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player, ItemStack pile,
            BlockState state) {
        boolean fait = super.updateCustomBlockEntityTag(pos, level, player, pile, state);
        if (level.getBlockEntity(pos) instanceof LoreDocumentBlockEntity be) {
            be.setDocumentId(documentId(pile));
        }
        return fait;
    }
}
