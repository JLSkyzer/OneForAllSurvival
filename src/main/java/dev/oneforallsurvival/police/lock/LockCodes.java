package dev.oneforallsurvival.police.lock;

import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

/** Le numéro porté par une serrure reprise et par ses clés. */
public final class LockCodes {

    private static final String TAG = "LockId";

    private LockCodes() {}

    @Nullable
    public static UUID read(ItemStack stack) {
        return stack.hasTag() && stack.getTag().hasUUID(TAG) ? stack.getTag().getUUID(TAG) : null;
    }

    public static ItemStack write(ItemStack stack, UUID id) {
        stack.getOrCreateTag().putUUID(TAG, id);
        return stack;
    }

    /** Court, pour l'infobulle : deux clés du même numéro se reconnaissent. */
    public static String shortCode(UUID id) {
        return id.toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
