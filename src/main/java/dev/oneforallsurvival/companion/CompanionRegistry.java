package dev.oneforallsurvival.companion;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que les compagnons enregistrent : un seul type d'entité, dont {@link CompanionKind} choisit le personnage. */
public final class CompanionRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OneForAllSurvival.MODID);

    /** Jamais de génération naturelle (catégorie MISC) ; la taille réelle vient du personnage ({@link CompanionEntity#getDimensions}). */
    public static final RegistryObject<EntityType<CompanionEntity>> COMPANION = ENTITIES.register("compagnon",
            () -> EntityType.Builder.<CompanionEntity>of(CompanionEntity::new, MobCategory.MISC)
                    .sized(0.55F, 1.6F).clientTrackingRange(10).updateInterval(2).fireImmune()
                    .build(OneForAllSurvival.MODID + ":compagnon"));

    private CompanionRegistry() {}

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        modEventBus.addListener(CompanionRegistry::onAttributes);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(COMPANION.get(), CompanionEntity.createAttributes().build());
    }
}
