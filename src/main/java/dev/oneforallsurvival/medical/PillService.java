package dev.oneforallsurvival.medical;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les pilules utiles (lot M4, feature 34) : tout le monde les avale, la famille décide. Antalgiques et opioïdes
 * suspendent les malus de First Aid et des fractures sans rien guérir ; les antibiotiques comptent une dose contre
 * l'infection ; les corticoïdes rapprochent la fin d'un plâtre. La même famille reprise trop vite ne fait rien de plus
 * qu'une nausée.
 *
 * <p>Les effets que le mod d'origine donne à ces pilules utiles (jusqu'à Régénération II et Force II) sont refusés : une
 * pilule classée ne fait que ce que décide ce service. {@code keepOriginalPillEffects} les rend ; les pilules sans
 * famille gardent les leurs dans tous les cas.
 */
public final class PillService {

    /** Temps du monde de la dernière prise qui a agi, par famille, dans les données persistantes du joueur. */
    private static final String KEY = "oneforallsurvival_pills";
    private static final int OPIOID_NAUSEA_TICKS = 100;
    private static final int TOO_SOON_NAUSEA_TICKS = 200;
    /** Les effets que First Aid pose en malus. */
    private static final List<MobEffect> FIRST_AID_EFFECTS = List.of(MobEffects.MOVEMENT_SLOWDOWN,
            MobEffects.DIG_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.BLINDNESS, MobEffects.CONFUSION);

    /**
     * Le joueur dont la pilule utile est en train de s'achever : posé au dernier tic d'utilisation, retiré à la fin. Le
     * mod d'origine pose ses effets entre les deux, dans {@code finishUsingItem}.
     */
    private static ServerPlayer swallowing;

    private PillService() {}

    public static void onUseItemTick(LivingEntityUseItemEvent.Tick event) {
        if (event.getDuration() <= 1 && event.getEntity() instanceof ServerPlayer player
                && PillFamilies.familyOf(ForgeRegistries.ITEMS.getKey(event.getItem().getItem())).isPresent()) {
            swallowing = player;
        }
    }

    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        ItemStack eaten = event.getItem();
        swallowing = null;
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && !eaten.isEmpty()) {
            PillFamilies.familyOf(ForgeRegistries.ITEMS.getKey(eaten.getItem()))
                    .ifPresent(family -> take(player, family));
        }
    }

    /** Une prise d'une pilule de cette famille. */
    public static PillRules.Outcome take(ServerPlayer player, PillRules.Family family) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag taken = persisted.getCompound(KEY);
        long now = FractureService.now(player);
        long last = taken.contains(family.id()) ? taken.getLong(family.id()) : -1L;
        if (PillRules.apply(last, now, MedicalConfig.pillRepeatSeconds()) == PillRules.Outcome.NOTHING_NAUSEA) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, TOO_SOON_NAUSEA_TICKS));
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.pill.too_soon"), true);
            return PillRules.Outcome.NOTHING_NAUSEA;
        }
        taken.putLong(family.id(), now);
        persisted.put(KEY, taken);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        switch (family) {
            case ANTALGIC -> ease(player, MedicalConfig.painkillerSeconds());
            case OPIOID -> {
                ease(player, MedicalConfig.opioidSeconds());
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, OPIOID_NAUSEA_TICKS));
            }
            case ANTIBIOTIC -> InfectionService.dose(player);
            case CORTICOID -> FractureService.corticoid(player);
        }
        return PillRules.Outcome.EFFECT;
    }

    /** Pose l'antalgique (la plus longue durée l'emporte, jamais la somme), lève les malus en cours. */
    private static void ease(ServerPlayer player, int seconds) {
        player.addEffect(new MobEffectInstance(MedicalRegistry.PAINKILLER.get(), seconds * 20, 0, false, false, true));
        for (MobEffect effect : FIRST_AID_EFFECTS) {
            MobEffectInstance has = player.getEffect(effect);
            if (has != null && isFirstAidMalus(has)) {
                player.removeEffect(effect);
            }
        }
        WoundsService.refresh(player);
    }

    /**
     * Un malus posé par First Aid : l'un de ses effets, sans particules et non « ambiant ». Une vraie potion (visible)
     * et la fièvre d'une infection (ambiante) n'en sont pas.
     */
    static boolean isFirstAidMalus(MobEffectInstance effect) {
        return FIRST_AID_EFFECTS.contains(effect.getEffect()) && !effect.isVisible() && !effect.isAmbient();
    }

    /** Les effets d'origine d'une pilule utile sont refusés ; sous antalgique, First Aid ne repose pas ses malus. */
    public static void onApplicable(MobEffectEvent.Applicable event) {
        LivingEntity target = event.getEntity();
        // En train d'utiliser, plus un tic à faire : l'effet vient de la pilule elle-même.
        if (target == swallowing && !MedicalConfig.keepOriginalPillEffects() && target.isUsingItem()
                && target.getUseItemRemainingTicks() <= 0) {
            event.setResult(Event.Result.DENY);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && isFirstAidMalus(event.getEffectInstance())
                && player.hasEffect(MedicalRegistry.PAINKILLER.get())) {
            event.setResult(Event.Result.DENY);
        }
    }
}
