package dev.oneforallsurvival.mobs;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/**
 * Applique {@link ForbiddenMobs} côté serveur : l'entrée dans le monde d'une entité interdite est annulée, quelle que
 * soit la source (apparition naturelle, générateur, œuf, commande) et aussi au chargement d'un chunk, ce qui retire
 * celles déjà sauvegardées. Le client ne décide rien.
 */
public final class MobsEvents {

    private MobsEvents() {}

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (event.getLevel().isClientSide() || entity instanceof Player || !(entity instanceof LivingEntity)) {
            return;
        }
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        if (ForbiddenMobs.isForbidden(MobsConfig.forbiddenEntities(), id)) {
            event.setCanceled(true);
        }
    }
}
