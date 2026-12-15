package dev.oneforallsurvival.police.evidence;

import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceLog;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Le prélèvement d'une tache de sang (lot P4, feature 55). Réservé à la police (et à l'équipe) ; il faut voir la tache :
 * une lampe UV chargée dans l'autre main. Le policier à terre ne prélève pas. Chaque tache ne se prélève qu'une fois ;
 * l'écouvillon est consommé et rend un échantillon qui porte l'heure approximative des faits, jamais un nom. Chaque
 * prélèvement s'inscrit au journal (sans personne visée : le registre ne sait pas de qui est le sang).
 */
public final class SwabService {

    static final String MESSAGE = "message.oneforallsurvival.swab.";

    private SwabService() {}

    /** Vrai si un échantillon a été pris. Rien n'est écrit ni consommé sur un refus. */
    public static boolean take(ServerPlayer player, ItemStack swab, BlockPos clicked) {
        if (player instanceof FakePlayer || DownedService.isDowned(player) || !RoleGate.requirePolice(player)) {
            return false;
        }
        if (player.getCooldowns().isOnCooldown(swab.getItem())) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (!UvLampItem.lit(player.getOffhandItem()) && !UvLampItem.lit(player.getMainHandItem())) {
            player.displayClientMessage(Component.translatable(MESSAGE + "need_lamp"), true);
            return false;
        }
        BloodStains stains = BloodStains.get(player.server);
        long now = level.getGameTime();
        var dimension = level.dimension().location();
        Optional<BloodStains.Stain> found = Optional.empty();
        for (BlockPos candidate : new BlockPos[] {clicked, clicked.below()}) {
            found = stains.at(dimension, candidate, now);
            if (found.isPresent()) {
                break;
            }
        }
        if (found.isEmpty()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "nothing"), true);
            return false;
        }
        BloodStains.Stain stain = found.get();
        if (!stains.markSampled(dimension, stain.pos(), now)) {
            player.displayClientMessage(Component.translatable(MESSAGE + "already"), true);
            return false;
        }
        player.getCooldowns().addCooldown(swab.getItem(), PoliceConfig.bloodSampleCooldownSeconds() * 20);
        ItemStack sample = new ItemStack(PoliceRegistry.BLOOD_SAMPLE.get());
        BloodSampleItem.write(sample, StainRules.approximate(stain.epochMillis(), PoliceConfig.bloodSampleRoundMinutes()),
                stain.pos());
        if (!player.isCreative()) {
            swab.shrink(1);
        }
        if (!player.getInventory().add(sample)) {
            player.drop(sample, false);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.8f, 1.4f);
        PoliceLog.gesture(player, null, PoliceAction.SAMPLE,
                "prélèvement de sang à " + stain.pos().toShortString());
        player.displayClientMessage(Component.translatable(MESSAGE + "taken"), true);
        return true;
    }
}
