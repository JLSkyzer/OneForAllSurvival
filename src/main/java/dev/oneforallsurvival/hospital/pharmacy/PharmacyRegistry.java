package dev.oneforallsurvival.hospital.pharmacy;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Inscriptions de la pharmacie de l'hôpital (lot M6) : les objets intermédiaires, les flacons, le menu des machines. */
public final class PharmacyRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    /** Ce que la balance pèse : la préparation d'une famille. */
    public static final RegistryObject<Item> PREPARATION =
            ITEMS.register("pill_preparation", () -> new FamilyItem(new Item.Properties().stacksTo(16), "preparation"));
    /** Ce que l'isolateur tire d'une préparation : la substance active de sa famille. */
    public static final RegistryObject<Item> SUBSTANCE =
            ITEMS.register("active_substance", () -> new FamilyItem(new Item.Properties().stacksTo(16), "substance"));
    /** Le flacon à remplir, fabriqué à la paillasse du médecin. */
    public static final RegistryObject<Item> EMPTY_FLASK =
            ITEMS.register("empty_pill_flask", () -> new Item(new Item.Properties().stacksTo(16)) {
                @Override
                public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines,
                        TooltipFlag flag) {
                    lines.add(Component.translatable(FamilyItem.NEXT + "empty_flask")
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
            });
    /** Le flacon plein : une sorte de pilule et son nombre. */
    public static final RegistryObject<Item> FLASK =
            ITEMS.register("pill_flask", () -> new PillFlaskItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<MenuType<PharmacyMenu>> MENU =
            MENUS.register("pharmacy", () -> IForgeMenuType.create(PharmacyMenu::fromNetwork));

    private PharmacyRegistry() {}

    /** Les objets que l'onglet créatif affiche. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(EMPTY_FLASK);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        MENUS.register(modEventBus);
        MinecraftForge.EVENT_BUS.addListener(PharmacyData::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(PharmacyData::onDatapackSync);
        PharmacyService.bind();
    }
}
