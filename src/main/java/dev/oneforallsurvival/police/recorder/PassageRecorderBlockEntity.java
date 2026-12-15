package dev.oneforallsurvival.police.recorder;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.alert.AlertRules;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.recorder.RecorderLog.Seen;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayer;

/**
 * L'enregistreur de passage (cahier du policier, feature 66 ; lot P5, tâche 5) : une machine électrique du socle (FE, usure,
 * pannes) qui surveille une zone réglable et note chaque joueur qui y entre, avec l'heure. Sous une cagoule, une citrouille
 * ou un masque (tag {@code oneforallsurvival:recorder_masks}), il note « inconnu masqué » sans nom. Une coupure ou une panne
 * laisse un <b>trou</b> visible au registre. Il émet une impulsion de redstone à chaque entrée, sous courant seulement :
 * on peut le relier à un transmetteur d'alarme. Le registre est dans {@link RecorderLog}.
 */
public final class PassageRecorderBlockEntity extends ElectricMachineBlockEntity {

    /** Les objets de tête qui cachent le visage pour l'enregistreur (le tag s'étend par datapack). */
    public static final TagKey<Item> MASKS = TagKey.create(Registries.ITEM,
            new ResourceLocation("oneforallsurvival", "recorder_masks"));

    /** La zone est relue tous les ce nombre de ticks, tant que l'enregistreur tourne. */
    static final int SCAN_PERIOD = 5;

    private static final String TAG_LOG = "log";
    private static final String TAG_ZONE_X = "zone_x";
    private static final String TAG_ZONE_Y = "zone_y";
    private static final String TAG_ZONE_Z = "zone_z";
    private static final String TAG_OWNER = "owner";
    private static final String TAG_OWNER_NAME = "owner_name";

    private RecorderLog log = new RecorderLog();
    private Zone zone = clampedDefault();
    @Nullable
    private UUID owner;
    private String ownerName = "";
    /** Ticks qu'il reste à l'impulsion de redstone ; non sauvegardé. */
    private int pulseLeft;

    public PassageRecorderBlockEntity(BlockPos pos, BlockState state) {
        super(PoliceRegistry.PASSAGE_RECORDER_BE.get(), pos, state, AlertConfig.recorderCapacity(), TOWN_MAX_RECEIVE);
    }

    private static Zone clampedDefault() {
        return clamp(RecorderRules.DEFAULT_ZONE);
    }

    /** Une zone ramenée sous les maxima réglés. */
    public static Zone clamp(Zone wanted) {
        return RecorderRules.clamp(wanted.x(), wanted.y(), wanted.z(), AlertConfig.recorderMaxX(),
                AlertConfig.recorderMaxY(), AlertConfig.recorderMaxZ());
    }

    @Override
    protected boolean wantsToWork() {
        return true;
    }

    @Override
    protected int energyPerTick() {
        return AlertConfig.recorderEnergyPerTick();
    }

    @Override
    protected void workTick() {}

    // --- Qui, quoi ---------------------------------------------------------------------------------------------------

    public Zone zone() {
        return zone;
    }

    /** Règle la zone (bornée) ; la zone neuve se relit sans rien noter. */
    public void setZone(Zone wanted) {
        zone = clamp(wanted);
        log.resync(present());
        setChanged();
    }

    public RecorderLog log() {
        return log;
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

    public String ownerName() {
        return ownerName;
    }

    /** Il tourne : sous courant, hors panne. */
    public boolean isRecording() {
        return state() == MachineState.RUNNING;
    }

    /** L'impulsion de redstone est en cours (lue par le bloc). */
    public boolean isPulsing() {
        return pulseLeft > 0;
    }

    /** Ce joueur a-t-il le visage caché pour l'enregistreur ? */
    public static boolean isMasked(ServerPlayer player) {
        return NameVisibility.hidesName(player) || player.getItemBySlot(EquipmentSlot.HEAD).is(MASKS);
    }

    private List<Seen> present() {
        if (level == null) {
            return List.of();
        }
        List<Seen> seen = new ArrayList<>();
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, RecorderRules.box(worldPosition, zone),
                p -> p.isAlive() && !p.isSpectator() && !(p instanceof FakePlayer))) {
            seen.add(new Seen(p.getUUID(), RoleAlerts.publicName(p), isMasked(p)));
        }
        return seen;
    }

    // --- Le tick -----------------------------------------------------------------------------------------------------

    @Override
    protected void afterTick(Level level, MachineState tickState) {
        boolean recording = tickState == MachineState.RUNNING;
        long gameTime = level.getGameTime();
        if (recording && pulseLeft > 0) {
            pulseLeft--;
        } else if (!recording) {
            pulseLeft = 0;
        }
        if (!recording || log.gapOpen() || gameTime % SCAN_PERIOD == 0) {
            int added = log.step(EconomyClock.now(), recording, recording ? present() : List.of(),
                    AlertConfig.recorderGapSeconds() * 1000L, AlertConfig.recorderMaxLines());
            if (added > 0) {
                pulseLeft = AlertConfig.recorderPulseTicks();
                setChanged();
            } else if (!recording && gameTime % 20 == 0) {
                // La coupure en cours (son début) doit survivre à un arrêt du serveur.
                setChanged();
            }
        }
        // Le signal de redstone suit l'impulsion, sous courant seulement ; le changement prévient les voisins
        // (le transmetteur d'alarme relié par exemple).
        boolean powered = recording && pulseLeft > 0;
        BlockState current = level.getBlockState(worldPosition);
        if (current.is(getBlockState().getBlock()) && current.getValue(PassageRecorderBlock.POWERED) != powered) {
            level.setBlock(worldPosition, current.setValue(PassageRecorderBlock.POWERED, powered), Block.UPDATE_ALL);
        }
    }

    // --- Objet et sauvegarde ----------------------------------------------------------------------------------------

    /** La zone suit l'objet ; le registre et le propriétaire, non. */
    @Override
    public CompoundTag wearTag() {
        CompoundTag tag = super.wearTag();
        tag.putInt(TAG_ZONE_X, zone.x());
        tag.putInt(TAG_ZONE_Y, zone.y());
        tag.putInt(TAG_ZONE_Z, zone.z());
        return tag;
    }

    @Override
    public boolean isFactoryFresh() {
        return super.isFactoryFresh() && zone.equals(clampedDefault());
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_LOG, log.save());
        tag.putInt(TAG_ZONE_X, zone.x());
        tag.putInt(TAG_ZONE_Y, zone.y());
        tag.putInt(TAG_ZONE_Z, zone.z());
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
            tag.putString(TAG_OWNER_NAME, ownerName);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        log = RecorderLog.load(tag.contains(TAG_LOG) ? tag.getCompound(TAG_LOG) : null);
        log.trim(AlertConfig.recorderMaxLines());
        if (tag.contains(TAG_ZONE_X)) {
            zone = clamp(new Zone(tag.getInt(TAG_ZONE_X), tag.getInt(TAG_ZONE_Y), tag.getInt(TAG_ZONE_Z)));
        }
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        ownerName = tag.getString(TAG_OWNER_NAME);
    }
}
