package dev.oneforallsurvival.hospital.station;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * L'état d'une station : son contenu (cases), la progression d'un traitement et son état de marche. Il vit dans le
 * coffret qui possède la station (Hospitals n'a aucun bloc-entité) et se sauvegarde avec lui. Le nombre de cases est
 * celui du genre ({@link StationKind#slots()}) ; une progression nulle et aucune case pleine font un état « vide ».
 */
public final class StationData {

    private static final String TAG_SIZE = "size";
    private static final String TAG_ITEMS = "items";
    private static final String TAG_SLOT = "slot";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_TOTAL = "total";
    private static final String TAG_RUNNING = "running";
    private static final String TAG_CHOICE = "choice";

    private final NonNullList<ItemStack> items;
    private int progress;
    private int total;
    private boolean running;
    private String choice = "";

    public StationData(int slots) {
        this.items = NonNullList.withSize(Math.max(0, slots), ItemStack.EMPTY);
    }

    public int slots() {
        return items.size();
    }

    public ItemStack get(int slot) {
        return items.get(slot);
    }

    public void set(int slot, ItemStack stack) {
        items.set(slot, stack == null ? ItemStack.EMPTY : stack);
    }

    /** Ticks accomplis du traitement en cours (jamais au-delà de {@link #total()}). */
    public int progress() {
        return progress;
    }

    /** Durée du traitement en cours, en ticks ; 0 sans traitement. */
    public int total() {
        return total;
    }

    public boolean running() {
        return running;
    }

    public void setProgress(int progress, int total) {
        this.total = Math.max(0, total);
        this.progress = Math.max(0, Math.min(progress, this.total));
    }

    /** Le choix gardé d'une machine qui en demande un (la pilule de la machine à gélules), vide sinon. */
    public String choice() {
        return choice;
    }

    public void setChoice(String choice) {
        this.choice = choice == null ? "" : choice;
    }

    public void setRunning(boolean running) {
        this.running = running;
    }

    /** Aucune case pleine, aucun traitement : l'état ne vaut pas la peine d'être gardé. */
    public boolean isEmpty() {
        if (running || progress > 0 || total > 0) {
            return false;
        }
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Le contenu des cases pleines, dans l'ordre (pour le rendre au monde). */
    public NonNullList<ItemStack> contents() {
        NonNullList<ItemStack> out = NonNullList.create();
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                out.add(stack.copy());
            }
        }
        return out;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte(TAG_SLOT, (byte) i);
                stack.save(entry);
                list.add(entry);
            }
        }
        tag.putInt(TAG_SIZE, items.size());
        tag.put(TAG_ITEMS, list);
        tag.putInt(TAG_PROGRESS, progress);
        tag.putInt(TAG_TOTAL, total);
        tag.putBoolean(TAG_RUNNING, running);
        if (!choice.isEmpty()) {
            tag.putString(TAG_CHOICE, choice);
        }
        return tag;
    }

    /** Relit un état écrit par {@link #toTag()}, avec le nombre de cases qu'il avait (un tag sans taille : 0 case). */
    public static StationData fromTag(CompoundTag tag) {
        StationData data = new StationData(Math.min(64, tag.getInt(TAG_SIZE)));
        ListTag list = tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getByte(TAG_SLOT) & 0xFF;
            if (slot < data.items.size()) {
                data.items.set(slot, ItemStack.of(entry));
            }
        }
        data.setProgress(tag.getInt(TAG_PROGRESS), tag.getInt(TAG_TOTAL));
        data.running = tag.getBoolean(TAG_RUNNING);
        data.choice = tag.getString(TAG_CHOICE);
        return data;
    }
}
