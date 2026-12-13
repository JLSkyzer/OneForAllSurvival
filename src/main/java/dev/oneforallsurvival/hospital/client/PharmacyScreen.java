package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.pharmacy.FamilyItem;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyData;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyLayout;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyService;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'écran des machines de la pharmacie, dans l'habillage du médecin : les cases d'entrée à gauche, la sortie à droite,
 * la barre du lot entre elles, dessous un seul état en toutes lettres et le bouton « Lancer ». La balance ajoute un
 * rappel des compositions (le « ? » en haut à droite), la machine à gélules le choix de la pilule. Tout ce qui est
 * affiché vient du serveur ; un bouton n'envoie qu'une demande.
 */
public final class PharmacyScreen extends AbstractContainerScreen<PharmacyMenu> {

    static final String KEY = "gui.oneforallsurvival.pharmacy.";

    private static final int STATUS_Y = 74;
    private static final int BUTTON_X = 52;
    private static final int BUTTON_Y = 86;
    private static final int BUTTON_W = 72;
    private static final int BUTTON_H = 16;
    private static final PharmacyLayout.Rect HELP = new PharmacyLayout.Rect(156, 4, 12, 12);
    private static final PharmacyLayout.Rect PREVIOUS = new PharmacyLayout.Rect(8, 54, 12, 16);
    private static final PharmacyLayout.Rect NEXT = new PharmacyLayout.Rect(156, 54, 12, 16);
    private static final PharmacyLayout.Rect PILL = new PharmacyLayout.Rect(24, 54, 128, 16);

    private final BenchStyle style = BenchStyle.DOCTOR;

    public PharmacyScreen(PharmacyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = PharmacyLayout.WIDTH;
        imageHeight = PharmacyLayout.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelY = PharmacyLayout.INVENTORY_Y - 11;
    }

    private boolean canPress() {
        return menu.status() == PharmacyStations.Status.READY;
    }

    private boolean over(PharmacyLayout.Rect rect, double mx, double my) {
        return BenchTheme.inside(mx, my, leftPos + rect.x(), topPos + rect.y(), rect.w(), rect.h());
    }

    private boolean overButton(double mx, double my) {
        return BenchTheme.inside(mx, my, leftPos + BUTTON_X, topPos + BUTTON_Y, BUTTON_W, BUTTON_H);
    }

    /** Les pilules offertes par la machine à gélules pour la substance posée (aucune sans substance). */
    private List<ResourceLocation> offered() {
        return menu.kind() == StationKind.CAPSULE_MACHINE
                ? PharmacyStations.pillsOf(FamilyItem.familyOf(menu.slots.get(0).getItem()))
                : List.of();
    }

    private boolean choosing() {
        return menu.kind() == StationKind.CAPSULE_MACHINE && !menu.running() && !offered().isEmpty();
    }

