package dev.oneforallsurvival.hospital.sterile;

import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Instruments sales ou stériles (lot M5, tâche 6). Un instrument du tag {@code oneforallsurvival:surgical_instruments}
 * est stérile tant qu'il ne porte rien ; l'usage le salit (une marque NBT {@value #DIRTY_KEY}), l'autoclave le rend
 * stérile (la marque disparaît : l'objet redevient identique à un neuf, il s'empile et entre dans les recettes comme
 * avant). Un instrument sale « augmente fortement » le risque d'infection d'une plaie ouverte (lot M4, voir
 * {@link #infectionFactor}). Une pile sale et une pile stérile ne s'empilent jamais : leurs NBT diffèrent.
 */
public final class Sterility {

    /** La marque d'un instrument sale. */
    public static final String DIRTY_KEY = "oneforallsurvival_dirty";

    /** Le tag des instruments, créé à la demande : le registre des objets n'existe pas dans un essai JUnit pur. */
    private static final class Tags {
        static final TagKey<Item> INSTRUMENTS =
                TagKey.create(Registries.ITEM, new ResourceLocation("oneforallsurvival", "surgical_instruments"));
    }

    private Sterility() {}

    /** Le niveau de saleté d'un lot d'instruments, tel que l'infection le lit. */
    public enum DirtyLevel {
        CLEAN, DIRTY;

        public boolean isDirty() {
            return this == DIRTY;
        }

        /** Le pire des niveaux : un seul instrument sale suffit. */
        public static DirtyLevel worst(Collection<DirtyLevel> levels) {
            return levels.contains(DIRTY) ? DIRTY : CLEAN;
        }
    }

    // --- sur le NBT (pur) ---

    /** Le NBT d'une pile porte-t-il la marque « sale » ? */
    public static boolean dirtyIn(@Nullable CompoundTag tag) {
        return tag != null && tag.getBoolean(DIRTY_KEY);
    }

    /** Pose la marque. */
    public static void markDirtyIn(CompoundTag tag) {
        tag.putBoolean(DIRTY_KEY, true);
    }

    /** Retire la marque ; rend vrai si le NBT est alors vide (la pile doit le perdre pour s'empiler comme un neuf). */
    public static boolean cleanIn(CompoundTag tag) {
        tag.remove(DIRTY_KEY);
        return tag.isEmpty();
    }

    // --- sur les piles ---

    public static boolean isInstrument(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Tags.INSTRUMENTS);
    }

    /** Un instrument sale ; un objet qui n'est pas un instrument n'est jamais « sale ». */
    public static boolean isDirty(ItemStack stack) {
        return isInstrument(stack) && dirtyIn(stack.getTag());
    }

    /** Salit un instrument (sans effet sur autre chose). */
    public static void markDirty(ItemStack stack) {
        if (isInstrument(stack)) {
            markDirtyIn(stack.getOrCreateTag());
        }
    }

    /** Rend un instrument stérile : la marque disparaît, et le NBT avec s'il ne portait rien d'autre. */
    public static void sterilise(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null && cleanIn(tag)) {
            stack.setTag(null);
        }
    }

    /** Le niveau des instruments employés pour un geste : sale dès qu'un seul l'est. */
    public static DirtyLevel infectionFactor(Collection<ItemStack> used) {
        for (ItemStack stack : used) {
            if (isDirty(stack)) {
                return DirtyLevel.DIRTY;
            }
        }
        return DirtyLevel.CLEAN;
    }
}
