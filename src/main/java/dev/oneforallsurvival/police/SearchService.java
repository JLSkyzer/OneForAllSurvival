package dev.oneforallsurvival.police;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.NetworkHooks;

/**
 * La fouille d'un menotté (lot P1, tâche 8) : lecture seule de son sac, de son armure et de ses mains
 * ({@link SearchMenu}), et la confiscation d'une case dans un sac de preuves scellé. La confiscation relit la case du
 * fouillé et la compare à ce que le policier voyait ; elle prend un sac vide à l'inventaire du policier : aucun objet
 * n'est créé ni détruit. L'argent n'entre pas dans un sac. Un sac déjà scellé se saisit tel quel.
 *
 * <p>Fil du serveur seulement.
 */
public final class SearchService {

    /** Le résultat d'une ouverture ({@code OPENED}) ou d'une confiscation ({@code DONE}), ou ce qui l'empêche. */
    public enum Outcome { OPENED, DONE, NOT_ALLOWED, TOO_FAR, NOT_CUFFED, CHANGED, GONE, FULL, MONEY, BAG, NO_BAG }

    private static final String KEY = PoliceRestraints.KEY;
    private static final String MESSAGE = KEY + "search.";
    private static final String TITLE = "gui.oneforallsurvival.police.search.title";

    private SearchService() {}

    // --- Ouvrir ----------------------------------------------------------------------------------------------------

    /**
     * Accroupi, main principale vide, clic droit d'un policier sur un menotté. Branché avant les autres écouteurs : ce
     * même geste propose sinon un échange ({@code /trade}). Un clé dans l'autre main garde la sienne ; un joueur qui
     * n'est pas de la police, ou lui-même contraint, garde le clic ordinaire.
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || !(event.getEntity() instanceof ServerPlayer police)
                || !(event.getTarget() instanceof ServerPlayer target) || !police.isShiftKeyDown()
                || police.getOffhandItem().is(PoliceRegistry.HANDCUFFS_KEY.get()) || !Restraint.isCuffed(target)
                || !RoleGate.canDoPoliceWork(police)
                || PoliceRestraints.level(police) != RestraintRules.Level.FREE) {
            return;
        }
        open(police, target);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
    }

    /** Ouvre la fouille : une ligne au journal et au casier par ouverture. */
    public static Outcome open(ServerPlayer police, ServerPlayer target) {
        if (police == target || !RoleGate.requirePolice(police) || DownedService.isDowned(police)
                || PoliceRestraints.level(police) != RestraintRules.Level.FREE
                || !PoliceRestraints.mayAct(police, target)) {
            return Outcome.NOT_ALLOWED;
        }
        Outcome refusal = refusal(police, target);
        if (refusal != null) {
            if (refusal == Outcome.TOO_FAR) {
                police.displayClientMessage(
                        Component.translatable(KEY + "too_far", PoliceLog.visibleName(target)), true);
            }
            return refusal;
        }
        // Un second paquet du même clic ne rouvre rien et n'écrit pas une seconde ligne.
        if (police.containerMenu instanceof SearchMenu menu && menu.searches(target)) {
            return Outcome.OPENED;
        }
        Component name = PoliceLog.visibleName(target);
        NetworkHooks.openScreen(police, new SimpleMenuProvider(
                (id, inventory, player) -> SearchMenu.server(id, police, target),
                Component.translatable(TITLE, name)));
        PoliceLog.gesture(police, target, PoliceAction.SEARCH, "Fouille");
        police.sendSystemMessage(Component.translatable(MESSAGE + "started", name));
        target.sendSystemMessage(Component.translatable(MESSAGE + "you", police.getDisplayName()));
        sound(target, SoundEvents.ARMOR_EQUIP_LEATHER);
        return Outcome.OPENED;
    }

    /**
     * Ce qui empêche ce policier de fouiller cette personne en ce moment, ou {@code null}. Sans message : l'écran ouvert
     * le relit à chaque tic.
     */
    @Nullable
    static Outcome refusal(ServerPlayer police, @Nullable ServerPlayer target) {
        if (!RoleGate.canDoPoliceWork(police) || DownedService.isDowned(police)
                || PoliceRestraints.level(police) != RestraintRules.Level.FREE) {
            return Outcome.NOT_ALLOWED;
        }
        if (target == null || !target.isAlive()
                || police.server.getPlayerList().getPlayer(target.getUUID()) != target) {
            return Outcome.GONE;
        }
        if (DownedService.isDowned(target)) {
            return Outcome.NOT_ALLOWED;
        }
        if (!Restraint.isCuffed(target)) {
            return Outcome.NOT_CUFFED;
        }
        return police.level() != target.level() || police.distanceTo(target) > PoliceConfig.actionReach()
                ? Outcome.TOO_FAR : null;
    }

