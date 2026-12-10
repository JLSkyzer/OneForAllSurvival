package dev.oneforallsurvival.police;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * Le sac de preuves. Vide en main principale, un objet en seconde main, clic droit : le policier scelle (numéro d'affaire,
 * ligne au journal). Scellé, clic droit accroupi : n'importe qui le descelle, définitivement (accroupi pour qu'un clic de
 * travers ne détruise pas une preuve). La chaîne de garde se remplit dès qu'un joueur a le sac dans son inventaire
 * ({@link #inventoryTick} ne tourne ni dans un coffre ni au sol, fait F7).
 *
 * <p>Le geste passe par l'événement de clic, pas par {@code use} : en créatif le jeu rétablit le nombre de la pile
 * renvoyée par {@code use}, ce qui recopierait un sac scellé et son contenu.
 */
public final class EvidenceBagItem extends Item {

    private static final String MESSAGE = PoliceRestraints.KEY + "bag.";
    private static final String TOOLTIP = "tooltip.oneforallsurvival.evidence.";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final int SHOWN_HOLDERS = 5;

    public EvidenceBagItem(Properties properties) {
        super(properties);
    }

    /** Un sac scellé ou descellé ne s'empile pas. */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return EvidenceBag.data(stack) == null ? super.getMaxStackSize(stack) : 1;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            EvidenceBag.noteHolder(stack, player, EconomyClock.now());
        }
    }

    // --- Les deux gestes -------------------------------------------------------------------------------------------

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack held = event.getItemStack();
        if (!held.is(PoliceRegistry.EVIDENCE_BAG.get())) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        boolean unseals = EvidenceBag.isSealed(held) && player.isShiftKeyDown();
        boolean seals = hand == InteractionHand.MAIN_HAND && EvidenceBag.data(held) == null
                && !player.getOffhandItem().isEmpty();
        if (!unseals && !seals) {
            return;
        }
        // Des deux côtés : sinon le client se servirait de l'objet de l'autre main (manger, lancer).
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (player instanceof ServerPlayer serverPlayer) {
            if (unseals) {
                unsealInHand(serverPlayer, held);
            } else {
                sealInHand(serverPlayer);
            }
        }
    }

    private static void sealInHand(ServerPlayer police) {
        if (!RoleGate.requirePolice(police)) {
            return;
        }
        ItemStack bag = police.getMainHandItem();
        ItemStack content = police.getOffhandItem();
        EvidenceBag.Refusal refusal = EvidenceBag.refusal(bag, content);
        if (refusal != EvidenceBag.Refusal.NONE) {
            if (refusal == EvidenceBag.Refusal.MONEY || refusal == EvidenceBag.Refusal.BAG) {
                police.displayClientMessage(
                        Component.translatable(MESSAGE + refusal.name().toLowerCase(Locale.ROOT)), true);
            }
            return;
        }
        long now = EconomyClock.now();
        String caseNumber = CriminalRecords.get(police.server)
                .nextCaseNumber(Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).getYear());
        ItemStack sealed = EvidenceBag.seal(bag, content, police, caseNumber, now);
        if (sealed.isEmpty()) {
            return;
        }
        String what = content.getCount() + " × " + content.getItem().builtInRegistryHolder().key().location();
        police.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        // La seconde main vient de se vider : le sac scellé a toujours une place.
        if (bag.getCount() == 1) {
            police.setItemInHand(InteractionHand.MAIN_HAND, sealed);
        } else {
            bag.shrink(1);
            police.setItemInHand(InteractionHand.OFF_HAND, sealed);
        }
        PoliceLog.gesture(police, null, PoliceAction.SEAL, "affaire " + caseNumber + " : " + what);
        police.displayClientMessage(Component.translatable(MESSAGE + "sealed", caseNumber), true);
    }

    private static void unsealInHand(ServerPlayer by, ItemStack bag) {
        if (by instanceof FakePlayer) {
            return;
        }
        ItemStack content = EvidenceBag.unseal(bag, by, EconomyClock.now());
        String caseNumber = EvidenceBag.caseNumber(bag);
        giveOrDrop(by, content);
        PoliceLog.gesture(by, null, PoliceAction.UNSEAL, "affaire " + caseNumber);
        by.displayClientMessage(Component.translatable(MESSAGE + "unsealed", caseNumber), true);
    }

    /** Dans l'inventaire, sinon aux pieds du joueur. En créatif, {@code add} sur un inventaire plein détruirait. */
    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getAbilities().instabuild || player.getInventory().getFreeSlot() >= 0) {
            player.getInventory().add(stack);
        }
        if (!stack.isEmpty()) {
            player.spawnAtLocation(stack);
        }
    }

    // --- Infobulle -------------------------------------------------------------------------------------------------

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        if (EvidenceBag.data(stack) == null) {
            lines.add(Component.translatable(TOOLTIP + "hint_seal").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        boolean sealed = EvidenceBag.isSealed(stack);
        List<EvidenceBag.Custody> chain = EvidenceBag.custody(stack);
        lines.add(Component.translatable(TOOLTIP + "case", EvidenceBag.caseNumber(stack))
                .withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable(TOOLTIP + (sealed ? "content" : "former"), EvidenceBag.contentCount(stack),
                EvidenceBag.contentName(stack)).withStyle(ChatFormatting.GRAY));
        if (!chain.isEmpty()) {
            EvidenceBag.Custody first = chain.get(0);
            lines.add(Component.translatable(TOOLTIP + "sealed_by", first.displayName(), time(first.time()))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(TOOLTIP + "custody").withStyle(ChatFormatting.GRAY));
            for (int i = Math.max(0, chain.size() - SHOWN_HOLDERS); i < chain.size(); i++) {
                lines.add(Component.translatable(TOOLTIP + "holder", chain.get(i).displayName(),
                        time(chain.get(i).time())).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        EvidenceBag.Custody by = EvidenceBag.unsealer(stack);
        if (by != null) {
            lines.add(Component.translatable(TOOLTIP + "unsealed_by", by.displayName(), time(by.time()))
                    .withStyle(EvidenceBag.unsealedByOutsider(stack) ? ChatFormatting.RED : ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable(TOOLTIP + "hint_unseal").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static String time(long millis) {
        return TIME.format(Instant.ofEpochMilli(millis));
    }
}
