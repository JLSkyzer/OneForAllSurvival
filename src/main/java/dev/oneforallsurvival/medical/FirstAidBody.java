package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.CapabilityExtendedHealthSystem;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Le seul point de contact du mod avec le modèle de corps de First Aid : lire les huit parties, en soigner une, voir et
 * arrêter les pansements de First Aid en cours. L'adaptateur ne décide rien : les règles sont dans {@link CareRules} et
 * {@link TreatmentService}. Après chaque écriture, le modèle est renvoyé au client ({@code scheduleResync}).
 */
public final class FirstAidBody {

    private FirstAidBody() {}

    @Nullable
    private static AbstractPlayerDamageModel model(Player player) {
        return player.getCapability(CapabilityExtendedHealthSystem.INSTANCE).orElse(null);
    }

    /** Le joueur a-t-il un modèle de corps ? */
    public static boolean hasBody(Player player) {
        return model(player) != null;
    }

    /** Les huit parties dans l'ordre de First Aid ({@link EnumPlayerPart#VALUES}) ; vide sans modèle. */
    public static List<PartState> parts(Player player) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return List.of();
        }
        List<PartState> out = new ArrayList<>(EnumPlayerPart.VALUES.length);
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            AbstractDamageablePart part = model.getFromEnum(p);
            out.add(new PartState(p, part.currentHealth, part.getMaxHealth()));
        }
        return List.copyOf(out);
    }

    /** Une partie, ou rien sans modèle. */
    public static Optional<PartState> part(Player player, EnumPlayerPart which) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return Optional.empty();
        }
        AbstractDamageablePart part = model.getFromEnum(which);
        return Optional.of(new PartState(which, part.currentHealth, part.getMaxHealth()));
    }

    /**
     * Soigne une partie jusqu'à {@code target} par le soin de First Aid (malus de partie mis à jour) ; rien si la
     * partie est déjà à ce niveau ou au-dessus. Faux sans modèle.
     */
    public static boolean healTo(Player player, EnumPlayerPart which, float target) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return false;
        }
        AbstractDamageablePart part = model.getFromEnum(which);
        float gain = target - part.currentHealth;
        if (gain > 0f) {
            part.heal(gain, player, true);
            model.scheduleResync();
        }
        return true;
    }

    /** Pose la vie d'une partie, bornée à [0, maximum] (plafond tenu, essais). Faux sans modèle. */
    public static boolean set(Player player, EnumPlayerPart which, float value) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return false;
        }
        AbstractDamageablePart part = model.getFromEnum(which);
        part.currentHealth = Math.max(0f, Math.min(part.getMaxHealth(), value));
        model.scheduleResync();
        return true;
    }

    /**
     * Un pansement de First Aid posé sur une partie, en cours.
     *
     * @param handle le guérisseur lui-même, pour le reconnaître d'un tic à l'autre (identité)
     * @param stack  l'objet qui l'a posé
     */
    public record ActiveHealer(PartState part, Object handle, ItemStack stack) {
    }

    /** Les pansements de First Aid en cours sur ce joueur. */
    public static List<ActiveHealer> healers(Player player) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return List.of();
        }
        List<ActiveHealer> out = new ArrayList<>(2);
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            AbstractDamageablePart part = model.getFromEnum(p);
            AbstractPartHealer healer = part.activeHealer;
            if (healer != null) {
                out.add(new ActiveHealer(new PartState(p, part.currentHealth, part.getMaxHealth()), healer,
                        healer.stack));
            }
        }
        return out;
    }

    /** Arrête le pansement en cours sur cette partie (fait F5 : il ne revient pas). */
    public static void stopHealer(Player player, EnumPlayerPart which) {
        AbstractPlayerDamageModel model = model(player);
        if (model == null) {
            return;
        }
        AbstractDamageablePart part = model.getFromEnum(which);
        if (part.activeHealer != null) {
            part.activeHealer = null;
            model.scheduleResync();
        }
    }
}
