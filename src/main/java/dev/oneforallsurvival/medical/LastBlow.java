package dev.oneforallsurvival.medical;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import ichttt.mods.firstaid.api.event.FirstAidLivingDamageEvent;

/**
 * La nature du dernier coup reçu par un joueur et son temps du monde (lot P4, feature 57). Elle fait foi dans ses données
 * persistantes, comme les blessures durables ; le stéthoscope du médecin la lit tant qu'elle a moins de
 * {@code lastBlowMinutes} (temps du monde). Elle ne dit jamais qui a frappé. Les dégâts des blessures elles-mêmes (sang,
 * infection) n'y touchent pas.
 */
public final class LastBlow {

    static final String KEY = "oneforallsurvival_last_blow";
    private static final String NATURE = "nature";
    private static final String AT = "at";

    private LastBlow() {}

    /** Vrai si un coup de {@code at} se lit encore à l'instant {@code now}. Pur. */
    public static boolean fresh(long at, long now, int minutes) {
        long age = now - at;
        return age >= 0 && age <= minutes * 60L * 20L;
    }

    /** Après tout autre écouteur : ne note que ce qui a retiré de la vie. */
    public static void onFirstAidDamage(FirstAidLivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(BleedingService.WOUND_DAMAGE)) {
            return;
        }
        float total = 0f;
        for (float f : FirstAidBody.removed(event)) {
            total += f;
        }
        if (total <= 0.01f) {
            return;
        }
        ItemStack held = event.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity by
                ? by.getMainHandItem() : ItemStack.EMPTY;
        record(player, NatureService.of(event.getSource(), held));
    }

    public static void record(Player player, WoundNature nature) {
        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag tag = new CompoundTag();
        tag.putString(NATURE, nature.name());
        tag.putLong(AT, player.level().getGameTime());
        persisted.put(KEY, tag);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Le dernier coup lisible, avec son ancienneté en secondes. */
    public static Optional<Diagnosis.Blow> get(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) {
            return Optional.empty();
        }
        CompoundTag tag = persisted.getCompound(KEY);
        long now = player.level().getGameTime();
        long at = tag.getLong(AT);
        if (!fresh(at, now, MedicalConfig.lastBlowMinutes())) {
            return Optional.empty();
        }
        return Optional.of(new Diagnosis.Blow(WoundNature.byName(tag.getString(NATURE)),
                (int) Math.min(Integer.MAX_VALUE, (now - at) / 20L)));
    }
}
