package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleTeams;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * La réserve des soins médicaux (cahier du médecin, §4) : un objet du tag {@code oneforallsurvival:medical_care} ne
 * sert qu'au médecin (ou à l'équipe), sur soi comme sur un autre joueur ; un faux joueur (déployeur) jamais. Les
 * premiers secours restent libres, et soigner un animal reste ouvert à tous.
 *
 * <p>Trois portes : le clic droit avec l'objet ({@code RightClickItem} : sur soi, ou sur ce que le joueur regarde
 * accroupi pour les objets de Medical Remedies), le clic droit sur un joueur ({@code EntityInteract}), le coup porté à
 * un joueur ({@code AttackEntityEvent} : seringue d'Hospitals qui prélève). Le serveur seul juge et prévient, une fois
 * par geste ; le client annule aussi quand l'équipe de rôle qu'il voit refuse, pour ne pas lancer l'animation.
 */
public final class CareGate {

    /** Portée du regard des objets de Medical Remedies ({@code FirstAidItem.useDistance}, relevé F7). */
    static final double LOOK_REACH = 5.0;
    /**
     * Un geste refusé arrive souvent en deux paquets du même clic (joueur visé, puis objet utilisé) : un seul message
     * pour les refus d'un même joueur à moins de ce nombre de tics.
     */
    static final long MESSAGE_GAP_TICKS = 10;

    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();

    private CareGate() {}

    /** Ce joueur peut-il se servir de cet objet ? Faux joueur : non ; premiers secours : oui ; soin médical : médecin. */
    public static boolean mayUse(ServerPlayer user, CareItem item) {
        if (user instanceof FakePlayer) {
            return false;
        }
        return item.level() == CareLevel.FIRST_AID || RoleGate.canDoDoctorWork(user);
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (CareItems.levelOf(stack).orElse(null) != CareLevel.MEDICAL) {
            return;
        }
        if (player instanceof ServerPlayer sp) {
            Optional<CareItem> item = CareItems.get(stack);
            if (item.isEmpty() || mayUse(sp, item.get())) {
                return;
            }
            // Un objet qui vise ce que le joueur regarde accroupi soigne alors cet animal : Medical Remedies garde la main.
            if (item.get().ownFlow() && !(sp instanceof FakePlayer) && targetsAnimal(sp)) {
                return;
            }
            refuse(event, sp);
        } else if (event.getLevel().isClientSide() && clientRefuses(player) && !targetsAnimal(player)) {
            cancel(event);
        }
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof Player) {
            gate(event, event.getEntity(), event.getItemStack());
        }
    }

    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getTarget() instanceof Player)) {
            return;
        }
        Player player = event.getEntity();
        ItemStack stack = player.getMainHandItem();
        if (CareItems.levelOf(stack).orElse(null) != CareLevel.MEDICAL) {
            return;
        }
        if (player instanceof ServerPlayer sp) {
            Optional<CareItem> item = CareItems.get(stack);
            if (item.isPresent() && !mayUse(sp, item.get())) {
                event.setCanceled(true);
                tell(sp);
            }
        } else if (player.level().isClientSide() && clientRefuses(player)) {
            event.setCanceled(true);
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_MESSAGE.remove(event.getEntity().getUUID());
    }

    private static void gate(PlayerInteractEvent event, Player player, ItemStack stack) {
        if (CareItems.levelOf(stack).orElse(null) != CareLevel.MEDICAL) {
            return;
        }
        if (player instanceof ServerPlayer sp) {
            Optional<CareItem> item = CareItems.get(stack);
            if (item.isPresent() && !mayUse(sp, item.get())) {
                refuse(event, sp);
            }
        } else if (event.getLevel().isClientSide() && clientRefuses(player)) {
            cancel(event);
        }
    }

    private static void refuse(PlayerInteractEvent event, ServerPlayer player) {
        cancel(event);
        tell(player);
    }

    private static void cancel(PlayerInteractEvent event) {
        event.setCanceled(true);
        if (event instanceof PlayerInteractEvent.RightClickItem e) {
            e.setCancellationResult(InteractionResult.FAIL);
        } else if (event instanceof PlayerInteractEvent.EntityInteract e) {
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static void tell(ServerPlayer player) {
        if (player instanceof FakePlayer) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        Long last = LAST_MESSAGE.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < MESSAGE_GAP_TICKS) {
            return;
        }
        LAST_MESSAGE.put(player.getUUID(), now);
        player.sendSystemMessage(Component.translatable(RoleGate.DOCTOR_ONLY_KEY));
    }

    /**
     * Le client voit le rôle par l'équipe {@code ofas_<rôle>} ; il ne refuse que s'il est sûr (équipe d'un autre rôle,
     * pas l'équipe du serveur). L'équipe du maire ne dit pas son métier : le serveur tranche.
     */
    private static boolean clientRefuses(Player player) {
        if (player.hasPermissions(2)) {
            return false;
        }
        PlayerTeam team = player.getTeam() instanceof PlayerTeam t ? t : null;
        if (team == null || !team.getName().startsWith(RoleTeams.PREFIX)) {
            return false;
        }
        return !team.getName().equals(RoleTeams.teamName(RoleBook.DOCTOR_ROLE_ID));
    }

    /** Accroupi, le joueur regarde un vivant qui n'est pas un joueur (règle de visée de Medical Remedies, F7). */
    static boolean targetsAnimal(Player player) {
        if (!player.isShiftKeyDown()) {
            return false;
        }
        Entity looked = lookedAt(player, LOOK_REACH);
        return looked instanceof LivingEntity && !(looked instanceof Player);
    }

    /** Même calcul que {@code EntityUtils.getLookedAtEntity} de Medical Remedies 1.3.0.0 (relu par {@code javap}). */
    @Nullable
    static Entity lookedAt(Player player, double reach) {
        Vec3 eye = player.getEyePosition(1f);
        Vec3 look = player.getLookAngle().scale(reach);
        AABB box = player.getBoundingBox().expandTowards(look).inflate(1, 1, 1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, eye.add(look), box,
                e -> !e.isSpectator() && e.isPickable() && e != player, reach * reach);
        return hit != null ? hit.getEntity() : null;
    }
}
