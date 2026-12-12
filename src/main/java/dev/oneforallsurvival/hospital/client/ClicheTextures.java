package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheImage;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Les textures des clichés (lot M5, tâche 5) : une image par jeu de marques et par état du courant, bâtie à la demande
 * depuis {@link ClicheImage} et gardée (les plus anciennes sont rendues au-delà de {@value #MAX}). Le nom et la date d'un
 * cliché n'entrent pas dans la clé : ils ne sont pas dans l'image. Côté client seulement, sur le fil du rendu.
 */
final class ClicheTextures {

    private static final int MAX = 32;

    private record Key(List<Mark> marks, boolean powered) {}

    private static final Map<Key, ResourceLocation> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static int counter;

    private ClicheTextures() {}

    /** La texture de ce cliché, éclairé ou éteint ; la plaque entière ({@link ClicheImage#WIDTH} sur {@link ClicheImage#HEIGHT}). */
    static ResourceLocation of(ClicheData data, boolean powered) {
        Key key = new Key(data.marks(), powered);
        ResourceLocation known = CACHE.get(key);
        if (known != null) {
            return known;
        }
        int[] pixels = ClicheImage.pixels(data, powered);
        NativeImage image = new NativeImage(ClicheImage.WIDTH, ClicheImage.HEIGHT, false);
        for (int y = 0; y < ClicheImage.HEIGHT; y++) {
            for (int x = 0; x < ClicheImage.WIDTH; x++) {
                int argb = pixels[y * ClicheImage.WIDTH + x];
                int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF);
                image.setPixelRGBA(x, y, abgr);
            }
        }
        ResourceLocation location = new ResourceLocation(OneForAllSurvival.MODID, "cliche/plate_" + counter++);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        CACHE.put(key, location);
        if (CACHE.size() > MAX) {
            var oldest = CACHE.entrySet().iterator().next();
            Minecraft.getInstance().getTextureManager().release(oldest.getValue());
            CACHE.remove(oldest.getKey());
        }
        return location;
    }

    /** Rend toutes les textures (déconnexion). */
    static void clear() {
        for (ResourceLocation location : CACHE.values()) {
            Minecraft.getInstance().getTextureManager().release(location);
        }
        CACHE.clear();
    }
}
