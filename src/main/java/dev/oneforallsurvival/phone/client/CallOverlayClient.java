package dev.oneforallsurvival.phone.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import dev.oneforallsurvival.phone.client.camera.CameraClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * La surcouche d'appel : un appel est en cours (qui sonne côté appelant, ou décroché) et l'écran du téléphone est fermé
 * (Échap, E) : un petit panneau reste en bas à droite de l'interface, avec le nom du correspondant, la durée et trois
 * boutons : raccrocher, couper le micro, rouvrir le téléphone. La souris est prise en jeu : trois touches réglables font
 * la même chose ({@code H}, {@code N}, {@code B} par défaut) ; un clic marche dès qu'un écran est ouvert (inventaire, chat).
 * Il disparaît à la fin de l'appel, à l'ouverture de l'écran du téléphone et pendant le viseur de l'appareil photo. L'état
 * vient du dernier état d'appel reçu ({@link PhoneClient#lastCall}) ; rien n'est décidé ici : raccrocher et le micro
 * partent au serveur (numéro de session 0, voir {@code CallActions#actWithoutScreen}), qui rejoue tout.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CallOverlayClient {

    public static final KeyMapping HANGUP = new KeyMapping("key.oneforallsurvival.call_hangup",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.oneforallsurvival");
    public static final KeyMapping MUTE = new KeyMapping("key.oneforallsurvival.call_mute", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N, "key.categories.oneforallsurvival");
    public static final KeyMapping OPEN = new KeyMapping("key.oneforallsurvival.call_open", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.oneforallsurvival");

    private static int trackedCall;
    private static long trackedSince;

    private CallOverlayClient() {}

    @Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class CallKeysModBus {
        private CallKeysModBus() {}

        @SubscribeEvent
        public static void onRegisterCallKeys(RegisterKeyMappingsEvent event) {
            event.register(HANGUP);
            event.register(MUTE);
            event.register(OPEN);
        }
    }

    /** Le dernier état d'appel, s'il montre un appel que la surcouche doit porter. */
    private static PhoneCallStatePacket shownCall(Minecraft mc) {
        PhoneCallStatePacket call = PhoneClient.lastCall().orElse(null);
        if (call == null || mc.player == null || mc.level == null) {
            return null;
        }
        boolean phoneScreen = PhoneClient.shown(mc.screen) != null;
        return CallOverlayModel.visible(call.phase(), phoneScreen, CameraClient.active()) ? call : null;
    }

    /** Les secondes depuis le décroché, comptées d'ici : le premier état décroché vu de cet appel donne le départ. */
    private static long seconds(PhoneCallStatePacket call) {
        if (call.phase() != Phase.ACTIVE) {
            return 0L;
        }
        if (call.callId() != trackedCall) {
            trackedCall = call.callId();
            trackedSince = System.currentTimeMillis();
        }
        return (System.currentTimeMillis() - trackedSince) / 1000L;
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        PhoneCallStatePacket call = shownCall(mc);
        if (call == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        CallOverlayModel.Layout l = CallOverlayModel.layout(g.guiWidth(), g.guiHeight());
        CallOverlayModel.Rect p = l.panel();
        g.fill(p.x(), p.y(), p.x() + p.width(), p.y() + p.height(), 0xCC1C1C1E);
        g.fill(p.x(), p.y(), p.x() + 2, p.y() + p.height(), call.phase() == Phase.ACTIVE ? 0xFF34C759 : 0xFFFFD60A);
        int tw = CallOverlayModel.textWidth(l);
        String who = !call.name().isEmpty() ? call.name()
                : call.number().isEmpty() ? "—" : dev.oneforallsurvival.phone.net.SimNumbers.format(call.number());
        g.drawString(font, font.plainSubstrByWidth(who, tw - 4), p.x() + 6, p.y() + 6, 0xFFFFFFFF, true);
        String sub = call.phase() == Phase.ACTIVE ? CallOverlayModel.duration(seconds(call))
                : Component.translatable("screen.oneforallsurvival.phone.call_overlay.ringing").getString();
        g.drawString(font, font.plainSubstrByWidth(sub + (call.muted() ? " · "
                + Component.translatable("screen.oneforallsurvival.phone.call_overlay.muted").getString() : ""), tw - 4),
                p.x() + 6, p.y() + 17, 0xFFAEAEB2, false);
        // Raccrocher : rouge, le combiné posé.
        CallOverlayModel.Rect h = l.hangup();
        g.fill(h.x(), h.y(), h.x() + h.width(), h.y() + h.height(), 0xFFFF3B30);
        g.fill(h.x() + 5, h.y() + 9, h.x() + h.width() - 5, h.y() + 13, 0xFFFFFFFF);
        // Micro : un micro, barré en rouge s'il est coupé.
        CallOverlayModel.Rect m = l.mute();
        g.fill(m.x(), m.y(), m.x() + m.width(), m.y() + m.height(), call.muted() ? 0xFFFFFFFF : 0xFF48484A);
        int ink = call.muted() ? 0xFF1C1C1E : 0xFFFFFFFF;
        g.fill(m.x() + 9, m.y() + 4, m.x() + 13, m.y() + 12, ink);
        g.fill(m.x() + 6, m.y() + 13, m.x() + 16, m.y() + 14, ink);
        g.fill(m.x() + 10, m.y() + 14, m.x() + 12, m.y() + 17, ink);
        if (call.muted()) {
            for (int i = 0; i < 14; i++) {
                g.fill(m.x() + 4 + i, m.y() + 3 + i, m.x() + 6 + i, m.y() + 4 + i, 0xFFFF3B30);
            }
        }
        // Ouvrir : le téléphone.
        CallOverlayModel.Rect o = l.open();
        g.fill(o.x(), o.y(), o.x() + o.width(), o.y() + o.height(), 0xFF0A84FF);
        g.fill(o.x() + 7, o.y() + 4, o.x() + 15, o.y() + 18, 0xFFFFFFFF);
        g.fill(o.x() + 8, o.y() + 5, o.x() + 14, o.y() + 16, 0xFF0A84FF);
    }

    /** Un clic sur un bouton, quand un écran du jeu est ouvert (la souris est libre). */
    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        PhoneCallStatePacket call = shownCall(mc);
        if (call == null || event.getButton() != 0) {
            return;
        }
        CallOverlayModel.Layout l = CallOverlayModel.layout(mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight());
        CallOverlayModel.Hit hit = CallOverlayModel.hit(l, event.getMouseX(), event.getMouseY());
        if (hit != CallOverlayModel.Hit.NONE) {
            event.setCanceled(true);
            perform(mc, call, hit);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        PhoneCallStatePacket call = mc.screen == null ? shownCall(mc) : null;
        // Les appuis ne s'accumulent pas : sans appel à porter, ils sont jetés.
        boolean hang = consume(HANGUP);
        boolean mute = consume(MUTE);
        boolean open = consume(OPEN);
        if (call == null) {
            return;
        }
        if (hang) {
            perform(mc, call, CallOverlayModel.Hit.HANGUP);
        } else if (mute) {
            perform(mc, call, CallOverlayModel.Hit.MUTE);
        } else if (open) {
            perform(mc, call, CallOverlayModel.Hit.OPEN);
        }
    }

    private static boolean consume(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }

    private static void perform(Minecraft mc, PhoneCallStatePacket call, CallOverlayModel.Hit hit) {
        switch (hit) {
            case HANGUP -> PhoneClient.sendCall(new PhoneCallActionPacket(0, PhoneCallActionPacket.Action.HANGUP,
                    Integer.toString(call.callId()), ""));
            case MUTE -> PhoneClient.sendCall(new PhoneCallActionPacket(0, PhoneCallActionPacket.Action.MUTE,
                    call.muted() ? "off" : "on", ""));
            case OPEN -> openPhone(mc);
            default -> {
            }
        }
    }

    /**
     * Rouvre le téléphone comme un clic droit : tenu en main (la seconde main sinon) ; sinon la barre d'objets est
     * cherchée et la case choisie. Sans téléphone dans la barre, un mot en barre d'action.
     */
    private static void openPhone(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) {
            return;
        }
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        InteractionHand hand = null;
        if (mc.player.getMainHandItem().getItem() instanceof PhoneItem) {
            hand = InteractionHand.MAIN_HAND;
        } else if (mc.player.getOffhandItem().getItem() instanceof PhoneItem) {
            hand = InteractionHand.OFF_HAND;
        } else {
            Inventory inventory = mc.player.getInventory();
            for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.getItem() instanceof PhoneItem) {
                    inventory.selected = slot;
                    hand = InteractionHand.MAIN_HAND;
                    break;
                }
            }
        }
        if (hand == null) {
            mc.gui.setOverlayMessage(Component.translatable("screen.oneforallsurvival.phone.call_overlay.no_phone"),
                    false);
            return;
        }
        mc.gameMode.useItem(mc.player, hand);
    }
}
