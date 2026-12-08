package dev.oneforallsurvival.medical;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/** Inscriptions du paquet du médecin : données des objets de soin, réserve des soins médicaux, soin ciblé. */
public final class MedicalRegistry {

    private MedicalRegistry() {}

    public static void register(IEventBus modEventBus) {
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
