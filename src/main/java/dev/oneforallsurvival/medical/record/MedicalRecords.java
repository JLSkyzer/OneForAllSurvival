package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.medical.MedicalConfig;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les dossiers médicaux (cahier du médecin, 49) : un par joueur, tenu par le serveur dans le monde principal, plafonné
 * ({@code recordMaxLines}). Tout y entre par une seule porte, {@link #append}, appelée au serveur par les gestes
 * eux-mêmes (soin fini, mise à terre, relevage, note) ; jamais directement depuis un paquet. Le registre ne fait aucune
 * règle d'accès : l'appelant a vérifié le rôle ({@link RecordRules#mayRead}).
 */
public final class MedicalRecords extends SavedData {

    static final String KEY = "oneforallsurvival_medical_records";
    private static final String PATIENTS = "patients";
    private static final String LINES = "lines";

    private final Map<UUID, List<RecordLine>> records = new LinkedHashMap<>();
    /** Le dernier nom connu de chaque patient : son dossier se retrouve quand il est absent. */
    private final Map<UUID, String> names = new LinkedHashMap<>();

    public MedicalRecords() {}

    public static MedicalRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MedicalRecords::load, MedicalRecords::new, KEY);
    }

    // --- Écriture --------------------------------------------------------------------------------------------------

    /** La ligne d'un geste sur un patient présent : retient son nom, puis {@link #append(UUID, RecordLine)}. */
    public static void write(ServerPlayer patient, RecordLine line) {
        MedicalRecords records = get(patient.server);
        records.remember(patient.getUUID(), patient.getGameProfile().getName());
        records.append(patient.getUUID(), line);
    }

    /** La seule porte d'écriture : ajoute la ligne, puis tient le plafond des réglages. */
    public void append(UUID patient, RecordLine line) {
        append(patient, line, MedicalConfig.recordMaxLines());
    }

    void append(UUID patient, RecordLine line, int max) {
        List<RecordLine> lines = new ArrayList<>(records.getOrDefault(patient, List.of()));
        lines.add(line);
        records.put(patient, RecordRules.trim(lines, max));
        setDirty();
    }

    /** La note d'un médecin, nettoyée et bornée. Faux, sans rien écrire, s'il n'en reste rien. */
    public boolean addNote(UUID patient, ServerPlayer doctor, String text) {
        String note = RecordRules.clean(text, MedicalConfig.recordNoteMax());
        if (note.isEmpty()) {
            return false;
        }
        RecordText.Author author = RecordText.Author.of(doctor);
        append(patient, RecordText.note(RecordText.Stamp.now(doctor.server), author.id(), author.name(), note));
        return true;
    }

    void remember(UUID patient, String name) {
        if (!name.equals(names.put(patient, name))) {
            setDirty();
        }
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Les lignes de ce patient, la plus ancienne d'abord. */
    public List<RecordLine> lines(UUID patient) {
        return List.copyOf(records.getOrDefault(patient, List.of()));
    }

    /** Le patient qui portait ce nom la dernière fois qu'une ligne a été écrite sur lui. */
    public Optional<UUID> find(String name) {
        return names.entrySet().stream().filter(e -> e.getValue().equalsIgnoreCase(name)).map(Map.Entry::getKey)
                .findFirst();
    }

    /** Les noms connus (complétion de la commande de l'équipe). */
    public List<String> names() {
        return List.copyOf(names.values());
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag patients = new ListTag();
        records.forEach((id, lines) -> {
            CompoundTag patient = new CompoundTag();
            patient.putUUID("id", id);
            patient.putString("name", names.getOrDefault(id, ""));
            ListTag list = new ListTag();
            for (RecordLine l : lines) {
                CompoundTag line = new CompoundTag();
                line.putLong("g", l.gameTime());
                line.putLong("d", l.dayTime());
                line.putLong("e", l.epochMillis());
                line.putString("k", l.kind().name());
                line.putUUID("a", l.author());
                line.putString("n", l.authorName());
                line.putString("t", l.textKey());
                ListTag args = new ListTag();
                l.args().forEach(a -> args.add(StringTag.valueOf(a)));
                line.put("args", args);
                list.add(line);
            }
            patient.put(LINES, list);
            patients.add(patient);
        });
        tag.put(PATIENTS, patients);
        return tag;
    }

    public static MedicalRecords load(CompoundTag tag) {
        MedicalRecords out = new MedicalRecords();
        for (Tag raw : tag.getList(PATIENTS, Tag.TAG_COMPOUND)) {
            CompoundTag patient = (CompoundTag) raw;
            if (!patient.hasUUID("id")) {
                continue;
            }
            List<RecordLine> lines = new ArrayList<>();
            for (Tag rawLine : patient.getList(LINES, Tag.TAG_COMPOUND)) {
                CompoundTag line = (CompoundTag) rawLine;
                RecordKind kind = kindOf(line.getString("k"));
                if (kind == null || !line.hasUUID("a") || line.getString("t").isEmpty()) {
                    continue;
                }
                List<String> args = new ArrayList<>();
                for (Tag a : line.getList("args", Tag.TAG_STRING)) {
                    args.add(a.getAsString());
                }
                lines.add(new RecordLine(line.getLong("g"), line.getLong("d"), line.getLong("e"), kind,
                        line.getUUID("a"), line.getString("n"), line.getString("t"), args));
            }
            UUID id = patient.getUUID("id");
            out.records.put(id, lines);
            if (!patient.getString("name").isEmpty()) {
                out.names.put(id, patient.getString("name"));
            }
        }
        return out;
    }

    private static RecordKind kindOf(String name) {
        for (RecordKind k : RecordKind.values()) {
            if (k.name().equals(name)) {
                return k;
            }
        }
        return null;
    }
}
