package dev.oneforallsurvival.substance;

import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleGate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Le charbon actif (feature 138) : un médecin le donne à un joueur. Il dégrise, coupe la montée et la descente de la
 * poussière d'épave, arrête l'herbe-songe, et s'inscrit au dossier. Il n'est pas préventif.
 */
public final class CharcoalItem extends Item {

    private static final String KEY = "message.oneforallsurvival.charcoal.";
    private static final double REACH = 3.0;

    public CharcoalItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer doctor && target instanceof ServerPlayer patient) {
            give(doctor, patient, player.getItemInHand(hand));
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    public static boolean give(ServerPlayer doctor, ServerPlayer patient, ItemStack stack) {
        if (!RoleGate.requireDoctor(doctor) || doctor == patient || doctor.level() != patient.level()
                || doctor.distanceTo(patient) > REACH) {
            return false;
        }
        if (!Substances.detox(patient)) {
            doctor.displayClientMessage(Component.translatable(KEY + "useless", patient.getDisplayName()), true);
            return false;
        }
        if (!doctor.getAbilities().instabuild) {
            stack.shrink(1);
        }
        MedicalRecords.write(patient, RecordText.detox(patient, doctor));
        doctor.displayClientMessage(Component.translatable(KEY + "given", patient.getDisplayName()), true);
        patient.sendSystemMessage(Component.translatable(KEY + "received", doctor.getDisplayName()));
        return true;
    }
}
