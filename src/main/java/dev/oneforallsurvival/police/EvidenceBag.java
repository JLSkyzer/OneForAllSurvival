package dev.oneforallsurvival.police;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.MoneyStorageRules;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le contenu d'un sac de preuves (lot P1) : lecture et écriture du NBT de la pile, sous la clé {@code evidence}, et ses
 * règles. Un sac est neuf (sans cette clé), scellé (numéro d'affaire, contenu, chaîne de garde) ou descellé (vide,
 * marqué, inutilisable, définitivement). La chaîne de garde note chaque joueur qui a eu le sac scellé, jamais deux fois
 * de suite le même, et au plus {@code custodyMaxEntries} entrées (le scelleur toujours gardé).
 *
 * <p>Un porteur qui cache son nom (cagoule) est noté sans nom ni identifiant : le NBT d'un objet part chez les clients,
 * le mod ne révèle pas un masqué.
 *
 * <p>Ces méthodes changent la pile qu'on leur donne ; elles ne déplacent aucun objet et n'écrivent aucun journal
 * ({@link EvidenceBagItem} s'en charge). Fil du serveur seulement pour les écritures.
 */
public final class EvidenceBag {

    /** Un porteur de la chaîne de garde. Masqué : identifiant nul et nom vide. */
    public record Custody(UUID holder, String name, long time) {

        public boolean masked() {
            return name.isEmpty();
        }

        /** Le nom à afficher. */
        public Component displayName() {
            return masked() ? NameVisibility.maskedName() : Component.literal(name);
        }

        @Override
        public String toString() {
            return "Custody[" + time + "]";
        }
    }

    /** Pourquoi un objet ne se scelle pas dans un sac. */
    public enum Refusal { NONE, NOT_A_BLANK_BAG, NOTHING, MONEY, BAG }

    static final String KEY = "evidence";
    private static final String CASE = "case";
    private static final String COUNT = "count";
    private static final String LABEL = "label";
    private static final String CONTENT = "content";
    private static final String CUSTODY = "custody";
    private static final String UNSEALED = "unsealed";
    private static final String UNSEALED_BY = "unsealedBy";
    private static final String OUTSIDER = "outsider";
    private static final UUID NOBODY = new UUID(0L, 0L);

    private EvidenceBag() {}

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Les données du sac, ou {@code null} s'il est neuf (ou si ce n'est pas un sac). */
    @Nullable
    static CompoundTag data(ItemStack bag) {
        CompoundTag tag = bag.getTag();
        return tag != null && tag.contains(KEY, Tag.TAG_COMPOUND) ? tag.getCompound(KEY) : null;
    }

    public static boolean isSealed(ItemStack bag) {
        CompoundTag data = data(bag);
        return data != null && !data.getBoolean(UNSEALED);
    }

    public static boolean isUnsealed(ItemStack bag) {
        CompoundTag data = data(bag);
        return data != null && data.getBoolean(UNSEALED);
    }

    /** Descellé par quelqu'un qui n'était pas policier au moment du geste. */
    public static boolean unsealedByOutsider(ItemStack bag) {
        CompoundTag data = data(bag);
        return data != null && data.getBoolean(UNSEALED) && data.getBoolean(OUTSIDER);
    }

    /** La chaîne de garde, le scelleur d'abord (vide pour un sac neuf). */
    public static List<Custody> custody(ItemStack bag) {
        CompoundTag data = data(bag);
        return data == null ? List.of() : custody(data);
    }

    public static String caseNumber(ItemStack bag) {
        CompoundTag data = data(bag);
        return data == null ? "" : data.getString(CASE);
    }

    /** Nombre d'objets scellés (gardé après le descellement : « contenait »). */
    public static int contentCount(ItemStack bag) {
        CompoundTag data = data(bag);
        return data == null ? 0 : data.getInt(COUNT);
    }

    /** L'identifiant de l'objet d'un sac encore scellé (vide sinon). */
    static String contentId(ItemStack bag) {
        CompoundTag data = data(bag);
        return data == null ? "" : data.getCompound(CONTENT).getString("id");
    }

    /** Le nom de l'objet scellé, traduit chez celui qui le lit. */
    public static Component contentName(ItemStack bag) {
        CompoundTag data = data(bag);
        Component name = data == null ? null : Component.Serializer.fromJson(data.getString(LABEL));
        return name == null ? Component.literal("?") : name;
    }

    /** Qui a descellé le sac et quand ; {@code null} s'il ne l'est pas. */
    @Nullable
    public static Custody unsealer(ItemStack bag) {
        CompoundTag data = data(bag);
        return data == null || !data.getBoolean(UNSEALED) ? null : read(data.getCompound(UNSEALED_BY));
    }

    // --- Sceller, desceller ----------------------------------------------------------------------------------------

    /** Ce qui empêche de sceller {@code content} dans {@code bag} (le rôle n'est pas jugé ici). */
    public static Refusal refusal(ItemStack bag, ItemStack content) {
        if (!bag.is(PoliceRegistry.EVIDENCE_BAG.get()) || !blank(data(bag))) {
            return Refusal.NOT_A_BLANK_BAG;
        }
        if (content.isEmpty()) {
            return Refusal.NOTHING;
        }
        CompoundTag saved = content.save(new CompoundTag());
        if (MoneyStorageRules.isMoney(content) || holds(saved, coinIds())) {
            return Refusal.MONEY;
        }
        // Aussi dans un contenant (boîte de shulker) : des sacs imbriqués gonfleraient le NBT sans fin.
        if (holds(saved, Set.of(String.valueOf(ForgeRegistries.ITEMS.getKey(PoliceRegistry.EVIDENCE_BAG.get()))))) {
            return Refusal.BAG;
        }
        return Refusal.NONE;
    }

    /**
     * Le sac scellé (un seul exemplaire) qui contient une copie de {@code content}. Ne retire rien : l'appelant prend un
     * sac à la pile et le contenu à sa place. Vide si {@code police} n'a pas le droit ou si {@link #refusal} refuse.
     */
    public static ItemStack seal(ItemStack bag, ItemStack content, ServerPlayer police, String caseNumber, long now) {
        if (!RoleGate.canDoPoliceWork(police) || refusal(bag, content) != Refusal.NONE) {
            return ItemStack.EMPTY;
        }
        CompoundTag data = new CompoundTag();
        data.putString(CASE, caseNumber);
        data.putInt(COUNT, content.getCount());
        data.putString(LABEL, Component.Serializer.toJson(content.getHoverName()));
        data.put(CONTENT, content.save(new CompoundTag()));
        note(data, entry(police, now), PoliceConfig.custodyMaxEntries());
        ItemStack sealed = bag.copyWithCount(1);
        sealed.getOrCreateTag().put(KEY, data);
        return sealed;
    }

    /**
     * Descelle le sac (définitivement) et rend son contenu, que l'appelant doit remettre au jeu. Vide, et rien ne change,
     * si le sac n'est pas scellé ou si {@code by} est un faux joueur.
     */
    public static ItemStack unseal(ItemStack bag, ServerPlayer by, long now) {
        if (by instanceof FakePlayer || !isSealed(bag)) {
            return ItemStack.EMPTY;
        }
        noteHolder(bag, by, now);
        CompoundTag data = bag.getOrCreateTag().getCompound(KEY);
        ItemStack content = ItemStack.of(data.getCompound(CONTENT));
        markUnsealed(data, entry(by, now), !RoleGate.canDoPoliceWork(by));
        return content;
    }

    /** Ajoute le porteur à la chaîne d'un sac scellé ; vrai si la chaîne a changé. */
    public static boolean noteHolder(ItemStack bag, Player holder, long now) {
        if (!(holder instanceof ServerPlayer player) || player instanceof FakePlayer || !isSealed(bag)) {
            return false;
        }
        // Le compound rendu est celui de la pile : l'écrire suffit.
        return note(bag.getOrCreateTag().getCompound(KEY), entry(player, now), PoliceConfig.custodyMaxEntries());
    }

    private static Custody entry(ServerPlayer player, long now) {
        return NameVisibility.hidesName(player) ? new Custody(NOBODY, "", now)
                : new Custody(player.getUUID(), player.getGameProfile().getName(), now);
    }

    // --- Règles pures ----------------------------------------------------------------------------------------------

    /** Un sac qui n'a jamais servi : le seul qu'on scelle. */
    static boolean blank(@Nullable CompoundTag data) {
        return data == null || data.isEmpty();
    }

    /**
     * La chaîne avec ce porteur de plus ; la même liste si le dernier porteur est déjà lui. Au-delà de {@code max}, les
     * plus anciens après le scelleur partent.
     */
    static List<Custody> append(List<Custody> chain, Custody next, int max) {
        if (!chain.isEmpty() && chain.get(chain.size() - 1).holder().equals(next.holder())) {
            return chain;
        }
        List<Custody> out = new ArrayList<>(chain);
        out.add(next);
        while (out.size() > Math.max(2, max)) {
            out.remove(1);
        }
        return out;
    }

    /** {@link #append} sur les données d'un sac scellé ; vrai si elles ont changé. Appelé à chaque tic : lit le dernier. */
    static boolean note(CompoundTag data, Custody next, int max) {
        if (data.getBoolean(UNSEALED)) {
            return false;
        }
        ListTag list = data.getList(CUSTODY, Tag.TAG_COMPOUND);
        if (!list.isEmpty() && list.getCompound(list.size() - 1).getUUID("u").equals(next.holder())) {
            return false;
        }
        ListTag out = new ListTag();
        for (Custody c : append(custody(data), next, max)) {
            CompoundTag one = new CompoundTag();
            one.putUUID("u", c.holder());
            one.putString("n", c.name());
            one.putLong("t", c.time());
            out.add(one);
        }
        data.put(CUSTODY, out);
        return true;
    }

    static List<Custody> custody(CompoundTag data) {
        List<Custody> out = new ArrayList<>();
        for (Tag raw : data.getList(CUSTODY, Tag.TAG_COMPOUND)) {
            out.add(read((CompoundTag) raw));
        }
        return out;
    }

    private static Custody read(CompoundTag one) {
        return new Custody(one.hasUUID("u") ? one.getUUID("u") : NOBODY, one.getString("n"), one.getLong("t"));
    }

    static void markUnsealed(CompoundTag data, Custody by, boolean outsider) {
        data.remove(CONTENT);
        data.putBoolean(UNSEALED, true);
        data.putBoolean(OUTSIDER, outsider);
        CompoundTag who = new CompoundTag();
        who.putUUID("u", by.holder());
        who.putString("n", by.name());
        who.putLong("t", by.time());
        data.put(UNSEALED_BY, who);
    }

    /** Vrai si cette pile enregistrée, ou une pile rangée à l'intérieur, est l'un de ces objets. */
    static boolean holds(Tag tag, Set<String> ids) {
        if (tag instanceof CompoundTag compound) {
            if (compound.contains("id", Tag.TAG_STRING) && ids.contains(compound.getString("id"))) {
                return true;
            }
            for (String key : compound.getAllKeys()) {
                if (holds(compound.get(key), ids)) {
                    return true;
                }
            }
        } else if (tag instanceof ListTag list) {
            for (Tag one : list) {
                if (holds(one, ids)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Set<String> coinIds() {
        Set<String> out = new HashSet<>();
        for (var item : ForgeRegistries.ITEMS) {
            if (Coin.fromItem(item).isPresent()) {
                out.add(String.valueOf(ForgeRegistries.ITEMS.getKey(item)));
            }
        }
        return out;
    }
}
