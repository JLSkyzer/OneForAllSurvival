package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que le client retient de l'opération (lot M5, tâche 9) : la dernière proposition reçue, la dernière fiche et le
 * dernier geste, et les écrans qu'ils ouvrent (tâche 10) : le consentement chez le patient, la fiche chez le médecin.
 * La proposition sans réponse revient à l'écran si un autre écran l'a remplacée ; Échap la refuse. Tout est oublié à la
 * déconnexion.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class OperationClient {

    private static OperationPackets.Offer offer;
    private static OperationPackets.State state;
    private static OperationPackets.Step step;
    /** Tics écoulés depuis la proposition : passé son délai, elle n'est plus affichée. */
    private static int offerTicks;

    private OperationClient() {}

    public static void offer(OperationPackets.Offer packet) {
        offer = packet.seconds() > 0 ? packet : null;
        offerTicks = 0;
        Minecraft mc = Minecraft.getInstance();
        if (offer != null) {
            // Ne pas arracher une phrase en cours de frappe : la proposition s'ouvrira à la fermeture du chat.
            if (!(mc.screen instanceof ChatScreen)) {
                mc.setScreen(new ConsentScreen());
            }
        } else if (mc.screen instanceof ConsentScreen) {
            mc.setScreen(null);
        }
    }

    public static void state(OperationPackets.State packet) {
        state = packet.active() ? packet : null;
        if (state == null) {
            step = null;
            return;
        }
        if (packet.show()) {
            Minecraft.getInstance().setScreen(new OperationScreen());
        }
    }

    public static void step(OperationPackets.Step packet) {
        step = packet;
        Minecraft mc = Minecraft.getInstance();
        // La fiche fermée pendant les gestes : une étape réussie se dit en barre d'action, avec l'instrument suivant.
        if (packet.result() == OperationRules.StepResult.RIGHT && state != null && mc.player != null
                && !(mc.screen instanceof OperationScreen) && packet.index() + 1 < state.steps().size()) {
            mc.player.displayClientMessage(Component.translatable(OperationLayout.KEY + "toast", packet.index() + 1,
                    state.steps().size(), itemName(state.steps().get(packet.index() + 1))), true);
        }
    }

    public static OperationPackets.Offer offer() {
        return offer;
    }

    public static OperationPackets.State state() {
        return state;
    }

    public static OperationPackets.Step step() {
        return step;
    }

    /** Les secondes qui restent pour répondre à la proposition en cours (zéro sans proposition). */
    static int secondsLeft() {
        return offer == null ? 0 : Math.max(0, offer.seconds() - offerTicks / 20);
    }

    /** La réponse du patient : envoyée une fois, et la proposition est oubliée. */
    static void respond(boolean accepted) {
        if (offer == null) {
            return;
        }
        offer = null;
        BenchNetwork.CHANNEL.sendToServer(new OperationPackets.Consent(accepted));
    }

    static ItemStack stack(ResourceLocation id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    static String itemName(ResourceLocation id) {
        ItemStack stack = stack(id);
        return stack.isEmpty() ? id.toString() : stack.getHoverName().getString();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || offer == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (++offerTicks > offer.seconds() * 20) {
            offer = null;
            if (mc.screen instanceof ConsentScreen) {
                mc.setScreen(null);
            }
            return;
        }
        Screen screen = mc.screen;
        if (screen == null && mc.player != null) {
            mc.setScreen(new ConsentScreen());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        offer = null;
        state = null;
        step = null;
        offerTicks = 0;
    }
}
