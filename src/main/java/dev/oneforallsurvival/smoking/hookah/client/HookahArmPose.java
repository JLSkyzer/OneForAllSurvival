package dev.oneforallsurvival.smoking.hookah.client;

import javax.annotation.Nullable;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** La pose vue par les autres (et par soi en vue de dos ou de face) : pendant l'aspiration, le bec est à la bouche. */
public final class HookahArmPose implements IClientItemExtensions {

    private static final HumanoidModel.ArmPose MOUTH =
            HumanoidModel.ArmPose.create("ONEFORALLSURVIVAL_HOOKAH", false, (model, entity, arm) -> {
                int side = arm == HumanoidArm.RIGHT ? 1 : -1;
                ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                part.xRot = HookahMouth.armPitch(model.head.xRot);
                part.yRot = HookahMouth.armYaw(model.head.yRot, side);
                part.zRot = 0.0F;
            });

    @Override
    @Nullable
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return entity.isUsingItem() && entity.getUsedItemHand() == hand ? MOUTH : null;
    }
}
