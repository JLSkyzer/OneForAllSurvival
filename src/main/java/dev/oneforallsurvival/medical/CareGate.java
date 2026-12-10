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
import net.minecraft.world.InteractionHand;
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
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La réserve des soins médicaux (cahier du médecin, §4) : un objet du tag {@code oneforallsurvival:medical_care} ne
 * sert qu'au médecin (ou à l'équipe), sur soi comme sur un autre joueur ; un faux joueur (déployeur) jamais. Les
 * premiers secours restent libres, et soigner un animal reste ouvert à tous.
 *
 * <p>Trois portes : le clic droit avec l'objet ({@code RightClickItem} : sur soi, ou sur ce que le joueur regarde
 * accroupi pour les objets de Medical Remedies), le clic droit sur un joueur ({@code EntityInteract}), le coup porté à
 * un joueur ({@code AttackEntityEvent} : seringue d'Hospitals qui prélève). Le serveur seul juge et prévient, une fois
 * par geste ; le client annule aussi quand l'équipe de rôle qu'il voit refuse, pour ne pas lancer l'animation, et
 * quand le serveur prend le soin de l'objet sur ce joueur ({@link CareClientState#takesOver}, tâche 4) : ni animation
 * d'usage de Medical Remedies, ni écran de First Aid ; le paquet part quand même, le serveur ouvre l'écran de soin.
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

    /** Ce joueur peut-il se servir de cet objet ? Faux joueur ou joueur à terre : non ; premiers secours : oui ; soin médical : médecin. */
    public static boolean mayUse(ServerPlayer user, CareItem item) {
        if (user instanceof FakePlayer || DownedService.isDowned(user)) {
            return false;
        }
        return item.level() == CareLevel.FIRST_AID || RoleGate.canDoDoctorWork(user);
    }

    /**
     * Clic droit avec un objet de soin. Accroupi face à un animal, un objet de Medical Remedies le soigne lui-même. Sur
     * un joueur (soi, ou celui que le soignant regarde accroupi), le mod prend le soin ({@link #takesOver}) : il ouvre
     * le soin ciblé au lieu de laisser l'objet agir. Sinon, l'objet garde son geste (écran de First Aid sur soi, fiole,
     * gestes d'Hospitals), réservé au médecin s'il est médical.
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        Optional<CareLevel> level = CareItems.levelOf(stack);
        if (level.isEmpty()) {
            return;
        }
        if (player instanceof ServerPlayer sp) {
            Optional<CareItem> item = CareItems.get(stack);
            if (item.isEmpty()) {
                return;
            }
            Entity looked = sp.isShiftKeyDown() ? lookedAt(sp, LOOK_REACH) : null;
            if (looked instanceof LivingEntity && !(looked instanceof Player)) {
                // Un objet qui vise ce que le joueur regarde accroupi soigne alors cet animal : Medical Remedies garde la main.
                if (item.get().ownFlow() && !(sp instanceof FakePlayer)) {
                    return;
                }
                looked = null;
            }
            ServerPlayer patient = looked instanceof ServerPlayer other ? other : sp;
            if (takesOver(item.get(), patient == sp)) {
                treat(event, sp, patient, item.get());
            } else if (!mayUse(sp, item.get()) && level.get() == CareLevel.MEDICAL) {
                refuse(event, sp);
            }
        } else if (event.getLevel().isClientSide()) {
            Entity looked = player.isShiftKeyDown() ? lookedAt(player, LOOK_REACH) : null;
            boolean animal = looked instanceof LivingEntity && !(looked instanceof Player);
            if (!animal && CareClientState.takesOver(ForgeRegistries.ITEMS.getKey(stack.getItem()),
                    !(looked instanceof Player))) {
                taken(event);
            } else if (level.get() == CareLevel.MEDICAL && clientRefuses(player) && !animal) {
                cancel(event);
            }
        }
    }

    /**
     * Côté client : le serveur prend ce soin. Le geste s'arrête ici (le paquet d'usage part quand même, et le serveur
     * ouvre l'écran de soin), sans balancer le bras.
     */
    private static void taken(PlayerInteractEvent event) {
        event.setCanceled(true);
        if (event instanceof PlayerInteractEvent.RightClickItem e) {
            e.setCancellationResult(InteractionResult.CONSUME);
        } else if (event instanceof PlayerInteractEvent.EntityInteract e) {
            e.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    /** Clic droit sur un joueur : accroupi avec un objet qui soigne, le mod ouvre le soin ciblé de ce joueur. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player)) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof ServerPlayer patient
                && wantsRevive(sp, patient, event.getHand())) {
            revive(event, sp, patient);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof ServerPlayer patient
                && event.getItemStack().getItem() instanceof DefibrillatorItem && mayDefibrillate(sp)) {
            defibrillate(event, sp, patient);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer sp && event.getTarget() instanceof ServerPlayer patient
                && sp.isShiftKeyDown()) {
            Optional<CareItem> item = CareItems.get(event.getItemStack());
            if (item.isPresent() && takesOver(item.get(), false)) {
                treat(event, sp, patient, item.get());
                return;
            }
        } else if (event.getLevel().isClientSide() && event.getEntity().isShiftKeyDown()
                && CareClientState.takesOver(ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem()), false)) {
            taken(event);
            return;
        }
        gate(event, event.getEntity(), event.getItemStack());
    }

    /** Accroupi, les deux mains vides, clic droit sur un joueur à terre : le geste du relevage (Q1 du lot M2). */
    private static boolean wantsRevive(ServerPlayer healer, ServerPlayer patient, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && healer.isShiftKeyDown() && healer.getMainHandItem().isEmpty()
                && healer.getOffhandItem().isEmpty() && !DownedService.isDowned(healer) && DownedService.isDowned(patient);
    }

    /**
     * Le défibrillateur est réservé au médecin (ou à l'équipe), ni à terre ni faux joueur : les autres tombent sur la
     * porte des soins médicaux ({@link #gate}), qui les refuse (le défibrillateur est dans le tag, sans soin chiffré).
     */
    static boolean mayDefibrillate(ServerPlayer user) {
        return !(user instanceof FakePlayer) && !DownedService.isDowned(user) && RoleGate.canDoDoctorWork(user);
    }

    /** Le défibrillateur sur un joueur : le geste est pris par le mod. */
    private static void defibrillate(PlayerInteractEvent.EntityInteract event, ServerPlayer healer, ServerPlayer patient) {
        event.setCanceled(true);
        event.setCancellationResult(TreatmentService.startDefibrillation(healer, patient, event.getHand())
                ? InteractionResult.CONSUME : InteractionResult.FAIL);
    }

    /** Le relevage est réservé au médecin (ou à l'équipe) ; un citoyen est prévenu, un faux joueur jamais. */
    private static void revive(PlayerInteractEvent.EntityInteract event, ServerPlayer healer, ServerPlayer patient) {
        if (healer instanceof FakePlayer || !RoleGate.canDoDoctorWork(healer)) {
            tell(healer);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(TreatmentService.startRevive(healer, patient) ? InteractionResult.CONSUME
                : InteractionResult.FAIL);
    }

    /**
     * Le mod prend-il ce soin ? Sur soi : les objets à chemin propre ({@code own_flow}, Medical Remedies et le mod) ;
     * sur un autre joueur, aussi ceux de First Aid qui soignent (leur écran ne soigne que soi, fait E2).
     */
    static boolean takesOver(CareItem item, boolean self) {
        return item.ownFlow() || (!self && item.heal() > 0f);
    }

    /** Ouvre le soin ciblé ; refuse d'abord ce que ce soignant n'a pas le droit de faire (un message, médical seulement). */
    private static void treat(PlayerInteractEvent event, ServerPlayer healer, ServerPlayer patient, CareItem item) {
        if (!mayUse(healer, item)) {
            if (item.level() == CareLevel.MEDICAL) {
                refuse(event, healer);
            } else {
                cancel(event);
            }
            return;
        }
        event.setCanceled(true);
        boolean opened = TreatmentService.open(healer, patient, event.getHand());
        InteractionResult result = opened ? InteractionResult.CONSUME : InteractionResult.FAIL;
        if (event instanceof PlayerInteractEvent.RightClickItem e) {
            e.setCancellationResult(result);
        } else if (event instanceof PlayerInteractEvent.EntityInteract e) {
            e.setCancellationResult(result);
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
    public static Entity lookedAt(Player player, double reach) {
        Vec3 eye = player.getEyePosition(1f);
        Vec3 look = player.getLookAngle().scale(reach);
        AABB box = player.getBoundingBox().expandTowards(look).inflate(1, 1, 1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, eye.add(look), box,
                e -> !e.isSpectator() && e.isPickable() && e != player, reach * reach);
        return hit != null ? hit.getEntity() : null;
    }
}
