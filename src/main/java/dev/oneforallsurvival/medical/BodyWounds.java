package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * L'état des blessures durables d'un joueur (lot M4). Il fait foi dans ses données persistantes ({@link
 * Player#PERSISTED_NBT_TAG}, clé {@value #KEY}), comme l'état à terre : il survit à la déconnexion, au clone et à la
 * relance du serveur. Une entrée illisible (partie ou genre inconnus, genre refusé par la partie, doublon d'une
 * famille) est ignorée. Cette classe ne fait que lire et écrire ; qui efface et quand : {@link WoundsService}.
 */
public final class BodyWounds {

    public static final String KEY = "oneforallsurvival_wounds";
    private static final String PART = "part";
    private static final String KIND = "kind";
    private static final String SINCE = "since";
    private static final String A = "a";
    private static final String B = "b";

    private BodyWounds() {}

    /** Les blessures du joueur, liste non modifiable. */
    public static List<Wound> get(Player player) {
        return read(player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG));
    }

    /** Celles d'une partie. */
    public static List<Wound> of(Player player, EnumPlayerPart part) {
        return get(player).stream().filter(w -> w.part() == part).toList();
    }

    /** Ajoute un état ; faux s'il est refusé ou si la partie en a déjà un de cette famille. */
    public static boolean add(Player player, Wound wound) {
        return apply(player, WoundRules.add(get(player), wound));
    }

    /** Remplace l'état de même famille sur la même partie ; faux s'il n'y en a pas ou s'il est refusé. */
    public static boolean replace(Player player, Wound wound) {
        return apply(player, WoundRules.replace(get(player), wound));
    }

    /** Retire les états qui répondent au filtre ; rend leur nombre. */
    public static int remove(Player player, Predicate<Wound> filter) {
        List<Wound> before = get(player);
        List<Wound> after = WoundRules.without(before, filter);
        if (after.size() != before.size()) {
            store(player, after);
        }
        return before.size() - after.size();
    }

    /** Efface tout. */
    public static void clear(Player player) {
        store(player, List.of());
    }

    private static boolean apply(Player player, Optional<List<Wound>> change) {
        change.ifPresent(wounds -> store(player, wounds));
        return change.isPresent();
    }

    private static void store(Player player, List<Wound> wounds) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        write(persisted, wounds);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    static List<Wound> read(CompoundTag persisted) {
        ListTag list = persisted.getList(KEY, Tag.TAG_COMPOUND);
        List<Wound> out = List.of();
        for (int i = 0; i < list.size(); i++) {
            Optional<Wound> wound = decode(list.getCompound(i));
            if (wound.isPresent()) {
                out = WoundRules.add(out, wound.get()).orElse(out);
            }
        }
        return out;
    }

    static void write(CompoundTag persisted, List<Wound> wounds) {
        if (wounds.isEmpty()) {
            persisted.remove(KEY);
            return;
        }
        ListTag list = new ListTag();
        for (Wound w : wounds) {
            CompoundTag tag = new CompoundTag();
            tag.putString(PART, w.part().name());
            tag.putString(KIND, w.kind().name());
            tag.putLong(SINCE, w.sinceGameTime());
            tag.putInt(A, w.a());
            tag.putInt(B, w.b());
            list.add(tag);
        }
        persisted.put(KEY, list);
    }

    private static Optional<Wound> decode(CompoundTag tag) {
        Optional<EnumPlayerPart> part = named(EnumPlayerPart.VALUES, tag.getString(PART));
        Optional<WoundKind> kind = named(WoundKind.values(), tag.getString(KIND));
        if (part.isEmpty() || kind.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Wound(part.get(), kind.get(), tag.getLong(SINCE), tag.getInt(A), tag.getInt(B)));
    }

    private static <E extends Enum<E>> Optional<E> named(E[] values, String name) {
        for (E value : values) {
            if (value.name().equals(name)) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
