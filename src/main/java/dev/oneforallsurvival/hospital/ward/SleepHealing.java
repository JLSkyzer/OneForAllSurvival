package dev.oneforallsurvival.hospital.ward;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;

/**
 * Le sommeil d'un lit ordinaire soigne moins, pour que le lit d'hôpital compte (cahier, §7). First Aid soigne une part du
 * corps à la fin d'une nuit ({@code sleepHealPercentage}, 7 %, sur {@code SleepFinishedTimeEvent}) ; on garde l'instantané
 * avant lui (priorité la plus haute) et on ne lui laisse qu'une part de son soin après (la plus basse,
 * {@code sleepHealFactor}). Le réglage de First Aid n'est pas touché ; baissé dans le pack, les deux se multiplient.
 */
public final class SleepHealing {

    private static final Map<UUID, List<PartState>> BEFORE = new HashMap<>();

    private SleepHealing() {}

    public static void before(SleepFinishedTimeEvent event) {
        BEFORE.clear();
        for (Player player : event.getLevel().players()) {
            if (player instanceof ServerPlayer && player.isSleepingLongEnough()) {
                BEFORE.put(player.getUUID(), FirstAidBody.parts(player));
            }
        }
    }

    public static void after(SleepFinishedTimeEvent event) {
        double kept = HospitalConfig.sleepHealFactor();
        for (Player player : event.getLevel().players()) {
            List<PartState> before = BEFORE.remove(player.getUUID());
            if (before == null || kept >= 1.0) {
                continue;
            }
            List<PartState> now = FirstAidBody.parts(player);
            for (int i = 0; i < Math.min(before.size(), now.size()); i++) {
                float wanted = WardRules.afterSleep(before.get(i).current(), now.get(i).current(), kept);
                if (wanted != now.get(i).current()) {
                    FirstAidBody.set(player, now.get(i).part(), wanted);
                }
            }
        }
        BEFORE.clear();
    }
}
