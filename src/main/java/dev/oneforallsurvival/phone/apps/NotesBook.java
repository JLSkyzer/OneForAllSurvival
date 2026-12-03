package dev.oneforallsurvival.phone.apps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les notes de chaque téléphone (lot T5, tâche 7), liées au {@code phone_id} : toute copie du même téléphone les
 * partage, une autre carte SIM ne change rien. Les plafonds réglables sont à l'appelant ({@link NotesService}) ; ici,
 * des bornes dures de lecture, et au plus {@value #HARD_MAX_PHONES} téléphones qui ont des notes (au-delà, un nouveau
 * téléphone est refusé : on n'efface les notes de personne). Aucun texte ni identifiant de téléphone dans un
 * {@code toString} ; aucune commande de l'équipe ne les lit. Fil du serveur seulement.
 */
public final class NotesBook extends SavedData {

    public static final String KEY = "oneforallsurvival_notes";

    /** Longueur d'un extrait, en unités UTF-16. */
    public static final int EXCERPT = 40;
    /** Le plafond réglable {@code noteMaxText} va jusque-là. */
    static final int HARD_MAX_TEXT = 20_000;
    static final int HARD_MAX_NOTES = 1_000;
    static final int HARD_MAX_PHONES = 20_000;

    /** Une note ; {@code at} : sa dernière écriture ({@code EconomyClock.now()}). */
    public record Note(UUID id, String text, long at) {

        public Note {
            text = AdsBook.cut(text, HARD_MAX_TEXT);
            at = Math.max(0L, at);
        }

        @Override
        public String toString() {
            return "Note[" + id.toString().substring(0, 8) + ", " + text.length() + " caractères]";
        }
    }

    private final Map<UUID, Map<UUID, Note>> phones = new HashMap<>();
    private final int maxPhones;

    public NotesBook() {
        this(HARD_MAX_PHONES);
    }

    NotesBook(int maxPhones) {
        this.maxPhones = maxPhones;
    }

    public static NotesBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(NotesBook::load, NotesBook::new, KEY);
    }

    /** La première ligne de la note, {@value #EXCERPT} unités au plus. */
    public static String excerpt(String text) {
        int line = text.indexOf('\n');
        return AdsBook.cut(line < 0 ? text : text.substring(0, line), EXCERPT);
    }

    public int phones() {
        return phones.size();
    }

    public int count(UUID phone) {
        Map<UUID, Note> notes = phones.get(phone);
        return notes == null ? 0 : notes.size();
    }

    /** Ce téléphone n'a encore aucune note et le serveur n'en accueille plus. */
    public boolean noRoomFor(UUID phone) {
        return !phones.containsKey(phone) && phones.size() >= maxPhones;
    }

    public Optional<Note> get(UUID phone, UUID id) {
        Map<UUID, Note> notes = phones.get(phone);
        return notes == null ? Optional.empty() : Optional.ofNullable(notes.get(id));
    }

    /** Les notes de ce téléphone, la dernière écrite d'abord (copie). */
    public List<Note> list(UUID phone) {
        Map<UUID, Note> notes = phones.get(phone);
        if (notes == null) {
            return List.of();
        }
        List<Note> out = new ArrayList<>(notes.values());
        Collections.reverse(out);
        out.sort(Comparator.comparingLong(Note::at).reversed());
        return out;
    }

    /** Écrit ou réécrit une note (les plafonds sont vérifiés par l'appelant). */
    public void put(UUID phone, Note note) {
        phones.computeIfAbsent(phone, k -> new LinkedHashMap<>()).put(note.id(), note);
        setDirty();
    }

    public boolean remove(UUID phone, UUID id) {
        Map<UUID, Note> notes = phones.get(phone);
        if (notes == null || notes.remove(id) == null) {
            return false;
        }
        if (notes.isEmpty()) {
            phones.remove(phone);
        }
        setDirty();
        return true;
    }

    /** Efface toutes les notes de ce téléphone. */
    public boolean erase(UUID phone) {
        if (phones.remove(phone) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    @Override
    public String toString() {
        return "NotesBook[" + phones.size() + " téléphones]";
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Map<UUID, Note>> entry : phones.entrySet()) {
            ListTag notes = new ListTag();
            for (Note note : entry.getValue().values()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("id", note.id());
                t.putString("text", note.text());
                t.putLong("at", note.at());
                notes.add(t);
            }
            CompoundTag phone = new CompoundTag();
            phone.putUUID("phone", entry.getKey());
            phone.put("notes", notes);
            list.add(phone);
        }
        tag.put("phones", list);
        return tag;
    }

    public static NotesBook load(CompoundTag tag) {
        NotesBook book = new NotesBook();
        if (!tag.contains("phones", Tag.TAG_LIST)) {
            return book;
        }
        ListTag list = tag.getList("phones", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && book.phones.size() < HARD_MAX_PHONES; i++) {
            CompoundTag phone = list.getCompound(i);
            if (!phone.hasUUID("phone")) {
                continue;
            }
            Map<UUID, Note> into = new LinkedHashMap<>();
            ListTag notes = phone.getList("notes", Tag.TAG_COMPOUND);
            for (int j = 0; j < notes.size() && into.size() < HARD_MAX_NOTES; j++) {
                CompoundTag t = notes.getCompound(j);
                if (t.hasUUID("id") && !t.getString("text").isEmpty()) {
                    into.put(t.getUUID("id"), new Note(t.getUUID("id"), t.getString("text"), t.getLong("at")));
                }
            }
            if (!into.isEmpty()) {
                book.phones.put(phone.getUUID("phone"), into);
            }
        }
        return book;
    }
}
