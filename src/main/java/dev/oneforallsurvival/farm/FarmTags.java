package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Les tags d'objets du métier d'agriculteur propres au lot B. */
public final class FarmTags {

    /** Ce que la mangeoire accepte : la nourriture que les animaux d'élevage prennent à la main. */
    public static final TagKey<Item> LIVESTOCK_FEED = tag("livestock_feed");

    private FarmTags() {}

    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, name));
    }
}
