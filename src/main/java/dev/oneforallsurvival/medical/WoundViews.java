package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Ce que les blessures durables font voir et sentir, recalculé d'après l'état ({@link BodyWounds}) : les icônes
 * « Saignement » et « Garrot », et la gêne du membre sous garrot ({@link FractureMalus}). Les modificateurs d'attribut
 * sont passagers, à identifiant fixe par partie : le serveur les repose à la connexion, au clone et à la dimension.
 */
public final class WoundViews {

    /**
     * Le niveau de l'effet « Garrot » porte au client la part de minage perdue, en centièmes, au-dessus de cette base
     * (au-delà de 9 le jeu n'écrit aucun chiffre romain à côté du nom ; le paquet tient sur un octet).
     */
    private static final int AMPLIFIER_BASE = 10;

    private WoundViews() {}

    static int amplifier(float breaking) {
        return AMPLIFIER_BASE + Math.round(Math.max(0f, Math.min(0.95f, -breaking)) * 100f);
    }

    /** Repose les vues d'après l'état du joueur. */
    public static void refresh(ServerPlayer player) {
        List<Wound> wounds = BodyWounds.get(player);
        boolean bleeding = false;
        List<EnumPlayerPart> tied = new ArrayList<>();
        for (Wound w : wounds) {
            if (w.kind().family() == WoundKind.Family.BLEEDING) {
                if ((w.b() & BleedingRules.TOURNIQUET) != 0) {
                    tied.add(w.part());
                } else {
                    bleeding = true;
                }
            }
        }
        show(player, MedicalRegistry.BLEEDING.get(), bleeding, 0);
        float breaking = 1f;
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            FractureMalus.Malus malus = tied.contains(part) ? FractureMalus.of(part) : FractureMalus.Malus.NONE;
            breaking *= 1f + malus.breaking();
            modifier(player, Attributes.MOVEMENT_SPEED, part, "speed", malus.movement());
            modifier(player, Attributes.ATTACK_SPEED, part, "attack", malus.attack());
        }
        show(player, MedicalRegistry.TOURNIQUET.get(), !tied.isEmpty(), amplifier(breaking - 1f));
    }

    /** L'identifiant du modificateur d'une partie (essais). */
    public static UUID modifierId(EnumPlayerPart part, String what) {
        return UUID.nameUUIDFromBytes(("oneforallsurvival:tourniquet/" + part.name().toLowerCase(Locale.ROOT) + "/"
                + what).getBytes(StandardCharsets.UTF_8));
    }

    private static void modifier(ServerPlayer player, Attribute attribute, EnumPlayerPart part, String what,
            float amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        UUID id = modifierId(part, what);
        instance.removeModifier(id);
        if (amount != 0f) {
            instance.addTransientModifier(new AttributeModifier(id, "oneforallsurvival tourniquet", amount,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static void show(ServerPlayer player, MobEffect effect, boolean wanted, int amplifier) {
        MobEffectInstance has = player.getEffect(effect);
        if (has != null && (!wanted || has.getAmplifier() != amplifier)) {
            MedicalEffects.remove(player, effect);
            has = null;
        }
        if (wanted && has == null) {
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, amplifier, false,
                    false, true));
        }
    }

    /** Minage plus lent d'un bras sous garrot (des deux côtés : le client calcule aussi l'avancée du minage). */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        MobEffectInstance tied = event.getEntity().getEffect(MedicalRegistry.TOURNIQUET.get());
        if (tied != null) {
            float lost = Math.max(0, tied.getAmplifier() - AMPLIFIER_BASE) / 100f;
            event.setNewSpeed(event.getNewSpeed() * (1f - lost));
        }
    }
}
