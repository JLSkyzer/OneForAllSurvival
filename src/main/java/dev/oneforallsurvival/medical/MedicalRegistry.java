package dev.oneforallsurvival.medical;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/** Inscriptions du paquet du médecin : données des objets de soin et réserve des soins médicaux. */
public final class MedicalRegistry {

    private MedicalRegistry() {}

    public static void register(IEventBus modEventBus) {
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(CareItems::onAddReloadListener);
        forge.addListener(CareItems::onTagsUpdated);
        forge.addListener(CareGate::onRightClickItem);
        forge.addListener(CareGate::onEntityInteract);
        forge.addListener(CareGate::onAttackEntity);
        forge.addListener(CareGate::onLoggedOut);
    }
}
