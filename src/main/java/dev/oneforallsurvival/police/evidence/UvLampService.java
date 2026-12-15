package dev.oneforallsurvival.police.evidence;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.police.PoliceConfig;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import org.joml.Vector3f;

/**
 * Ce que la lampe UV montre (lot P4, feature 55). Toutes les 10 tics, pour chaque joueur qui tient une lampe chargée, le
 * serveur envoie des particules <b>à lui seul</b> sur chaque tache de sang du rayon : personne d'autre ne les reçoit.
 * Une tache déjà prélevée se montre d'une autre couleur. La lampe consomme à la seconde, pour que sa pile ne change
 * qu'une fois par seconde.
 */
public final class UvLampService {

    static final int PERIOD = 10;
    private static final DustParticleOptions FRESH = new DustParticleOptions(new Vector3f(0.62f, 0.40f, 1.0f), 1.5f);
    private static final DustParticleOptions SAMPLED = new DustParticleOptions(new Vector3f(0.25f, 0.85f, 0.85f), 0.8f);

    private UvLampService() {}

    /** La lampe chargée que ce joueur tient (main ou autre main), sinon rien. */
    public static ItemStack held(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (UvLampItem.lit(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player instanceof FakePlayer || player.tickCount % PERIOD != 0) {
            return;
        }
        ItemStack lamp = held(player);
        if (lamp.isEmpty()) {
            return;
        }
        if (player.tickCount % ItemBattery.PERIOD == 0
                && !ItemBattery.spend(lamp, PoliceConfig.uvLampDrainPerSecond(), PoliceConfig.uvLampCapacity())) {
            ItemBattery.store(lamp, 0, PoliceConfig.uvLampCapacity());
            return;
        }
        reveal(player);
    }

    /** Envoie à ce joueur seul les taches de son rayon ; rend leur nombre. */
    public static int reveal(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<BloodStains.Stain> near = BloodStains.get(player.server).near(level.dimension().location(), player.getX(),
                player.getY(), player.getZ(), PoliceConfig.uvLampRadius(), level.getGameTime());
        for (BloodStains.Stain s : near) {
            level.sendParticles(player, s.sampled() ? SAMPLED : FRESH, true, s.pos().getX() + 0.5,
                    s.pos().getY() + 1.02, s.pos().getZ() + 0.5, s.sampled() ? 2 : 6, 0.3, 0.0, 0.3, 0.0);
        }
        return near.size();
    }
}
