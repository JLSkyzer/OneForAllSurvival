package dev.oneforallsurvival.hospital.station;

import dev.oneforallsurvival.hospital.lying.LyingService;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * Le clic droit sur une station : une fois le coffret branché, un bloc d'Hospitals de la liste n'a plus son geste
 * d'origine (la centrifugeuse n'ouvre plus son menu sans courant) mais celui du mod. Écouteur de priorité haute, côté
 * serveur et côté client (le client connaît les stations par {@link StationCatalog}) : il annule le clic des deux mains
 * et, à la main principale seulement, vérifie le droit ({@link HospitalAccess}) puis remet le geste à la station.
 *
 * <p>Seuls les genres qui ont un geste (ou dont Hospitals avait un menu à écarter) interceptent : un support de
 * radiographie ou un négatoscope sans geste laisse poser un bloc contre lui. Accroupi avec un objet en main, le clic
 * garde son sens ordinaire (poser un bloc), comme pour tout bloc.
 */
public final class StationEvents {

    /** Le geste d'une station, branché par la tâche qui l'écrit ; appelé côté serveur, droit vérifié. */
    public interface Handler {
        /** Clic droit à la main principale. */
        void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind);

        /** Un geste du client (paquet) ; vrai s'il est pris en compte. */
        default boolean action(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind, int action) {
            return false;
        }
    }

    private static final Map<StationKind, Handler> HANDLERS = new ConcurrentHashMap<>();

    private StationEvents() {}

    /** Branche le geste d'un genre (un seul par genre : le dernier remplace). */
    public static void register(StationKind kind, Handler handler) {
        HANDLERS.put(kind, handler);
    }

    public static void unregister(StationKind kind) {
        HANDLERS.remove(kind);
    }

    public static Optional<Handler> handlerOf(StationKind kind) {
        return Optional.ofNullable(HANDLERS.get(kind));
    }

    /** Remet le geste d'un paquet au gestionnaire du genre ; faux sans gestionnaire. */
    public static boolean dispatchAction(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind,
            int action) {
        Handler handler = HANDLERS.get(kind);
        return handler != null && handler.action(player, level, pos, kind, action);
    }

    /**
     * Un allongé qui mange, boit ou avale en regardant un appareil (son lit, le moniteur) : le clic n'est pas pour
     * l'appareil. {@code LyingService} tranche (au lit oui, sur la table non) et n'utilise pas le bloc.
     */
    private static boolean eatingInBed(Player player) {
        ItemStack held = player.getMainHandItem().isEmpty() ? player.getOffhandItem() : player.getMainHandItem();
        return LyingService.isLying(player) && LyingService.consumable(held) && !LyingService.isAnaesthetised(player);
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        if (player.isSpectator() || eatingInBed(player)) {
            return;
        }
        Optional<StationKind> found = StationCatalog.kindOf(level.getBlockState(event.getPos()));
        if (found.isEmpty()) {
            return;
        }
        StationKind kind = found.get();
        Handler handler = HANDLERS.get(kind);
        if (handler == null && !kind.replacesHospitalsUse()) {
            return;
        }
        if (player.isShiftKeyDown() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())) {
            return;
        }
        // Les deux mains et les deux côtés : ni le menu d'Hospitals ni l'usage d'un objet ne doivent suivre.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide || event.getHand() != InteractionHand.MAIN_HAND
                || !(player instanceof ServerPlayer serverPlayer) || serverPlayer instanceof FakePlayer
                || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (HospitalAccess.require(serverPlayer, serverLevel, event.getPos(), kind) == HospitalAccess.Access.OK
                && handler != null) {
            handler.use(serverPlayer, serverLevel, event.getPos(), kind);
        }
    }
}
