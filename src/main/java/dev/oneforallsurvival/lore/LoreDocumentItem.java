package dev.oneforallsurvival.lore;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * L'objet du document {@link #document()} : clic droit (dans le vide, ou sur un bloc que le clic n'utilise pas) = lire la
 * page, sans la poser ; accroupi + clic droit sur une surface = poser le bloc du même document. Un document trouvé dans
 * un coffre se lit donc en main. Le nom de l'objet est celui du bloc (« MAT-001 — titre », fichiers de langue).
 */
public final class LoreDocumentItem extends BlockItem {

    private final LoreDocument document;

    public LoreDocumentItem(LoreDocumentBlock block, Properties properties) {
        super(block, properties);
        this.document = block.document();
    }

    public LoreDocument document() {
        return document;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player joueur = context.getPlayer();
        if (joueur != null && joueur.isSecondaryUseActive()) {
            return super.useOn(context);
        }
        return lire(context.getLevel(), joueur);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pile = player.getItemInHand(hand);
        InteractionResult resultat = lire(level, player);
        return new InteractionResultHolder<>(resultat, pile);
    }

    private InteractionResult lire(Level level, @Nullable Player joueur) {
        if (!level.isClientSide && joueur instanceof ServerPlayer serveur) {
            LoreNetwork.openDocument(serveur, document.id());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack pile, @Nullable Level level, List<Component> lignes, TooltipFlag drapeau) {
        lignes.add(Component.translatable("tooltip.oneforallsurvival.lore.read").withStyle(ChatFormatting.GRAY));
        lignes.add(Component.translatable("tooltip.oneforallsurvival.lore.place").withStyle(ChatFormatting.DARK_GRAY));
    }
}
