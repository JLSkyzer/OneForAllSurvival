package dev.oneforallsurvival.identity.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.identity.NameVisibility;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La plaque de nom d'un joueur masqué n'est pas dessinée (ni surnom ni vrai nom), accroupi compris : le résultat
 * {@code DENY} passe avant {@code shouldShowName}. Le contenu est aussi vidé, pour ceux qui écoutent l'événement après
 * nous : Simple Voice Chat y dessine son icône de parole (sans regarder le résultat, lu par javap sur 2.6.22) et la
 * place d'après la largeur du contenu ; vide, l'icône reste au-dessus de la tête sans trahir la longueur du nom.
 * Priorité {@code HIGHEST} : le contenu doit être vidé avant l'écouteur de Simple Voice Chat (priorité normale).
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class IdentityClient {

    private IdentityClient() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player && NameVisibility.hidesName(player)) {
            event.setResult(Event.Result.DENY);
            event.setContent(Component.empty());
        }
    }

    /** Redit le refus en dernier : un autre écouteur ne peut pas rouvrir la plaque d'un joueur masqué. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderNameTagLast(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player && NameVisibility.hidesName(player)) {
            event.setResult(Event.Result.DENY);
        }
    }
}
