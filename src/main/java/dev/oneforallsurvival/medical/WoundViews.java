package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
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
 * « Saignement », « Garrot », « Fracture » et « Infecté », et la gêne des membres garrottés ou cassés ({@link FractureMalus}), qui
 * reste jouable (plancher des données). Les modificateurs d'attribut
 * sont passagers, à identifiant fixe par partie : le serveur les repose à la connexion, au clone et à la dimension.
 */
public final class WoundViews {

    /**
     * Le niveau de l'effet invisible de gêne porte au client la part de minage perdue, en centièmes, au-dessus de cette base
     * (au-delà de 9 le jeu n'écrit aucun chiffre romain à côté du nom ; le paquet tient sur un octet).
     */
    private static final int AMPLIFIER_BASE = 10;

    /** Les joueurs dont les vues en place ont été calculées sous antalgique. */
    private static final Set<ServerPlayer> EASED = Collections.newSetFromMap(new WeakHashMap<>());

    private WoundViews() {}

    /** L'antalgique a commencé ou fini depuis le dernier calcul des vues. */
    static boolean stale(ServerPlayer player) {
        return EASED.contains(player) != player.hasEffect(MedicalRegistry.PAINKILLER.get());
    }

    static int amplifier(float breaking) {
        return AMPLIFIER_BASE + Math.round(Math.max(0f, Math.min(0.95f, -breaking)) * 100f);
    }

    /** Repose les vues d'après l'état du joueur. */
    public static void refresh(ServerPlayer player) {
        EnumPlayerPart[] parts = EnumPlayerPart.VALUES;
        float[] movement = new float[parts.length];
        float[] attack = new float[parts.length];
        float[] mining = new float[parts.length];
        boolean bleeding = false;
        boolean tied = false;
        boolean broken = false;
        boolean infected = false;
        // Sous antalgique la gêne des fractures est suspendue ; un garrot gêne toujours.
        boolean eased = player.hasEffect(MedicalRegistry.PAINKILLER.get());
        if (eased) {
            EASED.add(player);
        } else {
            EASED.remove(player);
        }
        for (Wound w : BodyWounds.get(player)) {
            infected |= w.kind() == WoundKind.INFECTION;
            double strength = 0;
            if (w.kind().family() == WoundKind.Family.BLEEDING) {
                if ((w.b() & BleedingRules.TOURNIQUET) != 0) {
                    tied = true;
                    strength = 1;
                } else {
                    bleeding = true;
                }
            } else if (w.kind() == WoundKind.FRACTURE) {
                broken |= FractureService.isVisible(w);
                strength = eased ? 0 : FractureRules.malus((w.a() & FractureRules.SPLINTED) != 0, MedicalConfig.splintReduction());
            }
            // Un même membre garrotté et cassé ne cumule pas : la gêne la plus forte compte.
            int i = FirstAidBody.index(w.part());
            FractureMalus.Malus malus = FractureMalus.of(w.part());
            movement[i] = Math.min(movement[i], (float) (malus.movement() * strength));
            attack[i] = Math.min(attack[i], (float) (malus.attack() * strength));
            mining[i] = Math.min(mining[i], (float) (malus.breaking() * strength));
        }
        FractureMalus.Malus floor = FractureMalus.floor();
        movement = FractureRules.capped(movement, floor.movement());
        attack = FractureRules.capped(attack, floor.attack());
        mining = FractureRules.capped(mining, floor.breaking());
        float breaking = 1f;
        for (int i = 0; i < parts.length; i++) {
            breaking *= 1f + mining[i];
            modifier(player, Attributes.MOVEMENT_SPEED, parts[i], "speed", movement[i]);
            modifier(player, Attributes.ATTACK_SPEED, parts[i], "attack", attack[i]);
        }
        show(player, MedicalRegistry.BLEEDING.get(), bleeding, 0, true);
        show(player, MedicalRegistry.TOURNIQUET.get(), tied, 0, true);
        show(player, MedicalRegistry.FRACTURE.get(), broken, 0, true);
        show(player, MedicalRegistry.INFECTED.get(), infected, 0, true);
        show(player, MedicalRegistry.LIMB_STRAIN.get(), breaking < 1f - 1e-4f, amplifier(breaking - 1f), false);
    }

    /** L'identifiant du modificateur d'une partie (essais). Neutre : il ne dit pas ce qui gêne le membre. */
    public static UUID modifierId(EnumPlayerPart part, String what) {
        return UUID.nameUUIDFromBytes(("oneforallsurvival:limb/" + part.name().toLowerCase(Locale.ROOT) + "/"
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
        if (amount < -1e-4f) {
            instance.addTransientModifier(new AttributeModifier(id, "oneforallsurvival limb", amount,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static void show(ServerPlayer player, MobEffect effect, boolean wanted, int amplifier,
            boolean icon) {
        MobEffectInstance has = player.getEffect(effect);
        if (has != null && (!wanted || has.getAmplifier() != amplifier)) {
            MedicalEffects.remove(player, effect);
            has = null;
        }
        if (wanted && has == null) {
            player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, amplifier, false,
                    false, icon));
        }
    }

    /** Minage plus lent d'un bras gêné (des deux côtés : le client calcule aussi l'avancée du minage). */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        MobEffectInstance strain = event.getEntity().getEffect(MedicalRegistry.LIMB_STRAIN.get());
        if (strain != null) {
            float lost = Math.max(0, strain.getAmplifier() - AMPLIFIER_BASE) / 100f;
            event.setNewSpeed(event.getNewSpeed() * (1f - lost));
        }
    }
}
