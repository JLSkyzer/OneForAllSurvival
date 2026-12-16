package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoShopMenu;
import dev.oneforallsurvival.casino.CasinoShopPacket;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.ChipMath;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.economy.CoinMath;
import java.util.EnumMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * L'écran d'échange d'un PNJ du casino : une rangée par valeur de jeton (1, 5, 25) avec un compteur, le total en jetons
 * et en pièces, et un bouton « Acheter » (vendeur) ou « Revendre » (racheteur). Chez le racheteur, « Tout mettre » règle
 * chaque compteur sur ce que le joueur porte. Le serveur revalide tout ; le dernier résultat s'affiche sous le total.
 */
public final class CasinoShopScreen extends AbstractContainerScreen<CasinoShopMenu> {

    private static final String GUI = "gui.oneforallsurvival.casino.";
    private static final int W = 204;
    private static final int H = 176;
    private static final int PAD = 8;
    private static final int ROW_Y = 28;
    private static final int ROW_H = 24;

    private final EnumMap<ChipValue, Integer> counts = new EnumMap<>(ChipValue.class);
    private final boolean buyer;

    public CasinoShopScreen(CasinoShopMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
        buyer = menu.kind() == CasinoNpcEntity.BUYER;
        for (ChipValue value : ChipValue.values()) {
            counts.put(value, 0);
        }
    }

    private int held(ChipValue value) {
        Minecraft mc = Minecraft.getInstance();
        int total = 0;
        if (mc.player != null) {
            for (ItemStack stack : mc.player.getInventory().items) {
                if (stack.getItem() == value.item()) {
                    total += stack.getCount();
                }
            }
            for (ItemStack stack : mc.player.getInventory().offhand) {
                if (stack.getItem() == value.item()) {
                    total += stack.getCount();
                }
            }
        }
        return total;
    }

    private void change(ChipValue value, int delta) {
        int max = CasinoConfig.shopMaxPerValue();
        int next = Math.max(0, Math.min(max, counts.get(value) + delta));
        counts.put(value, buyer ? Math.min(next, held(value)) : next);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = PAD;
        titleLabelY = 6;
        int y = topPos + ROW_Y;
        for (ChipValue value : ChipValue.values()) {
            int x = leftPos + 70;
            addRenderableWidget(Button.builder(Component.literal("-"), b -> change(value, hasShiftDown() ? -10 : -1))
                    .bounds(x, y, 16, 16).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> change(value, hasShiftDown() ? 10 : 1))
                    .bounds(x + 52, y, 16, 16).build());
            y += ROW_H;
        }
        int by = topPos + ROW_Y + 3 * ROW_H + 52;
        if (buyer) {
            addRenderableWidget(Button.builder(Component.translatable(GUI + "all"), b -> {
                for (ChipValue value : ChipValue.values()) {
                    counts.put(value, Math.min(CasinoConfig.shopMaxPerValue(), held(value)));
                }
            }).bounds(leftPos + PAD, by, 76, 16).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable(GUI + "clear"), b -> {
                for (ChipValue value : ChipValue.values()) {
                    counts.put(value, 0);
                }
            }).bounds(leftPos + PAD, by, 76, 16).build());
        }
        addRenderableWidget(Button.builder(Component.translatable(GUI + (buyer ? "sell" : "buy")), b -> send())
                .bounds(leftPos + W - PAD - 80, by, 80, 16).build());
    }

    private void send() {
        BenchNetwork.CHANNEL.sendToServer(new CasinoShopPacket(menu.npcId(), counts.get(ChipValue.ONE),
                counts.get(ChipValue.FIVE), counts.get(ChipValue.TWENTY_FIVE)));
        for (ChipValue value : ChipValue.values()) {
            counts.put(value, 0);
        }
    }

    private long units() {
        EnumMap<ChipValue, Long> chips = new EnumMap<>(ChipValue.class);
        counts.forEach((value, n) -> chips.put(value, (long) n));
        return ChipMath.units(chips);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, W, H);
        int y = topPos + ROW_Y;
        for (ChipValue value : ChipValue.values()) {
            BenchTheme.well(g, leftPos + PAD, y - 1, 56, 18);
            g.renderItem(new ItemStack(value.item()), leftPos + PAD + 2, y);
            g.drawString(font, "x" + value.units(), leftPos + PAD + 22, y + 4, BenchTheme.TEXT_DIM, false);
            String n = String.valueOf(counts.get(value));
            g.drawString(font, n, leftPos + 70 + 16 + (36 - font.width(n)) / 2, y + 4, BenchTheme.TEXT, false);
            if (buyer) {
                String have = Component.translatable(GUI + "held", held(value)).getString();
                g.drawString(font, have, leftPos + 70 + 72, y + 4, BenchTheme.TEXT_DIM, false);
            }
            y += ROW_H;
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, BenchTheme.TEXT, false);
        long units = units();
        long price = ChipMath.price(units, CasinoConfig.chipPrice());
        int y = ROW_Y + 3 * ROW_H + 2;
        g.drawString(font, Component.translatable(GUI + "total", units), PAD, y, BenchTheme.TEXT, false);
        g.drawString(font, Component.translatable(GUI + (buyer ? "gain" : "cost"), CoinMath.format(price)), PAD, y + 12,
                BenchTheme.BRASS_LIGHT, false);
        int result = menu.lastResult();
        if (result > 0) {
            CasinoTrade.Result r = CasinoTrade.Result.values()[Math.min(result - 1, CasinoTrade.Result.values().length - 1)];
            // Sur sa propre ligne, à la ligne s'il le faut : jamais sur la rangée des boutons.
            g.drawWordWrap(font, Component.translatable(GUI + "result." + r.name().toLowerCase(java.util.Locale.ROOT)), PAD,
                    y + 26, W - 2 * PAD, r == CasinoTrade.Result.DONE ? BenchTheme.TEXT : BenchTheme.TEXT_DIM);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }
}
