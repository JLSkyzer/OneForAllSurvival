package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.casino.blackjack.BlackjackMenu;
import dev.oneforallsurvival.casino.dice.DiceMenu;
import dev.oneforallsurvival.casino.fairness.FairReport;
import dev.oneforallsurvival.casino.fairness.RiggingPackets;
import dev.oneforallsurvival.casino.roulette.RouletteMenu;
import dev.oneforallsurvival.casino.slots.SlotMenu;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'onglet caché des quatre jeux (feature 122) et l'ouverture des rapports (feature 123). Le bouton de l'onglet est posé
 * invisible sur chaque écran de jeu ; il n'apparaît que si le serveur répond au gérant : un autre joueur ne voit rien.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class FairClient {

    public static final int TAB_WIDTH = 56;

    @Nullable
    private static Button tab;
    @Nullable
    private static BlockPos tabPos;
    @Nullable
    private static RiggingPackets.State last;

    private FairClient() {}

    @Nullable
    private static BlockPos gamePos(AbstractContainerMenu menu) {
        if (menu instanceof RouletteMenu m) {
            return m.pos();
        }
        if (menu instanceof BlackjackMenu m) {
            return m.pos();
        }
        if (menu instanceof SlotMenu m) {
            return m.pos();
        }
        return menu instanceof DiceMenu m ? m.pos() : null;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        BlockPos pos = gamePos(screen.getMenu());
        if (pos == null) {
            return;
        }
        int x = Math.min(screen.getGuiLeft() + screen.getXSize() + 2, screen.width - TAB_WIDTH - 1);
        int y = screen.getGuiTop() + 4;
        Button button = Button.builder(Component.translatable("gui.oneforallsurvival.casino.fair.tab"),
                b -> open(screen)).bounds(x, y, TAB_WIDTH, 16).build();
        button.visible = last != null && last.pos().equals(pos);
        tab = button;
        tabPos = pos;
        event.addListener(button);
        BenchNetwork.CHANNEL.sendToServer(new RiggingPackets.Query(pos));
    }

    private static void open(Screen parent) {
        if (last != null) {
            Minecraft.getInstance().setScreen(new RiggingScreen(parent, last));
        }
    }

    /** Le réglage du jeu, envoyé aux seuls gérants. */
    public static void state(RiggingPackets.State state) {
        last = state;
        if (tab != null && state.pos().equals(tabPos)) {
            tab.visible = true;
        }
        if (Minecraft.getInstance().screen instanceof RiggingScreen screen) {
            screen.update(state);
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        // En passant à l'onglet aussi : au retour, l'écran du jeu redemande le réglage.
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen && gamePos(screen.getMenu()) != null) {
            last = null;
            tab = null;
        }
    }

    public static void report(RiggingPackets.Report packet) {
        FairReport report = FairReport.fromTag(packet.report());
        if (report != null) {
            Minecraft.getInstance().setScreen(new FairReportScreen(report, packet.canSeal()));
        }
    }
}
