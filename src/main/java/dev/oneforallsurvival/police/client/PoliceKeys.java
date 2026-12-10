package dev.oneforallsurvival.police.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * La touche « se débattre » (lot P1, tâche 5) : X par défaut, catégorie Lost Island, réglable dans Contrôles. Elle ne
 * compte qu'en jeu (aucun écran ouvert) et seulement pour un menotté ({@link RestraintClient}). Le message au menotté la
 * nomme par son nom de liaison.
 */
public final class PoliceKeys {

    public static final KeyMapping STRUGGLE = new KeyMapping("key.oneforallsurvival.struggle", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.oneforallsurvival");

    private PoliceKeys() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class KeysModBus {
        private KeysModBus() {}

        @SubscribeEvent
        public static void onRegisterPoliceKeys(RegisterKeyMappingsEvent event) {
            event.register(STRUGGLE);
        }
    }
}
