package dev.oneforallsurvival.hospital.ward;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La perfusion (lot M6, feature 44) : un médecin pose un kit ({@code oneforallsurvival:perfusion_kits}, celui
 * d'Hospitals) sur la perche, clic droit kit en main ; accroupi à mains vides il le reprend avec le temps qu'il reste ; un
 * clic à main vide dit où elle en est. Le temps restant voyage sur la pile elle-même : un kit repris, tombé avec sa perche
 * ou passé d'un coffret à l'autre ne se recharge pas. La case vit dans le coffret qui alimente la perche.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class PerfusionService {

    public static final String KEY = "message.oneforallsurvival.iv.";
    public static final String TOOLTIP = "tooltip.oneforallsurvival.iv_remaining";
    /** Les tics de perfusion restants, sur la pile posée ou reprise. */
    public static final String TAG_TICKS = "oneforallsurvival_iv_ticks";

    private PerfusionService() {}

    private static final class Kits {
        private static final TagKey<Item> TAG = TagKey.create(Registries.ITEM,
                new ResourceLocation(OneForAllSurvival.MODID, "perfusion_kits"));
    }

    public static void bind() {
        StationEvents.register(StationKind.IV_STAND, new Handler());
    }

    public static boolean isKit(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Kits.TAG);
    }

    /** Les tics qu'il reste à ce kit : la durée pleine tant qu'il n'a pas servi, jamais plus. */
    public static int remaining(ItemStack stack) {
        int full = HospitalConfig.ivSeconds() * 20;
        if (stack.getTag() == null || !stack.getTag().contains(TAG_TICKS)) {
            return full;
        }
        return Math.max(0, Math.min(full, stack.getTag().getInt(TAG_TICKS)));
    }

    /** Le kit posé sur cette perche, vide sinon. */
    public static ItemStack kit(ServerLevel level, BlockPos pos) {
        return PoweredRooms.owner(level, pos).flatMap(cabinet -> cabinet.knownStation(pos))
                .filter(data -> data.slots() > 0).map(data -> data.get(0)).orElse(ItemStack.EMPTY);
    }

    /** Une perfusion coule-t-elle ici (kit posé, perche sous courant) ? */
    static boolean running(ServerLevel level, BlockPos pos) {
        return PoweredRooms.isPowered(level, pos) && !kit(level, pos).isEmpty();
    }

    /** Un tic de perfusion donné à un patient ; vrai quand ce tic a vidé le kit. */
    static boolean drain(ServerLevel level, BlockPos pos) {
        Optional<CabinetBlockEntity> owner = PoweredRooms.owner(level, pos);
        Optional<StationData> data = owner.flatMap(cabinet -> cabinet.knownStation(pos)).filter(d -> d.slots() > 0);
        if (data.isEmpty()) {
            return false;
        }
        ItemStack kit = data.get().get(0);
        if (kit.isEmpty()) {
            return false;
        }
        int left = PerfusionRules.tick(remaining(kit), true, true);
        if (left <= 0) {
            data.get().set(0, ItemStack.EMPTY);
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8f, 0.8f);
            changed(level, owner.get());
            return true;
        }
        kit.getOrCreateTag().putInt(TAG_TICKS, left);
        owner.get().stationChanged();
        return false;
    }

    /** La case a changé : à sauvegarder, et à montrer aux clients (le voyant de la perche). */
    private static void changed(ServerLevel level, CabinetBlockEntity cabinet) {
        cabinet.stationChanged();
        BlockState state = cabinet.getBlockState();
        level.sendBlockUpdated(cabinet.getBlockPos(), state, state, 3);
    }

    /** « 4 min 12 s ». */
    public static Component duration(int ticks) {
        int seconds = (ticks + 19) / 20;
        return Component.translatable("time.oneforallsurvival.minutes_seconds", seconds / 60,
                String.format(java.util.Locale.ROOT, "%02d", seconds % 60));
    }

    private static final class Handler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            Optional<CabinetBlockEntity> owner = PoweredRooms.owner(level, pos);
            Optional<StationData> data = owner.flatMap(cabinet -> cabinet.stationData(pos));
            if (data.isEmpty()) {
                HospitalAccess.tell(player, HospitalAccess.Access.NO_POWER);
                return;
            }
            ItemStack placed = data.get().get(0);
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            if (player.isShiftKeyDown() && held.isEmpty()) {
                take(player, level, owner.get(), data.get());
            } else if (isKit(held)) {
                place(player, level, pos, owner.get(), data.get());
            } else if (placed.isEmpty()) {
                player.sendSystemMessage(Component.translatable(KEY + "none"));
            } else {
                String key = PoweredRooms.isPowered(level, pos) ? "status" : "status_off";
                player.sendSystemMessage(Component.translatable(KEY + key, duration(remaining(placed))));
            }
        }

        private void place(ServerPlayer player, ServerLevel level, BlockPos pos, CabinetBlockEntity cabinet,
                StationData data) {
            if (!data.get(0).isEmpty()) {
                player.sendSystemMessage(Component.translatable(KEY + "already"));
                return;
            }
            if (!PoweredRooms.isPowered(level, pos)) {
                HospitalAccess.tell(player, HospitalAccess.Access.NO_POWER);
                return;
            }
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack kit = held.copyWithCount(1);
            held.shrink(1);
            int left = remaining(kit);
            kit.getOrCreateTag().putInt(TAG_TICKS, left);
            data.set(0, kit);
            changed(level, cabinet);
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8f, 1.2f);
            player.sendSystemMessage(Component.translatable(KEY + "placed", duration(left)));
        }

        private void take(ServerPlayer player, ServerLevel level, CabinetBlockEntity cabinet, StationData data) {
            ItemStack kit = data.get(0);
            if (kit.isEmpty()) {
                player.sendSystemMessage(Component.translatable(KEY + "none"));
                return;
            }
            data.set(0, ItemStack.EMPTY);
            changed(level, cabinet);
            Component left = duration(remaining(kit));
            if (!player.getInventory().add(kit)) {
                player.drop(kit, false);
            }
            player.sendSystemMessage(Component.translatable(KEY + "taken", left));
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.getTag() != null && stack.getTag().contains(TAG_TICKS) && isKit(stack)) {
            event.getToolTip().add(Math.min(1, event.getToolTip().size()),
                    Component.translatable(TOOLTIP, duration(remaining(stack))));
        }
    }
}
