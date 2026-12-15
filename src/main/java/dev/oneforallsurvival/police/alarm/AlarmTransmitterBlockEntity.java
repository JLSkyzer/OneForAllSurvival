package dev.oneforallsurvival.police.alarm;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.alert.AlertKind;
import dev.oneforallsurvival.police.alert.AlertRules;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.role.RoleBook;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le transmetteur d'alarme (cahier du policier, feature 65 ; lot P5, tâche 4) : une machine électrique du socle,
 * <b>sans usure</b> (une alarme ne tombe pas en panne par hasard), qui reçoit un signal de redstone et envoie une alerte avec
 * repère aux policiers, sous le nom que son propriétaire lui a donné. <b>Sans courant, il est muet</b> : il consomme
 * quelques FE à chaque tick pour rester en veille, sa réserve ne dure qu'un instant, et couper le courant d'un bâtiment
 * devient donc un geste de cambrioleur (la coupure se lit au relevé du compteur).
 */
public final class AlarmTransmitterBlockEntity extends ElectricMachineBlockEntity {

    private static final String TAG_LABEL = "label";
    private static final String TAG_OWNER = "owner";
    private static final String TAG_OWNER_NAME = "owner_name";

    private String label = "";
    @Nullable
    private UUID owner;
    private String ownerName = "";
    /** Tick du monde de la dernière alerte envoyée ; non sauvegardé. */
    private long lastRing = -1;

    public AlarmTransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(PoliceRegistry.ALARM_TRANSMITTER_BE.get(), pos, state, AlertConfig.alarmCapacity(), TOWN_MAX_RECEIVE);
    }

    @Override
    protected boolean wantsToWork() {
        return true;
    }

    @Override
    protected int energyPerTick() {
        return AlertConfig.alarmEnergyPerTick();
    }

    @Override
    protected void workTick() {}

    /** Sans usure : jamais d'état perdu, jamais de panne. */
    @Override
    protected boolean wears() {
        return false;
    }

    /** Le nom de l'alerte : l'étiquette, sinon le propriétaire. */
    public String displayName() {
        return AlarmRules.displayName(label, ownerName);
    }

    public String label() {
        return label;
    }

    public void setLabel(String text) {
        label = AlertRules.cleanLabel(text, AlertRules.MAX_LABEL);
        setChanged();
    }

    public void setOwner(UUID id, String name) {
        owner = id;
        ownerName = AlertRules.cleanLabel(name, AlertRules.MAX_LABEL);
        setChanged();
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    /** Sous courant : il a tourné au dernier tick (une réserve à sec le fait passer sans courant). */
    public boolean isPowered() {
        return state() == MachineState.RUNNING;
    }

    /**
     * Le signal de redstone vient d'arriver. Sous courant (et hors délai) : alerte aux policiers et ligne au journal ;
     * sans courant : rien, pas même un message. Renvoie vrai si l'alerte est partie.
     */
    public boolean trigger() {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        long now = server.getServer().overworld().getGameTime();
        if (!AlarmRules.mayRing(isPowered(), lastRing, now, AlertConfig.alarmCooldownSeconds() * 20L)) {
            return false;
        }
        lastRing = now;
        server.playSound(null, worldPosition, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3.0f, 0.6f);
        String name = displayName();
        GlobalPos at = GlobalPos.of(server.dimension(), worldPosition);
        RoleAlerts.raise(server.getServer(), RoleBook.POLICE_ROLE_ID, AlertKind.ALARM, name, at, null, true);
        PoliceJournal.get(server.getServer()).add(EconomyClock.now(), PoliceAction.ALARM, new UUID(0L, 0L), name, owner,
                ownerName, server.dimension().location().toString(), worldPosition.getX(), worldPosition.getY(),
                worldPosition.getZ(), "alarme");
        return true;
    }

    /** L'étiquette suit l'objet (le propriétaire, non : le nouveau poseur le devient). */
    @Override
    public CompoundTag wearTag() {
        CompoundTag tag = super.wearTag();
        if (!label.isEmpty()) {
            tag.putString(TAG_LABEL, label);
        }
        return tag;
    }

    @Override
    public boolean isFactoryFresh() {
        return super.isFactoryFresh() && label.isEmpty();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!label.isEmpty()) {
            tag.putString(TAG_LABEL, label);
        }
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
            tag.putString(TAG_OWNER_NAME, ownerName);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        label = AlertRules.cleanLabel(tag.getString(TAG_LABEL), AlertRules.MAX_LABEL);
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        ownerName = tag.getString(TAG_OWNER_NAME);
    }
}
