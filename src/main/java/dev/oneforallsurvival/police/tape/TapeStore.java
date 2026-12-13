package dev.oneforallsurvival.police.tape;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Les bandes d'une dimension, avec qui les a franchies ou coupées. Fil du serveur. */
public final class TapeStore extends SavedData {

    static final String KEY = "oneforallsurvival_crime_tapes";
    public static final int MAX_TAPES = 128;
    static final int MAX_MARKS = 50;

    /** Un passage : quand, qui (vide : visage caché), et s'il a coupé la bande. */
    public record Passage(long time, String name, boolean cut) {}

    /** Une bande entre {@code a} et {@code b} ; {@code cut} : elle pend, coupée. */
    public record Tape(int id, double[] a, double[] b, boolean cut, List<Passage> passages) {}

    private final Map<Integer, Tape> tapes = new LinkedHashMap<>();
    private int nextId = 1;

    public static TapeStore get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TapeStore::load, TapeStore::new, KEY);
    }

    public List<Tape> all() {
        return List.copyOf(tapes.values());
    }

    public boolean isEmpty() {
        return tapes.isEmpty();
    }

    public Tape byId(int id) {
        return tapes.get(id);
    }

    /** La bande posée, ou {@code null} quand la dimension en porte déjà {@link #MAX_TAPES}. */
    Tape add(double[] a, double[] b) {
        if (tapes.size() >= MAX_TAPES) {
            return null;
        }
        Tape tape = new Tape(nextId++, a.clone(), b.clone(), false, new ArrayList<>());
        tapes.put(tape.id(), tape);
        setDirty();
        return tape;
    }

    void note(Tape tape, Passage passage) {
        tape.passages().add(passage);
        while (tape.passages().size() > MAX_MARKS) {
            tape.passages().remove(0);
        }
        setDirty();
    }

    void cut(Tape tape) {
        tapes.put(tape.id(), new Tape(tape.id(), tape.a(), tape.b(), true, tape.passages()));
        setDirty();
    }

    public void remove(int id) {
        if (tapes.remove(id) != null) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Tape tape : tapes.values()) {
            CompoundTag one = new CompoundTag();
            one.putInt("id", tape.id());
            for (int i = 0; i < 3; i++) {
                one.putDouble("a" + i, tape.a()[i]);
                one.putDouble("b" + i, tape.b()[i]);
            }
            one.putBoolean("cut", tape.cut());
            ListTag passages = new ListTag();
            for (Passage p : tape.passages()) {
                CompoundTag line = new CompoundTag();
                line.putLong("t", p.time());
                line.putString("n", p.name());
                line.putBoolean("c", p.cut());
                passages.add(line);
            }
            one.put("passages", passages);
            list.add(one);
        }
        tag.put("tapes", list);
        tag.putInt("next", nextId);
        return tag;
    }

    static TapeStore load(CompoundTag tag) {
        TapeStore store = new TapeStore();
        for (Tag element : tag.getList("tapes", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) element;
            double[] a = {one.getDouble("a0"), one.getDouble("a1"), one.getDouble("a2")};
            double[] b = {one.getDouble("b0"), one.getDouble("b1"), one.getDouble("b2")};
            List<Passage> passages = new ArrayList<>();
            for (Tag line : one.getList("passages", Tag.TAG_COMPOUND)) {
                CompoundTag p = (CompoundTag) line;
                passages.add(new Passage(p.getLong("t"), p.getString("n"), p.getBoolean("c")));
            }
            store.tapes.put(one.getInt("id"),
                    new Tape(one.getInt("id"), a, b, one.getBoolean("cut"), passages));
        }
        store.nextId = Math.max(1, tag.getInt("next"));
        return store;
    }
}
