package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.EnumSet;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Lit les tags de nature sur un dégât (lot P4). La règle est dans {@link NatureRules}. */
public final class NatureService {

    public static final TagKey<Item> SHARP_WEAPONS =
            TagKey.create(Registries.ITEM, new ResourceLocation(OneForAllSurvival.MODID, "sharp_weapons"));
    private static final TagKey<DamageType> MELEE = tag("melee");
    private static final Map<WoundNature, TagKey<DamageType>> TAGS = Map.of(
            WoundNature.SLASHING, tag("slashing"), WoundNature.BLUNT, tag("blunt"),
            WoundNature.PROJECTILE, tag("projectile"), WoundNature.FALL, tag("fall"), WoundNature.BURN, tag("burn"),
            WoundNature.ELECTRIC, tag("electric"));

    private NatureService() {}

    private static TagKey<DamageType> tag(String name) {
        return TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "nature/" + name));
    }

    /** La nature d'un dégât, l'objet tenu par l'auteur du coup étant {@code held}. */
    public static WoundNature of(DamageSource source, ItemStack held) {
        return classify(source.typeHolder().is(MELEE), tags -> source.typeHolder().is(tags), held.is(SHARP_WEAPONS));
    }

    /** La nature d'une trace du registre caché : type de dégât et identifiant de l'objet tenu. */
    public static WoundNature of(RegistryAccess access, ResourceLocation damageType, ResourceLocation item) {
        Registry<DamageType> registry = access.registryOrThrow(Registries.DAMAGE_TYPE);
        var holder = registry.getHolder(net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE, damageType));
        if (holder.isEmpty()) {
            return WoundNature.UNKNOWN;
        }
        boolean sharp = BuiltInRegistries.ITEM.get(item).getDefaultInstance().is(SHARP_WEAPONS);
        return classify(holder.get().is(MELEE), holder.get()::is, sharp);
    }

    private static WoundNature classify(boolean melee, java.util.function.Predicate<TagKey<DamageType>> is,
            boolean sharp) {
        EnumSet<WoundNature> tagged = EnumSet.noneOf(WoundNature.class);
        TAGS.forEach((nature, key) -> {
            if (is.test(key)) {
                tagged.add(nature);
            }
        });
        return NatureRules.classify(tagged, melee, sharp);
    }
}
