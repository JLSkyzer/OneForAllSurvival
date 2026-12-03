package dev.oneforallsurvival.identity;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * « Ce joueur cache-t-il son nom ? » : oui s'il porte à la tête un objet du tag {@code oneforallsurvival:hides_identity}
 * (la cagoule ; réglable par datapack). Une seule règle, lue par la plaque de nom côté client, par ce qui nomme un
 * joueur qui parle (Voice Physics) et par le serveur pour la liste des joueurs (Tab), le chat et les messages de mort
 * ({@link MaskedNames}). Elle ne lit que l'objet de tête : la réponse est la même partout. Un surnom ne la contourne
 * jamais. L'équipe ({@link #seesRealNames}, niveau 2) lit toujours le vrai nom ou le surnom dans le Tab et le chat ; la
 * plaque reste cachée pour tous.
 */
public final class NameVisibility {

    public static final TagKey<Item> HIDES_IDENTITY =
            TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, "hides_identity"));

    /** Clé du nom donné à la place d'un joueur masqué là où un nom doit s'écrire (indicateur de parole). */
    public static final String MASKED_KEY = "name.oneforallsurvival.masked";

    /** Le texte de repli quand la langue n'est pas chargée (serveur dédié). */
    public static final String MASKED_FALLBACK = "Inconnu masqué";

    /** Le niveau de permission de l'équipe, qui voit les vrais noms dans le Tab et le chat. */
    public static final int STAFF_LEVEL = 2;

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

    /** Vrai si {@code viewer} lit le vrai nom (ou le surnom) d'un joueur masqué : l'équipe, niveau 2. */
    public static boolean seesRealNames(Player viewer) {
        return viewer != null && viewer.hasPermissions(STAFF_LEVEL);
    }

    /**
     * Le message tel qu'un joueur hors équipe doit le lire : chaque nom de joueur masqué y devient « Inconnu masqué ». Un
     * nom de joueur se reconnaît à son survol « montrer l'entité » ({@code Player.getDisplayName} le pose, avec le préfixe
     * du métier) : la partie entière est remplacée, survol, clic et insertion compris, qui portent le vrai nom. Les
     * arguments d'un texte à traduire (messages de mort) et les enfants sont parcourus. Renvoie le même objet si rien ne
     * change ; {@code null} reste {@code null}.
     */
    public static Component mask(Component message, Predicate<UUID> masked) {
        if (message == null) {
            return null;
        }
        HoverEvent hover = message.getStyle().getHoverEvent();
        if (hover != null) {
            HoverEvent.EntityTooltipInfo entity = hover.getValue(HoverEvent.Action.SHOW_ENTITY);
            if (entity != null && entity.type == EntityType.PLAYER && masked.test(entity.id)) {
                return maskedName();
            }
        }
        boolean changed = false;
        ComponentContents contents = message.getContents();
        if (contents instanceof TranslatableContents t && t.getArgs().length > 0) {
            Object[] args = t.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component arg) {
                    Component out = mask(arg, masked);
                    if (out != arg) {
                        args[i] = out;
                        changed = true;
                    }
                }
            }
            if (changed) {
                contents = new TranslatableContents(t.getKey(), t.getFallback(), args);
            }
        }
        List<Component> siblings = new ArrayList<>(message.getSiblings().size());
        for (Component sibling : message.getSiblings()) {
            Component out = mask(sibling, masked);
            changed |= out != sibling;
            siblings.add(out);
        }
        if (!changed) {
            return message;
        }
        MutableComponent copy = MutableComponent.create(contents).setStyle(message.getStyle());
        siblings.forEach(copy::append);
        return copy;
    }
}
