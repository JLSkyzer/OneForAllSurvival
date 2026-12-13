package dev.oneforallsurvival.mixin.client;

import dev.oneforallsurvival.hospital.client.LyingClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Revue M6 : à la première personne, un patient alité regarde depuis l'oreiller. Forge n'a pas d'événement pour la place
 * de la caméra (seulement ses angles) : elle est déplacée après son réglage. La règle est dans {@link LyingClient}.
 */
@Mixin(Camera.class)
public abstract class CameraLyingMixin {

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("TAIL"))
    private void oneforallsurvival$lieOnPillow(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
            float partialTick, CallbackInfo ci) {
        if (!detached) {
            setPosition(LyingClient.pillowEye(entity, getPosition()));
        }
    }
}
