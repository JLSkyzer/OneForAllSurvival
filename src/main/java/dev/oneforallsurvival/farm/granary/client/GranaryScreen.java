package dev.oneforallsurvival.farm.granary.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.farm.granary.GranaryActionPacket;
import dev.oneforallsurvival.farm.granary.GranaryActionPacket.Action;
import dev.oneforallsurvival.farm.granary.GranaryDataPacket;
import dev.oneforallsurvival.farm.granary.GranaryMarket;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * L'écran du grenier, habillé en grange comme l'établi d'agriculteur : quatre onglets au-dessus du panneau (le stock et
 * ses cases, le registre et sa recopie, les droits de retrait, les achats de la ville). Tout geste part au serveur, qui
 * revérifie et renvoie ce qu'il faut montrer.
 */
public final class GranaryScreen extends AbstractContainerScreen<GranaryMenu> {

    private static final String KEY = "gui.oneforallsurvival.granary.";
    private static final int WIDTH = 200;
    private static final int HEIGHT = 222;
    private static final int TAB_H = 16;
    private static final int ROW = 17;
    /** La mention « retrait réservé » au moment d'un refus. */
    private static final int REFUSED = 0xFFC0392B;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);

    private enum Tab {
        STOCK, LEDGER, RIGHTS, MARKET
    }

    /** Une zone cliquable dessinée à la dernière image. */
    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final BenchStyle style = BenchStyle.FARMER;
    private final List<Hit> hits = new ArrayList<>();
    private Tab tab = Tab.STOCK;
    private int scroll;
    private EditBox nameBox;
    private EditBox priceBox;
    private EditBox quantityBox;

    public GranaryScreen(GranaryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(TAB_H, (height - imageHeight + TAB_H) / 2);
        nameBox = box(leftPos + 8, topPos + HEIGHT - 26, 120, "name");
        priceBox = box(leftPos + 40, topPos + HEIGHT - 26, 50, "price");
        quantityBox = box(leftPos + 96, topPos + HEIGHT - 26, 40, "quantity");
        nameBox.setMaxLength(16);
        priceBox.setMaxLength(7);
        quantityBox.setMaxLength(6);
        priceBox.setFilter(s -> s.matches("\\d*"));
        quantityBox.setFilter(s -> s.matches("\\d*"));
        show(tab);
    }

    private EditBox box(int x, int y, int w, String name) {
        EditBox box = new EditBox(font, x, y, w, 14, Component.translatable(KEY + name));
        box.setHint(Component.translatable(KEY + name));
        addRenderableWidget(box);
        return box;
    }

    private void show(Tab next) {
        tab = next;
        scroll = 0;
        menu.setShowSlots(tab == Tab.STOCK);
        nameBox.visible = false;
        priceBox.visible = false;
        quantityBox.visible = false;
        setFocused(null);
        if (tab != Tab.STOCK) {
            send(Action.DATA, "", 0L, 0);
        }
    }

    private void send(Action action, String text, long value, int count) {
        BenchNetwork.CHANNEL.sendToServer(new GranaryActionPacket(action, text, value, count));
    }

    private GranaryDataPacket data() {
        return GranaryClientData.of(menu.pos());
    }

    @Override
    public void removed() {
        super.removed();
        GranaryClientData.clear();
    }

    // ================================================================================================
    // Dessin
    // ================================================================================================

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        hits.clear();
        tabs(g, mx, my);
        style.plate(g, leftPos, topPos, imageWidth, imageHeight);
        style.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        g.drawString(font, BenchTheme.ellipsize(font, title.getString(), 110), leftPos + 8, topPos + 6,
                style.colors().title(), false);
        GranaryDataPacket data = data();
        switch (tab) {
            case STOCK -> stock(g, mx, my);
            case LEDGER -> ledger(g, mx, my, data);
            case RIGHTS -> rights(g, mx, my, data);
            case MARKET -> market(g, mx, my, data);
        }
    }

    private void tabs(GuiGraphics g, int mx, int my) {
        int w = imageWidth / Tab.values().length;
        for (Tab t : Tab.values()) {
            int x = leftPos + t.ordinal() * w;
            button(g, mx, my, x, topPos - TAB_H + 2, w - 1, TAB_H, Component.translatable(KEY + "tab."
                    + t.name().toLowerCase(Locale.ROOT)).getString(), true, t == tab, () -> show(t));
        }
    }

    private void button(GuiGraphics g, int mx, int my, int x, int y, int w, int h, String label, boolean enabled,
            boolean primary, Runnable action) {
        boolean hover = BenchTheme.inside(mx, my, x, y, w, h);
        style.button(g, font, x, y, w, h, label, hover, enabled, primary);
        if (enabled) {
            hits.add(new Hit(x, y, w, h, action));
        }
    }

    private void stock(GuiGraphics g, int mx, int my) {
        for (Slot slot : menu.slots) {
            style.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        if (menu.pages() > 1) {
            String page = Component.translatable("container.oneforallsurvival.granary.page", menu.page() + 1,
                    menu.pages()).getString();
            int right = leftPos + imageWidth - 8;
            button(g, mx, my, right - 12, topPos + 4, 12, 12, ">", menu.page() + 1 < menu.pages(), false,
                    () -> turn(1));
            g.drawString(font, page, right - 16 - font.width(page), topPos + 6, style.colors().textDim(), false);
            button(g, mx, my, right - 32 - font.width(page), topPos + 4, 12, 12, "<", menu.page() > 0, false,
                    () -> turn(0));
        }
        if (!menu.mayTake()) {
            g.drawString(font, BenchTheme.ellipsize(font, Component.translatable(KEY + "deposit_only").getString(),
                    imageWidth - 16), leftPos + 8, topPos + 128,
                    menu.refusedRecently() ? REFUSED : style.colors().textDim(), false);
        }
    }

    private void turn(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    private void loading(GuiGraphics g) {
        g.drawString(font, Component.translatable(KEY + "loading"), leftPos + 10, topPos + 24,
                style.colors().textDim(), false);
    }

    private static Component itemName(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? Component.literal(id)
                : BuiltInRegistries.ITEM.get(key).getDescription();
    }

    private static ItemStack icon(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? new ItemStack(Items.BARRIER)
                : new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    private void ledger(GuiGraphics g, int mx, int my, GranaryDataPacket data) {
        style.well(g, leftPos + 6, topPos + 18, imageWidth - 12, GranaryDataPacket.LINES_PER_PAGE * ROW + 4);
        if (data == null) {
            loading(g);
            return;
        }
        if (data.lines().isEmpty()) {
            g.drawString(font, Component.translatable(KEY + "ledger.empty"), leftPos + 12, topPos + 26,
                    style.colors().textDim(), false);
        }
        int y = topPos + 20;
        for (GranaryDataPacket.Line line : data.lines()) {
            g.renderItem(icon(line.item()), leftPos + 9, y);
            String who = line.automatic() ? Component.translatable(KEY + "ledger.automatic").getString() : line.name();
            String count = (line.withdraw() ? "-" : "+") + line.count();
            int countColor = line.withdraw() ? style.colors().textBad() : style.colors().textOk();
            int right = leftPos + imageWidth - 10;
            g.drawString(font, count, right - font.width(count), y, countColor, false);
            g.drawString(font, BenchTheme.ellipsize(font, who + " · " + itemName(line.item()).getString(),
                    right - font.width(count) - leftPos - 30), leftPos + 27, y, style.colors().text(), false);
            String when = Component.translatable(KEY + "ledger.when",
                    TIME.format(Instant.ofEpochMilli(line.epochMillis()).atZone(ZoneId.systemDefault())), line.day())
                    .getString();
            g.drawString(font, when, leftPos + 27, y + 8, style.colors().textDim(), false);
            y += ROW;
        }
        int bottom = topPos + HEIGHT - 26;
        button(g, mx, my, leftPos + 6, bottom, 14, 16, "<", data.page() > 0, false,
                () -> send(Action.DATA, "", 0L, data.page() - 1));
        String page = (data.page() + 1) + " / " + data.pages();
        g.drawString(font, page, leftPos + 24, bottom + 4, style.colors().textDim(), false);
        button(g, mx, my, leftPos + 28 + font.width(page), bottom, 14, 16, ">", data.page() + 1 < data.pages(), false,
                () -> send(Action.DATA, "", 0L, data.page() + 1));
        String copy = Component.translatable(KEY + "ledger.copy").getString();
        int w = Math.min(110, font.width(copy) + 12);
        button(g, mx, my, leftPos + imageWidth - 6 - w, bottom, w, 16, copy, data.pages() > 0 && !data.lines().isEmpty(),
                true, () -> send(Action.STATEMENT, "", 0L, data.page()));
    }

    private void rights(GuiGraphics g, int mx, int my, GranaryDataPacket data) {
        if (data == null) {
            loading(g);
            return;
        }
        List<Object> rows = new ArrayList<>();
        rows.add(Component.translatable(KEY + "rights.roles"));
        rows.addAll(data.roles());
        rows.add(Component.translatable(KEY + "rights.named"));
        rows.addAll(data.named());
        if (data.named().isEmpty()) {
            rows.add(Component.translatable(KEY + "rights.nobody"));
        }
        int visible = 10;
        scroll = Math.max(0, Math.min(scroll, rows.size() - visible));
        style.well(g, leftPos + 6, topPos + 18, imageWidth - 12, visible * 16 + 4);
        for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
            Object row = rows.get(scroll + i);
            int y = topPos + 21 + i * 16;
            if (row instanceof GranaryDataPacket.RoleRow role) {
                g.drawString(font, role.label(), leftPos + 14, y + 3, style.colors().text(), false);
                String state = Component.translatable(KEY + (role.allowed() ? "rights.allowed" : "rights.refused"))
                        .getString();
                if (data.canSetRoles()) {
                    button(g, mx, my, leftPos + imageWidth - 72, y, 62, 14, state, true, role.allowed(),
                            () -> send(Action.ROLE, role.id(), role.allowed() ? 0L : 1L, 0));
                } else {
                    g.drawString(font, state, leftPos + imageWidth - 14 - font.width(state), y + 3,
                            role.allowed() ? style.colors().textOk() : style.colors().textDim(), false);
                }
            } else if (row instanceof GranaryDataPacket.Named named) {
                g.drawString(font, named.name(), leftPos + 14, y + 3, style.colors().text(), false);
                if (data.canName()) {
                    button(g, mx, my, leftPos + imageWidth - 26, y, 16, 14, "x", true, false,
                            () -> send(Action.UNNAME, named.id().toString(), 0L, 0));
                }
            } else {
                Component text = (Component) row;
                boolean heading = text.getString().equals(Component.translatable(KEY + "rights.roles").getString())
                        || text.getString().equals(Component.translatable(KEY + "rights.named").getString());
                g.drawString(font, text, leftPos + 10, y + 3,
                        heading ? style.colors().heading() : style.colors().textDim(), false);
            }
        }
        nameBox.visible = data.canName();
        if (data.canName()) {
            button(g, mx, my, leftPos + 134, topPos + HEIGHT - 27, 60, 16,
                    Component.translatable(KEY + "rights.add").getString(), !nameBox.getValue().isBlank(), true, () -> {
                        send(Action.NAME, nameBox.getValue().trim(), 0L, 0);
                        nameBox.setValue("");
                    });
        } else {
            g.drawString(font, BenchTheme.ellipsize(font, Component.translatable(KEY + "rights.read_only").getString(),
                    imageWidth - 16), leftPos + 8, topPos + HEIGHT - 20, style.colors().textDim(), false);
        }
    }

    private void market(GuiGraphics g, int mx, int my, GranaryDataPacket data) {
        if (data == null) {
            loading(g);
            return;
        }
        int visible = data.canPrice() ? 8 : 10;
        scroll = Math.max(0, Math.min(scroll, data.offers().size() - visible));
        style.well(g, leftPos + 6, topPos + 18, imageWidth - 12, visible * ROW + 4);
        if (data.offers().isEmpty()) {
            g.drawString(font, Component.translatable(KEY + "market.empty"), leftPos + 12, topPos + 26,
                    style.colors().textDim(), false);
        }
        for (int i = 0; i < visible && scroll + i < data.offers().size(); i++) {
            GranaryDataPacket.OfferRow offer = data.offers().get(scroll + i);
            int y = topPos + 21 + i * ROW;
            g.renderItem(icon(offer.item()), leftPos + 9, y - 1);
            int right = leftPos + imageWidth - (data.canPrice() ? 26 : 10);
            g.drawString(font, BenchTheme.ellipsize(font, itemName(offer.item()).getString(), right - leftPos - 30),
                    leftPos + 28, y - 1, style.colors().text(), false);
            String terms = Component.translatable(KEY + "market.terms", CoinMath.format(offer.price()),
                    offer.remaining()).getString();
            g.drawString(font, BenchTheme.ellipsize(font, terms, right - leftPos - 30), leftPos + 28, y + 7,
                    offer.remaining() > 0 ? style.colors().textOk() : style.colors().textDim(), false);
            if (data.canPrice()) {
                button(g, mx, my, leftPos + imageWidth - 24, y, 14, 14, "x", true, false,
                        () -> send(Action.REMOVE_OFFER, offer.item(), 0L, 0));
            }
        }
        priceBox.visible = data.canPrice();
        quantityBox.visible = data.canPrice();
        int bottom = topPos + HEIGHT - 26;
        if (data.canPrice()) {
            ItemStack held = minecraft != null && minecraft.player != null ? minecraft.player.getMainHandItem()
                    : ItemStack.EMPTY;
            String label = held.isEmpty() ? Component.translatable(KEY + "market.hold").getString()
                    : Component.translatable(KEY + "market.held", held.getHoverName()).getString();
            g.drawString(font, BenchTheme.ellipsize(font, label, imageWidth - 16), leftPos + 8, bottom - 12,
                    style.colors().text(), false);
            if (!held.isEmpty()) {
                g.renderItem(held, leftPos + 10, bottom - 1);
            }
            long price = number(priceBox.getValue(), GranaryMarket.MAX_PRICE);
            long quantity = number(quantityBox.getValue(), GranaryMarket.MAX_QUANTITY);
            button(g, mx, my, leftPos + 142, bottom - 1, 52, 16,
                    Component.translatable(KEY + "market.set").getString(), !held.isEmpty() && price > 0 && quantity > 0,
                    true, () -> send(Action.OFFER, "", price, (int) quantity));
        } else {
            g.drawString(font, BenchTheme.ellipsize(font, Component.translatable(KEY + "market.how").getString(),
                    imageWidth - 16), leftPos + 8, bottom + 6, style.colors().textDim(), false);
        }
    }

    private static long number(String text, long max) {
        if (text.isEmpty()) {
            return 0L;
        }
        try {
            return Math.min(max, Long.parseLong(text));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // Titre et onglets sont dessinés par renderBg.
    }

    // ================================================================================================
    // Entrée
    // ================================================================================================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (Hit hit : List.copyOf(hits)) {
                if (hit.contains(mx, my)) {
                    net.minecraft.client.Minecraft.getInstance().getSoundManager().play(
                            net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    hit.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    /** Les onglets dépassent au-dessus du panneau : un clic sur eux ne jette pas l'objet tenu. */
    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top, int button) {
        return super.hasClickedOutside(mx, my, left, top, button) && !(mx >= left && mx < left + imageWidth
                && my >= top - TAB_H && my < top);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == Tab.RIGHTS || tab == Tab.MARKET) {
            scroll -= (int) Math.signum(delta);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        // La saisie garde ses touches : « e » ne ferme pas l'écran pendant qu'on tape un nom.
        if (getFocused() instanceof EditBox box && box.isFocused() && key != 256) {
            box.keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }
}
