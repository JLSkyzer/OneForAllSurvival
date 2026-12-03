package dev.oneforallsurvival.identity;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que l'identité enregistre : la cagoule. */
public final class IdentityRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    public static final RegistryObject<Item> CAGOULE = ITEMS.register("cagoule",
            () -> new CagouleItem(new Item.Properties().stacksTo(1)));

    private IdentityRegistry() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(CAGOULE);
    }
}
