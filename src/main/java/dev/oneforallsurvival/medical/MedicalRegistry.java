package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Inscriptions du paquet du médecin : le bandage de fortune, données des objets de soin, réserve des soins médicaux,
 * soin ciblé.
 */
public final class MedicalRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    /** Le bandage de fortune (38 bis), en piles de 16. */
    public static final RegistryObject<Item> MAKESHIFT_BANDAGE = ITEMS.register("makeshift_bandage",
            () -> new MakeshiftBandageItem(new Item.Properties()));

    private MedicalRegistry() {}

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(MAKESHIFT_BANDAGE);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(CareItems::onAddReloadListener);
        forge.addListener(CareItems::onTagsUpdated);
        forge.addListener(CareItems::onDatapackSync);
        forge.addListener(CareGate::onRightClickItem);
        forge.addListener(CareGate::onEntityInteract);
        forge.addListener(CareGate::onAttackEntity);
        forge.addListener(CareGate::onLoggedOut);
        forge.addListener(TreatmentService::onServerTick);
        // Après tout autre écouteur : un coup annulé ailleurs n'interrompt pas le soin.
        forge.addListener(EventPriority.LOWEST, TreatmentService::onLivingAttack);
        forge.addListener(TreatmentService::onLoggedOut);
    }
}
