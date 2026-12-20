package dev.oneforallsurvival.phone.client.camera;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * La touche du viseur : bascule entre photo et vidéo ({@code V} par défaut, réglable dans Contrôles, catégorie Lost
 * Island). Elle ne fait rien hors du viseur. Clic gauche : déclencheur ; clic droit : photo ou selfie ; molette : zoom.
 */
public final class CameraKeys {

    public static final KeyMapping VIDEO_MODE = new KeyMapping("key.oneforallsurvival.camera_video",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.oneforallsurvival");

    private CameraKeys() {}

    @Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class CameraKeysModBus {
        private CameraKeysModBus() {}

        @SubscribeEvent
        public static void onRegisterCameraKeys(RegisterKeyMappingsEvent event) {
            event.register(VIDEO_MODE);
        }
    }
}
