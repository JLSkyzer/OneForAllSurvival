package dev.oneforallsurvival.nickname;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Les surnoms du monde : par identifiant de joueur, le surnom et l'instant (millisecondes d'horloge réelle) du dernier
 * changement, plus l'index des vrais noms vus (un joueur y entre à sa connexion). Aucun accès au jeu hors NBT : tout se
 * teste sans lancer Minecraft. Un surnom n'est jamais écrit dans le profil du joueur.
 */
public final class NicknameData {

    private record Entry(@Nullable String nickname, long changedAt) {}

    private final Map<UUID, Entry> entries = new HashMap<>();
    /** Les vrais noms vus, par identifiant. */
    private final Map<UUID, String> realNames = new HashMap<>();
    private boolean dirty;

    /** Le surnom de ce joueur, s'il en a un. */
    public Optional<String> nickname(UUID player) {
        Entry entry = entries.get(player);
        return entry == null ? Optional.empty() : Optional.ofNullable(entry.nickname());
    }

    /** L'instant du dernier changement de surnom (pose ou retrait par le joueur lui-même), ou 0. */
    public long changedAt(UUID player) {
        Entry entry = entries.get(player);
        return entry == null ? 0L : entry.changedAt();
    }

    /** Pose le surnom de {@code player}. {@code changedAt} n'avance que si {@code startCooldown} (un geste du joueur). */
    public void set(UUID player, String nickname, long now, boolean startCooldown) {
        long at = startCooldown ? now : changedAt(player);
        entries.put(player, new Entry(nickname, at));
        dirty = true;
    }

    /** Retire le surnom ; le délai du dernier changement reste. Faux s'il n'y en avait pas. */
    public boolean reset(UUID player) {
        Entry entry = entries.get(player);
        if (entry == null || entry.nickname() == null) {
            return false;
        }
        entries.put(player, new Entry(null, entry.changedAt()));
        dirty = true;
        return true;
    }

    /** Le joueur qui porte ce surnom (comparaison par {@link NicknameRules#key}), s'il y en a un. */
    public Optional<UUID> ownerOfNickname(String name) {
        String key = NicknameRules.key(name);
        for (Map.Entry<UUID, Entry> e : entries.entrySet()) {
            String nick = e.getValue().nickname();
            if (nick != null && NicknameRules.key(nick).equals(key)) {
                return Optional.of(e.getKey());
            }
        }
        return Optional.empty();
    }

    /** Tous les surnoms posés, par identifiant. */
    public Map<UUID, String> allNicknames() {
        Map<UUID, String> out = new HashMap<>();
        entries.forEach((id, e) -> {
            if (e.nickname() != null) {
                out.put(id, e.nickname());
            }
        });
        return out;
    }

    /** Note le vrai nom d'un joueur qui vient de se connecter. */
    public void noteRealName(UUID player, String name) {
        if (!name.equals(realNames.put(player, name))) {
            dirty = true;
        }
    }

    /** Le vrai nom vu pour cet identifiant. */
    public Optional<String> realName(UUID player) {
        return Optional.ofNullable(realNames.get(player));
    }

    /** Les vrais noms vus, par clé de comparaison (voir {@link NicknameRules#key}). */
    public Map<String, UUID> realNameKeys() {
        Map<String, UUID> out = new HashMap<>();
        realNames.forEach((id, name) -> out.put(NicknameRules.key(name), id));
        return out;
    }

    /** Le joueur dont le vrai nom (vu) correspond à ce texte, quelle que soit la casse, les accents et les espaces. */
    public Optional<UUID> ownerOfRealName(String name) {
        return Optional.ofNullable(realNameKeys().get(NicknameRules.key(name)));
    }

    /** Vrai (et remis à faux) si quelque chose a changé depuis la dernière lecture. */
    public boolean takeDirty() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public CompoundTag save() {
        CompoundTag root = new CompoundTag();
        ListTag list = new ListTag();
        entries.forEach((id, e) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            if (e.nickname() != null) {
                t.putString("nick", e.nickname());
            }
            t.putLong("at", e.changedAt());
            list.add(t);
        });
        root.put("nicknames", list);
        ListTag names = new ListTag();
        realNames.forEach((id, name) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("name", name);
            names.add(t);
        });
        root.put("names", names);
        return root;
    }

    public static NicknameData load(CompoundTag tag) {
        NicknameData data = new NicknameData();
        for (Tag raw : tag.getList("nicknames", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            if (!t.hasUUID("id")) {
                continue;
            }
            String nick = t.contains("nick") ? t.getString("nick") : null;
            data.entries.put(t.getUUID("id"), new Entry(nick, t.getLong("at")));
        }
        for (Tag raw : tag.getList("names", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            if (t.hasUUID("id")) {
                data.realNames.put(t.getUUID("id"), t.getString("name"));
            }
        }
        return data;
    }
}
