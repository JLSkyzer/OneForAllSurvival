package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que le métier d'agriculteur enregistre : la faucille et la faux. */
public final class FarmRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    /** Faucille : 3 × 3, à tous, demi-seconde entre deux coups. */
    public static final RegistryObject<Item> SICKLE = ITEMS.register("sickle",
            () -> new SickleItem(new Item.Properties().durability(128), 1, 10, false));
    /** Faux : 5 × 5, agriculteur seulement, plus lente et plus solide. */
    public static final RegistryObject<Item> SCYTHE = ITEMS.register("scythe",
            () -> new SickleItem(new Item.Properties().durability(384), 2, 30, true));

    private FarmRegistry() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }

    public static List<RegistryObject<Item>> tabItems() {
        return List.of(SICKLE, SCYTHE);
    }
}
