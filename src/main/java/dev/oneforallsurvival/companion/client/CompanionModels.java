package dev.oneforallsurvival.companion.client;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.companion.CompanionKind;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Les modèles des compagnons, lus une seule fois depuis les ressources au premier dessin. Côté client, fil de rendu seulement. */
final class CompanionModels {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<CompanionKind, CompanionModelData> LOADED = new EnumMap<>(CompanionKind.class);
    private static final Map<CompanionKind, Boolean> FAILED = new EnumMap<>(CompanionKind.class);

    private CompanionModels() {}

    @Nullable
    static CompanionModelData get(CompanionKind kind) {
        CompanionModelData data = LOADED.get(kind);
        if (data != null || FAILED.containsKey(kind)) {
            return data;
        }
        ResourceLocation location = new ResourceLocation(OneForAllSurvival.MODID, "compagnons/" + kind.id() + ".bin");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(location)) {
            data = CompanionModelData.read(in);
            LOADED.put(kind, data);
            LOGGER.info("Compagnon {} chargé : {} triangles", kind.id(), data.triangleCount());
        } catch (Exception e) {
            FAILED.put(kind, Boolean.TRUE);
            LOGGER.error("Impossible de charger le compagnon {} ({})", kind.id(), location, e);
        }
        return data;
    }

    static ResourceLocation texture(String name) {
        return new ResourceLocation(OneForAllSurvival.MODID, "textures/entity/compagnon/" + name + ".png");
    }
}
