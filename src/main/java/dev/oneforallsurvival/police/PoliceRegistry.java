package dev.oneforallsurvival.police;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Inscriptions du paquet du policier : le matériel (menottes, clé, matraque, sac de preuves) et les commandes. Les
 * quatre objets sont d'abord de simples objets : chaque tâche du lot leur donne ensuite leur geste. Ils se fabriquent sur
 * la table de craft par tous (tag {@code oneforallsurvival:table_only}) ; seuls les gestes sont réservés au rôle.
 */
public final class PoliceRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    public static final RegistryObject<Item> HANDCUFFS =
            ITEMS.register("handcuffs", () -> new Item(new Item.Properties().stacksTo(16)));

    /** La clé ouvre toutes les menottes, dans toutes les mains. */
    public static final RegistryObject<Item> HANDCUFFS_KEY =
            ITEMS.register("handcuffs_key", () -> new Item(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> POLICE_BATON =
            ITEMS.register("police_baton", () -> new Item(new Item.Properties().stacksTo(1)));

    /** Le sac de preuves vide ; scellé, il devient un objet à part qui ne s'empile pas. */
    public static final RegistryObject<Item> EVIDENCE_BAG =
            ITEMS.register("evidence_bag", () -> new Item(new Item.Properties().stacksTo(16)));

    private PoliceRegistry() {}

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(HANDCUFFS, HANDCUFFS_KEY, POLICE_BATON, EVIDENCE_BAG);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        MinecraftForge.EVENT_BUS.addListener(PoliceCommands::onRegisterCommands);
    }
}
