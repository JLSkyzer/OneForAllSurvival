package dev.oneforallsurvival.smoking.hookah;

import javax.annotation.Nullable;
import net.minecraft.world.item.DyeColor;

/**
 * Les teintes d'une chicha. Le verre et le cuir de sa texture sont en gris : le jeu les multiplie par ces couleurs, sans
 * texture en double. Sans colorant : verre vert, cuir brun (les mêmes que les aperçus Blender).
 */
public final class HookahColors {

    public static final int GLASS_TINT = 0;
    public static final int HOSE_TINT = 1;
    public static final int COAL_TINT = 2;

    public static final int DEFAULT_GLASS = 0x2E8C5C;
    public static final int DEFAULT_HOSE = 0x6E462E;
    /** La braise au repos, et pendant qu'on aspire (plus vive). */
    public static final int COAL_IDLE = 0xC89478;
    public static final int COAL_DRAWING = 0xFFFFFF;

    private HookahColors() {}

    public static int glass(@Nullable DyeColor dye) {
        return dye == null ? DEFAULT_GLASS : rgb(dye, 1.0F);
    }

    /** Le cuir teint reste un peu plus sombre que le verre. */
    public static int hose(@Nullable DyeColor dye) {
        return dye == null ? DEFAULT_HOSE : rgb(dye, 0.75F);
    }

    private static int rgb(DyeColor dye, float shade) {
        float[] c = dye.getTextureDiffuseColors();
        return (int) (c[0] * shade * 255) << 16 | (int) (c[1] * shade * 255) << 8 | (int) (c[2] * shade * 255);
    }
}
