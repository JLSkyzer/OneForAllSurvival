package dev.oneforallsurvival.lore;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** La famille de forme d'un document dans le catalogue : carnet, chemise ou classeur, cassette... */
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
}
