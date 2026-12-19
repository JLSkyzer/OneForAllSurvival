package dev.oneforallsurvival.lore.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.lore.LoreCatalog;
import dev.oneforallsurvival.lore.LoreDocument;
import dev.oneforallsurvival.lore.LoreDocumentBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Quand le réticule vise un document posé, affiche son titre au-dessus de la barre d'action (le titre est lu dans le
 * catalogue depuis l'identifiant synchronisé). Client seulement.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LoreHoverOverlay {

    private LoreHoverOverlay() {}

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("lore_hover", LoreHoverOverlay::render);
    }

    private static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.level == null || minecraft.screen != null
                || !(minecraft.hitResult instanceof BlockHitResult cible) || cible.getType() != HitResult.Type.BLOCK
                || !(minecraft.level.getBlockEntity(cible.getBlockPos()) instanceof LoreDocumentBlockEntity be)) {
            return;
        }
        Component titre = LoreCatalog.get().find(be.documentId()).map(LoreDocument::title).map(Component::literal)
                .map(c -> (Component) c).orElseGet(() -> Component.translatable("message.oneforallsurvival.lore.unknown_document"));
        Font police = minecraft.font;
        graphics.drawCenteredString(police, titre, width / 2, height - 82, 0xFFFFFF);
    }
}
