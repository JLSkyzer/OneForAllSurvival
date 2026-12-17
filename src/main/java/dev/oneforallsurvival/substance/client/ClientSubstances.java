package dev.oneforallsurvival.substance.client;

import com.mojang.math.Axis;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que seul le joueur concerné voit et entend (vue trouble, couleurs qui ondulent, marche qui dévie, sons étouffés),
 * et le tangage qu'on voit chez les autres joueurs ivres.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class ClientSubstances {

    private static final ResourceLocation DRUNK = post("drunk");
    private static final ResourceLocation DRUNK_HEAVY = post("drunk_heavy");
    private static final ResourceLocation DREAM = post("dream");
    private static final ResourceLocation DREAM_DRUNK = post("dream_drunk");

    /** La post-production que ce code a posée ; {@code null} tant qu'il n'en a pas. */
    private static ResourceLocation applied;
    /** Vrai si le rendu d'un joueur ivre a empilé une rotation à dépiler. */
    private static boolean swaying;

    private ClientSubstances() {}

    private static ResourceLocation post(String name) {
        return new ResourceLocation(OneForAllSurvival.MODID, "shaders/post/" + name + ".json");
    }

    /** Le palier d'ivresse du joueur de ce client. */
    public static int ownLevel() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return 0;
        }
        MobEffectInstance effect = player.getEffect(SubstanceRegistry.DRUNK.get());
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    private static boolean dreaming() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.hasEffect(SubstanceRegistry.DREAM.get());
    }

    private static ResourceLocation wanted() {
        int level = ownLevel();
        if (dreaming()) {
            return level >= 2 ? DREAM_DRUNK : DREAM;
        }
        return level >= 4 ? DRUNK_HEAVY : level >= 2 ? DRUNK : null;
    }

    /** La post-production réellement en place chez ce client (essais). */
    public static String currentPost() {
        PostChain chain = Minecraft.getInstance().gameRenderer.currentEffect();
        return chain == null ? "" : chain.getName();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null) {
            return;
        }
        ResourceLocation wanted = wanted();
        if (wanted == null) {
            if (applied != null) {
                if (currentPost().equals(applied.toString())) {
                    mc.gameRenderer.shutdownEffect();
                }
                applied = null;
            }
        } else if (!currentPost().equals(wanted.toString())) {
            // Reposée aussi après un changement de vue (F5), que Minecraft accompagne d'un abandon des effets.
            mc.gameRenderer.loadEffect(wanted);
            applied = wanted;
        }
    }

    /** Palier 3 et plus : la direction dévie un peu, d'un côté puis de l'autre, seulement quand on avance. */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        int level = ownLevel();
        if (level < 3 || Math.abs(event.getInput().forwardImpulse) < 0.01F) {
            return;
        }
        double t = event.getEntity().tickCount;
        float drift = (float) (Math.sin(t * 0.045) * 0.7 + Math.sin(t * 0.017 + 1.3) * 0.3);
        event.getInput().leftImpulse += drift * (level >= 4 ? 0.6F : 0.4F)
                * Math.abs(event.getInput().forwardImpulse);
    }

    private static int levelOf(Player player) {
        AttributeInstance attribute = player.getAttribute(SubstanceRegistry.DRUNKENNESS.get());
        return attribute == null ? 0 : (int) attribute.getBaseValue();
    }

    /** L'angle du tangage d'un joueur, en degrés (essais compris). */
    public static float swayDegrees(Player player, float partialTick) {
        int level = levelOf(player);
        return level < 3 ? 0.0F
                : (float) (Math.sin((player.tickCount + partialTick) * 0.09) * (level >= 4 ? 9.0 : 6.0));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforePlayer(RenderPlayerEvent.Pre event) {
        float angle = swayDegrees(event.getEntity(), event.getPartialTick());
        swaying = !event.isCanceled() && angle != 0.0F;
        if (swaying) {
            event.getPoseStack().pushPose();
            event.getPoseStack().mulPose(Axis.ZP.rotationDegrees(angle));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void afterPlayer(RenderPlayerEvent.Post event) {
        if (swaying) {
            event.getPoseStack().popPose();
            swaying = false;
        }
    }

    /** Sous herbe-songe, les sons arrivent étouffés. */
    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (dreaming() && event.getSound() != null
                && !(event.getSound() instanceof net.minecraft.client.resources.sounds.TickableSoundInstance)) {
            event.setSound(new MuffledSound(event.getSound()));
        }
    }
}
