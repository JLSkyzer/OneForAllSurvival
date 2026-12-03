package dev.oneforallsurvival.identity;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * « Ce joueur cache-t-il son nom ? » : oui s'il porte à la tête un objet du tag {@code oneforallsurvival:hides_identity}
 * (la cagoule ; réglable par datapack). Une seule règle, lue par la plaque de nom côté client et par ce qui nomme un
 * joueur qui parle (Voice Physics). Elle ne lit que l'objet de tête, que le serveur envoie à tous les clients qui voient
 * le joueur : la réponse est la même partout. Un surnom ne la contourne jamais. La liste des joueurs (tab) n'est pas
 * touchée.
 */
public final class NameVisibility {

    public static final TagKey<Item> HIDES_IDENTITY =
            TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, "hides_identity"));

    /** Clé du nom donné à la place d'un joueur masqué là où un nom doit s'écrire (indicateur de parole). */
    public static final String MASKED_KEY = "name.oneforallsurvival.masked";

    /** Le texte de repli quand la langue n'est pas chargée (serveur dédié). */
    public static final String MASKED_FALLBACK = "Inconnu masqué";

    private NameVisibility() {}

    /** Vrai si cet objet, porté à la tête, cache le nom. */
    public static boolean hides(ItemStack head) {
        return !head.isEmpty() && head.is(HIDES_IDENTITY);
    }

    /** Vrai si {@code player} cache son nom. Faux pour {@code null}. */
    public static boolean hidesName(Player player) {
        return player != null && hides(player.getItemBySlot(EquipmentSlot.HEAD));
    }

    /** Le nom à écrire à la place de celui d'un joueur masqué. */
    public static Component maskedName() {
        return Component.translatableWithFallback(MASKED_KEY, MASKED_FALLBACK);
    }
}
