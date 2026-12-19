package dev.oneforallsurvival.medical;

import java.util.UUID;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;

/**
 * Le blessé et le convalescent sprintent, plus lentement (réglage {@code woundedSprint}, -30 % par défaut) : seul
 * malus de ces deux effets, qui ne servent sinon qu'à prévenir. Le modificateur n'existe que le temps du sprint. Il
 * est posé des deux côtés (le client prédit son propre déplacement), à identifiant fixe, une seule fois même pour un
 * joueur à la fois blessé et convalescent.
 */
public final class WoundedSprint {

    private WoundedSprint() {}

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        UUID id = WoundedEffect.speedModifierId();
        AttributeModifier current = speed.getModifier(id);
        boolean slowed = player.isSprinting() && (player.hasEffect(MedicalRegistry.WOUNDED.get())
                || player.hasEffect(MedicalRegistry.CONVALESCENT.get()));
        if (!slowed) {
            if (current != null) {
                speed.removeModifier(id);
            }
            return;
        }
        double amount = MedicalConfig.woundedSprint();
        if (current == null || current.getAmount() != amount) {
            speed.removeModifier(id);
            speed.addTransientModifier(new AttributeModifier(id, "oneforallsurvival wounded sprint", amount,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }
}
