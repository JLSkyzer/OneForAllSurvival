package dev.oneforallsurvival.farm.cellar;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Les tags d'objets de la cave. */
public final class CellarTags {

    /** Les couteaux (ceux de Farmer's Delight en font partie) : ils découpent la meule. */
    public static final TagKey<Item> KNIVES = TagKey.create(Registries.ITEM, new ResourceLocation("forge", "tools/knives"));
    /** Ce qui sert de légume à la saumure. */
    public static final TagKey<Item> BRINE_VEGETABLES = TagKey.create(Registries.ITEM,
            new ResourceLocation(OneForAllSurvival.MODID, "brine_vegetables"));

    private CellarTags() {}
}
