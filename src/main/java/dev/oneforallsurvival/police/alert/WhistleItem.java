package dev.oneforallsurvival.police.alert;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.RestraintRules;
import dev.oneforallsurvival.role.RoleBook;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le sifflet (cahier du policier, feature 64 ; lot P5, tâche 2) : fabriqué à l'établi de policier, distribué ou vendu aux
 * habitants, il n'exige aucun rôle. Un coup de sifflet lève une alerte avec repère aux policiers connectés ({@link
 * RoleAlerts}) : le nom de l'appelant tel que ses voisins le lisent (« Inconnu masqué » sous une cagoule) et la distance,
 * jusqu'à ce qu'un policier réponde, arrive, ou que l'alerte expire. Un délai entre deux coups évite les abus
 * ({@link AlertConfig#whistleCooldownSeconds()}) ; chaque coup s'inscrit au journal. Refusé à un joueur à terre, menotté
 * ou étourdi (aucun usage d'objet). L'appelant n'apprend jamais si un policier est connecté.
 */
public final class WhistleItem extends Item {

    public static final String MESSAGE = "message.oneforallsurvival.whistle.";

    /** Ce qu'un coup de sifflet a donné. */
    public enum Blow { SOUNDED, COOLING, NOT_ALLOWED }

    private static final Map<UUID, Long> LAST = new HashMap<>();

    public WhistleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer caller)) {
            return InteractionResultHolder.consume(stack);
        }
        Blow blow = blow(caller);
        if (blow == Blow.SOUNDED) {
            caller.getCooldowns().addCooldown(this, AlertConfig.whistleCooldownSeconds() * 20);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    /** Un coup de sifflet de ce joueur. Tout se décide ici, côté serveur. */
    public static Blow blow(ServerPlayer caller) {
        if (caller instanceof FakePlayer || DownedService.isDowned(caller)
                || !PoliceRestraints.may(caller, RestraintRules.Gesture.USE_ITEM)) {
            return Blow.NOT_ALLOWED;
        }
        ServerLevel level = caller.serverLevel();
        long now = caller.server.overworld().getGameTime();
        long cooldown = AlertConfig.whistleCooldownSeconds() * 20L;
        long last = LAST.getOrDefault(caller.getUUID(), -1L);
        if (!AlertRules.mayCall(last, now, cooldown)) {
            caller.displayClientMessage(Component.translatable(MESSAGE + "cooling",
                    AlertRules.secondsToWait(last, now, cooldown)), true);
            return Blow.COOLING;
        }
        LAST.put(caller.getUUID(), now);
        level.playSound(null, caller.getX(), caller.getY(), caller.getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(),
                SoundSource.PLAYERS, 3.0f, 1.9f);
        String name = RoleAlerts.publicName(caller);
        RoleAlerts.raise(caller.server, RoleBook.POLICE_ROLE_ID, AlertKind.WHISTLE, name,
                GlobalPos.of(level.dimension(), caller.blockPosition()), caller.getUUID(), true);
        PoliceJournal.record(caller, null, PoliceAction.WHISTLE, "sifflet");
        caller.displayClientMessage(Component.translatable(MESSAGE + "blown"), true);
        return Blow.SOUNDED;
    }

    /** Le dernier coup de ce joueur, pour les essais ({@code -1} : jamais). */
    @Nullable
    public static Long lastBlow(UUID player) {
        return LAST.get(player);
    }

    /** Pour les essais : oublie les délais. */
    public static void forgetCooldowns() {
        LAST.clear();
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.whistle.use")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
