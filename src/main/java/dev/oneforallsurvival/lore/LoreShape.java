package dev.oneforallsurvival.lore;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** La forme d'un document posé : le staff la change en créatif (accroupi + clic droit, {@link #next()}). */
public enum LoreShape implements StringRepresentable {
    SHEET,
    FOLDER,
    NOTEBOOK,
    CASSETTE,
    USB;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** La forme suivante, en rond. */
    public LoreShape next() {
        LoreShape[] toutes = values();
        return toutes[(ordinal() + 1) % toutes.length];
    }
}