    // --- Confisquer ------------------------------------------------------------------------------------------------

    /**
     * Confisque la pile entière de la case {@code slot} (0 à 40, numérotation de l'inventaire du joueur) si elle est
     * toujours celle que le policier voyait ({@code seen}). Elle entre dans un sac scellé fait d'un sac vide du policier.
     */
    public static Outcome confiscate(ServerPlayer police, UUID targetId, int slot, ItemStack seen) {
        ServerPlayer target = police.server.getPlayerList().getPlayer(targetId);
        Outcome refusal = refusal(police, target);
        if (refusal != null) {
            return refusal;
        }
        Inventory theirs = target.getInventory();
        if (slot < 0 || slot >= theirs.getContainerSize()) {
            return Outcome.CHANGED;
        }
        ItemStack content = theirs.getItem(slot);
        if (content.isEmpty() || !ItemStack.matches(content, seen)) {
            return Outcome.CHANGED;
        }
        if (EvidenceBag.isSealed(content)) {
            return seizeBag(police, target, slot, content);
        }
        EvidenceBag.Refusal money = EvidenceBag.refusal(new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()), content);
        if (money == EvidenceBag.Refusal.MONEY) {
            return Outcome.MONEY;
        }
        if (money == EvidenceBag.Refusal.BAG) {
            return Outcome.BAG;
        }
        Inventory mine = police.getInventory();
        // Un sac seul dans sa case cède sa place au sac scellé ; d'une pile, il faut une case libre de plus.
        int free = mine.getFreeSlot();
        int bagSlot = -1;
        boolean anyBag = false;
        for (int i = 0; i < mine.getContainerSize() && bagSlot < 0; i++) {
            ItemStack stack = mine.getItem(i);
            if (EvidenceBag.refusal(stack, content) != EvidenceBag.Refusal.NONE) {
                continue;
            }
            anyBag = true;
            if (stack.getCount() == 1 || free >= 0) {
                bagSlot = i;
            }
        }
        if (bagSlot < 0) {
            return anyBag ? Outcome.FULL : Outcome.NO_BAG;
        }
        long now = EconomyClock.now();
        String caseNumber = CriminalRecords.get(police.server)
                .nextCaseNumber(Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).getYear());
        ItemStack bag = mine.getItem(bagSlot);
        ItemStack sealed = EvidenceBag.seal(bag, content, police, caseNumber, now);
        if (sealed.isEmpty()) {
            return Outcome.NOT_ALLOWED;
        }
        int count = content.getCount();
        Component what = content.getHoverName();
        // Avant de prendre l'objet : une cagoule confisquée n'entre pas au casier de celui qu'elle masquait.
        PoliceLog.gesture(police, target, PoliceAction.CONFISCATE, "Confiscation : " + count + " × "
                + content.getItem().builtInRegistryHolder().key().location() + " — sac " + caseNumber);
        theirs.setItem(slot, ItemStack.EMPTY);
        if (bag.getCount() == 1) {
            mine.setItem(bagSlot, sealed);
        } else {
            bag.shrink(1);
            mine.setItem(free, sealed);
        }
        police.sendSystemMessage(Component.translatable(MESSAGE + "seized", count, what, caseNumber));
        target.sendSystemMessage(Component.translatable(MESSAGE + "seized_you", police.getDisplayName(), count, what));
        sound(target, SoundEvents.ARMOR_EQUIP_GENERIC);
        return Outcome.DONE;
    }

    /**
     * Un sac de preuves déjà scellé se saisit tel quel : aucun sac vide consommé, la pile change de porteur, le policier
     * entre dans sa chaîne de garde.
     */
    private static Outcome seizeBag(ServerPlayer police, ServerPlayer target, int slot, ItemStack bag) {
        Inventory mine = police.getInventory();
        int free = mine.getFreeSlot();
        if (free < 0) {
            return Outcome.FULL;
        }
        String caseNumber = EvidenceBag.caseNumber(bag);
        PoliceLog.gesture(police, target, PoliceAction.CONFISCATE, "Saisie du sac scellé " + caseNumber + " : "
                + EvidenceBag.contentCount(bag) + " × " + EvidenceBag.contentId(bag));
        target.getInventory().setItem(slot, ItemStack.EMPTY);
        mine.setItem(free, bag);
        EvidenceBag.noteHolder(bag, police, EconomyClock.now());
        police.sendSystemMessage(Component.translatable(MESSAGE + "seized_bag", caseNumber));
        target.sendSystemMessage(Component.translatable(MESSAGE + "seized_bag_you", police.getDisplayName(), caseNumber));
        sound(target, SoundEvents.ARMOR_EQUIP_GENERIC);
        return Outcome.DONE;
    }

    private static void sound(ServerPlayer at, SoundEvent sound) {
        at.serverLevel().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
