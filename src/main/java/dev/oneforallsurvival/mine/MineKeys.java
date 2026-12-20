package dev.oneforallsurvival.mine;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * Les clés de la mine. Chaque génération de la mine est une dimension à part ({@code oneforallsurvival:mine_<n>}) :
 * un reset ne réutilise jamais un dossier ni une clé, donc rien d'ancien (fichiers verrouillés, états gardés par
 * clé chez d'autres mods) ne peut se mêler à la mine neuve.
 */
public final class MineKeys {

    public static final String PREFIX = "mine_";
    /** Le type de dimension, fourni par le jeu de données du mod ({@code data/oneforallsurvival/dimension_type/mine.json}). */
    public static final ResourceKey<DimensionType> TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "mine"));

    private MineKeys() {}

    public static ResourceKey<Level> levelKey(int generation) {
        return ResourceKey.create(Registries.DIMENSION, new ResourceLocation(OneForAllSurvival.MODID, PREFIX + generation));
    }

    public static boolean isMine(ResourceKey<Level> key) {
        return key != null && OneForAllSurvival.MODID.equals(key.location().getNamespace())
                && key.location().getPath().startsWith(PREFIX);
    }

    public static boolean isMine(Level level) {
        return level != null && isMine(level.dimension());
    }

    /** Le numéro de génération d'une clé de la mine ({@code -1} si ce n'en est pas une). */
    public static int generation(ResourceKey<Level> key) {
        if (!isMine(key)) {
            return -1;
        }
        try {
            return Integer.parseInt(key.location().getPath().substring(PREFIX.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