    /** Passe à la pilule d'avant ou d'après (sans choix, « après » prend la première et « avant » la dernière). */
    private void step(int direction) {
        int size = offered().size();
        if (size == 0) {
            return;
        }
        int current = menu.choice();
        int next = current < 0 || current >= size ? (direction > 0 ? 0 : size - 1)
                : Math.floorMod(current + direction, size);
        BenchNetwork.CHANNEL.sendToServer(
                new HospitalPackets.Action(menu.pos(), PharmacyService.ACTION_CHOOSE + next));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && canPress() && overButton(mx, my)) {
            BenchNetwork.CHANNEL.sendToServer(new HospitalPackets.Action(menu.pos(), HospitalPackets.ACTION_START));
            return true;
        }
        if (button == 0 && choosing()) {
            if (over(PREVIOUS, mx, my)) {
                step(-1);
                return true;
            }
            if (over(NEXT, mx, my)) {
                step(1);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (choosing() && (over(PILL, mx, my) || over(PREVIOUS, mx, my) || over(NEXT, mx, my))) {
            step(delta < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
        if (menu.kind() == StationKind.BALANCE && over(HELP, mx, my)) {
            // Repliées : à 320 x 240 les lignes entières sortaient de l'écran par la gauche.
            int wrap = Math.min(180, width - 40);
            g.renderTooltip(font, compositions(wrap).stream().flatMap(l -> font.split(l, wrap).stream()).toList(), mx, my);
        } else if (menu.kind() == StationKind.CAPSULE_MACHINE && over(PILL, mx, my) && chosen() != null) {
            g.renderTooltip(font, chosen(), mx, my);
        }
    }

    private ItemStack chosen() {
        List<ResourceLocation> pills = offered();
        int choice = menu.choice();
        if (choice >= 0 && choice < pills.size()) {
            return new ItemStack(ForgeRegistries.ITEMS.getValue(pills.get(choice)));
        }
        // Pendant le lot et après, la substance est partie : la pilule produite reste nommée.
        ResourceLocation made = menu.chosenPill();
        boolean produced = menu.running() || !menu.slots.get(PharmacyStations.inputs(menu.kind())).getItem().isEmpty();
        return menu.kind() == StationKind.CAPSULE_MACHINE && produced && made != null
                ? new ItemStack(ForgeRegistries.ITEMS.getValue(made)) : null;
    }

    /** Les compositions à peser, famille par famille, repliées entre deux ingrédients. */
    private List<Component> compositions(int wrap) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "compositions").withStyle(ChatFormatting.AQUA));
        for (PharmacyData.Family family : PharmacyData.table().families()) {
            lines.add(Component.empty().append(FamilyItem.familyName(family.id())).withStyle(ChatFormatting.WHITE));
            List<String> parts = family.ingredients().stream()
                    .map(i -> ingredientName(i).getString() + " \u00d7" + i.count()).toList();
            for (String line : PharmacyLayout.pack(parts, font::width, wrap)) {
                lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    private static Component ingredientName(PharmacyData.Ingredient ingredient) {
        if (ingredient.tag() != null) {
            return Component.translatable(KEY + "tag." + ingredient.tag().getNamespace() + "."
                    + ingredient.tag().getPath());
        }
        var item = ForgeRegistries.ITEMS.getValue(ingredient.item());
        return item == null ? Component.literal(ingredient.item().toString()) : item.getDescription();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        style.plate(g, leftPos, topPos, imageWidth, imageHeight);
        style.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            style.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        // Les entrées verrouillées pendant le lot : un voile sur leurs cases.
        if (menu.running()) {
            for (int i = 0; i < PharmacyStations.inputs(menu.kind()); i++) {
                Slot slot = menu.slots.get(i);
                g.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0x6657777B);
            }
        }
        PharmacyLayout.Rect bar = PharmacyLayout.bar(menu.kind());
        double fraction = menu.total() <= 0 ? 0 : Math.min(1.0, (double) menu.progress() / menu.total());
        style.progress(g, leftPos + bar.x(), topPos + bar.y(), bar.w(), bar.h(), fraction);
        style.button(g, font, leftPos + BUTTON_X, topPos + BUTTON_Y, BUTTON_W, BUTTON_H,
                Component.translatable(KEY + "start").getString(), canPress() && overButton(mx, my), canPress(), true);
        if (menu.kind() == StationKind.BALANCE) {
            style.button(g, font, leftPos + HELP.x(), topPos + HELP.y(), HELP.w(), HELP.h(), "?", over(HELP, mx, my),
                    true, false);
        }
        if (menu.kind() == StationKind.CAPSULE_MACHINE) {
            boolean active = choosing();
            style.button(g, font, leftPos + PREVIOUS.x(), topPos + PREVIOUS.y(), PREVIOUS.w(), PREVIOUS.h(), "<",
                    active && over(PREVIOUS, mx, my), active, false);
            style.button(g, font, leftPos + NEXT.x(), topPos + NEXT.y(), NEXT.w(), NEXT.h(), ">",
                    active && over(NEXT, mx, my), active, false);
            style.slot(g, leftPos + PILL.x(), topPos + PILL.y() - 1);
        }
    }

    /** La clé de l'état et sa couleur ; le mot dépend de la machine pour les cases vides et les mauvais objets. */
    private Component statusLine() {
        PharmacyStations.Status status = menu.status();
        String key = KEY + "status." + status.name().toLowerCase(java.util.Locale.ROOT);
        return switch (status) {
            case RUNNING, PAUSED -> Component.translatable(key, (Math.max(0, menu.total() - menu.progress()) + 19) / 20);
            case EMPTY, WRONG -> Component.translatable(key + "." + menu.kind().name().toLowerCase(java.util.Locale.ROOT));
            case NEED_PILLS -> Component.translatable(key, PharmacyData.table().amounts().flaskPills());
            default -> Component.translatable(key);
        };
    }

    private int statusColor() {
        BenchStyle.Colors c = style.colors();
        return switch (menu.status()) {
            case RUNNING, DONE -> c.textOk();
            case PAUSED, WRONG, OUTPUT_FULL -> c.textBad();
            case READY -> c.text();
            default -> c.textDim();
        };
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        BenchStyle.Colors c = style.colors();
        int titleWidth = menu.kind() == StationKind.BALANCE ? HELP.x() - 12 : PharmacyLayout.WIDTH - 16;
        g.drawString(font, BenchTheme.ellipsize(font, title.getString(), titleWidth), titleLabelX, titleLabelY,
                c.title(), false);
        String kind = menu.kind().name().toLowerCase(java.util.Locale.ROOT);
        g.drawString(font, Component.translatable(KEY + "inputs." + kind), 8, PharmacyLayout.SLOT_Y - 11, c.textDim(),
                false);
        String outputs = Component.translatable(KEY + "outputs." + kind).getString();
        g.drawString(font, outputs, PharmacyLayout.WIDTH - 8 - font.width(outputs), PharmacyLayout.SLOT_Y - 11,
                c.textDim(), false);
        PharmacyLayout.Rect bar = PharmacyLayout.bar(menu.kind());
        if (menu.total() > 0) {
            int percent = Math.min(100, menu.progress() * 100 / menu.total());
            String text = Component.translatable("gui.oneforallsurvival.station.percent", percent).getString();
            g.drawString(font, text, bar.x() + (bar.w() - font.width(text)) / 2, bar.y() + 2, c.barText(),
                    c.barTextShadow());
        }
        if (menu.kind() == StationKind.CAPSULE_MACHINE) {
            ItemStack pill = chosen();
            if (pill != null) {
                g.renderItem(pill, PILL.x() + 1, PILL.y() - 0);
                g.drawString(font, BenchTheme.ellipsize(font, pill.getHoverName().getString(), PILL.w() - 24),
                        PILL.x() + 21, PILL.y() + 4, c.text(), false);
            } else {
                String none = Component.translatable(KEY + (offered().isEmpty() ? "no_substance" : "pick")).getString();
                g.drawString(font, BenchTheme.ellipsize(font, none, PILL.w() - 24), PILL.x() + 21, PILL.y() + 4,
                        c.textDim(), false);
            }
        }
        Component line = statusLine();
        String shown = BenchTheme.ellipsize(font, line.getString(), PharmacyLayout.WIDTH - 12);
        g.drawString(font, shown, (PharmacyLayout.WIDTH - font.width(shown)) / 2, STATUS_Y, statusColor(), false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, c.textDim(), false);
    }
}
