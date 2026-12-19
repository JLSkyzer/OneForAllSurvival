package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.DownedService;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Ce que dit chaque ligne du dossier : comment elle se compose (clé de traduction et arguments) et comment elle se
 * relit. Aucune phrase ici : tout est dans {@code lang/}. Les arguments sont des identifiants (objet, partie du corps)
 * ou le texte d'une note, jamais un joueur ni le nom donné à une pile.
 */
public final class RecordText {

    private static final String KEY = "record.oneforallsurvival.";
    private static final String PART_KEY = "oneforallsurvival.care.part.";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);

    private RecordText() {}

    /** L'instant d'une ligne : temps du monde, heure du monde, date réelle. */
    public record Stamp(long gameTime, long dayTime, long epochMillis) {

        public static Stamp now(MinecraftServer server) {
            return new Stamp(server.overworld().getGameTime(), server.overworld().getDayTime(),
                    System.currentTimeMillis());
        }
    }

    /** L'auteur d'une ligne : personne, ni identifiant ni nom, s'il cache son visage (comme au casier de la police). */
    public record Author(UUID id, String name) {

        static final Author NONE = new Author(RecordLine.NOBODY, "");

        public static Author of(@Nullable ServerPlayer player) {
            return player == null || NameVisibility.hidesName(player) ? NONE
                    : new Author(player.getUUID(), player.getGameProfile().getName());
        }
    }

    // --- Composer --------------------------------------------------------------------------------------------------

    /** La ligne d'un soin fini ; {@code part} nulle pour un objet qui agit sur tout le corps. */
    public static RecordLine care(Stamp at, UUID author, String authorName, CareLevel level, ResourceLocation item,
            @Nullable String part) {
        RecordKind kind = RecordRules.kindOf(level);
        String name = kind == RecordKind.FIRST_AID ? "first_aid" : "care";
        return part == null
                ? line(at, kind, author, authorName, name + "_whole", List.of(item.toString()))
                : line(at, kind, author, authorName, name, List.of(item.toString(), part));
    }

    /** Une mise à terre : sans auteur ni argument, jamais le nom d'un agresseur (feature 57 de la police). */
    public static RecordLine downed(Stamp at) {
        return line(at, RecordKind.DOWNED, RecordLine.NOBODY, "", "downed", List.of());
    }

    /** Une mise à terre par un mob : l'identifiant de son type en argument (un mob n'est pas un joueur). */
    public static RecordLine downedByMob(Stamp at, String entityTypeId) {
        return line(at, RecordKind.DOWNED, RecordLine.NOBODY, "", "downed_by_mob", List.of(entityTypeId));
    }

    /** Un relevage ; seuls le médecin et le défibrillateur ont un auteur. */
    public static RecordLine revived(Stamp at, DownedService.Revival how, UUID author, String authorName) {
        boolean signed = signed(how);
        return line(at, RecordKind.REVIVED, signed ? author : RecordLine.NOBODY, signed ? authorName : "",
                "revived." + how.name().toLowerCase(Locale.ROOT), List.of());
    }

    /**
     * Une étape d'une fracture : {@code found} (constatée), {@code cast} (plâtrée, seule signée), {@code healed}
     * (consolidée).
     */
    public static RecordLine fracture(Stamp at, UUID author, String authorName, String step, String part) {
        boolean signed = step.equals("cast");
        return line(at, RecordKind.FRACTURE, signed ? author : RecordLine.NOBODY, signed ? authorName : "",
                "fracture." + step, List.of(part));
    }

    /** Une étape d'une infection : {@code local}, {@code fever}, {@code severe} (atteinte) ou {@code healed}. */
    public static RecordLine infection(Stamp at, String step, String part) {
        return line(at, RecordKind.INFECTION, RecordLine.NOBODY, "", "infection." + step, List.of(part));
    }

    /** Une radiographie faite, signée du médecin : {@code count} fractures marquées sur le cliché (cachées comprises). */
    public static RecordLine xray(Stamp at, UUID author, String authorName, int count) {
        return line(at, RecordKind.XRAY, author, authorName, count == 0 ? "xray.none" : "xray.marks",
                count == 0 ? List.of() : List.of(Integer.toString(count)));
    }

    /** Une opération réussie, signée du médecin : {@code type} est le nom du type ({@code internal_bleeding}). */
    public static RecordLine operation(Stamp at, UUID author, String authorName, String type, String part) {
        return line(at, RecordKind.OPERATION, author, authorName, "operation." + type, List.of(part));
    }

    /** Un séjour au lit d'hôpital (lot M6), écrit à la sortie : sa durée en minutes, sans auteur. */
    public static RecordLine stay(Stamp at, int minutes) {
        return line(at, RecordKind.STAY, RecordLine.NOBODY, "", "stay", List.of(Integer.toString(minutes)));
    }

    /**
     * Le constat d'une agression (lot P4, feature 57), signé du médecin : {@code phase} est {@code downed} ou
     * {@code finished} ; les arguments sont la nature, l'objet tenu, le lieu, la date réelle des faits et le nombre de coups.
     * <b>Aucun joueur, jamais</b> : ni l'agresseur ni un nom dans les arguments.
     */
    public static RecordLine assault(Stamp at, UUID author, String authorName, String phase, String nature, String item,
            String where, long factsEpochMillis, int hits) {
        return line(at, RecordKind.ASSAULT, author, authorName, "assault." + phase,
                List.of(nature, item, where, Long.toString(factsEpochMillis), Integer.toString(hits)));
    }

    /** Du charbon actif donné par un médecin (cahier des substances, feature 138). */
    public static RecordLine detox(ServerPlayer patient, ServerPlayer doctor) {
        return line(Stamp.now(patient.server), RecordKind.DETOX, doctor.getUUID(), doctor.getGameProfile().getName(),
                "detox", List.of());
    }

    public static RecordLine note(Stamp at, UUID author, String authorName, String text) {
        return line(at, RecordKind.NOTE, author, authorName, "note", List.of(text));
    }

    private static boolean signed(DownedService.Revival how) {
        return how == DownedService.Revival.DOCTOR || how == DownedService.Revival.DEFIBRILLATOR;
    }

    private static RecordLine line(Stamp at, RecordKind kind, UUID author, String authorName, String key,
            List<String> args) {
        return new RecordLine(at.gameTime(), at.dayTime(), at.epochMillis(), kind, author, authorName, KEY + key, args);
    }

    // --- Relire ----------------------------------------------------------------------------------------------------

    /** La phrase de la ligne, sans date ni auteur. */
    public static Component text(RecordLine line) {
        return switch (line.kind()) {
            case CARE, FIRST_AID -> line.args().size() > 1
                    ? Component.translatable(line.textKey(), item(arg(line, 0)),
                            Component.translatable(PART_KEY + arg(line, 1)))
                    : Component.translatable(line.textKey(), item(arg(line, 0)));
            case NOTE -> Component.translatable(line.textKey(), Component.literal(arg(line, 0)));
            case DETOX -> Component.translatable(line.textKey());
            case DOWNED -> line.args().isEmpty() ? Component.translatable(line.textKey())
                    : Component.translatable(line.textKey(), entity(arg(line, 0)));
            case REVIVED -> Component.translatable(line.textKey());
            case FRACTURE, INFECTION, OPERATION -> Component.translatable(line.textKey(),
                    Component.translatable(PART_KEY + arg(line, 0)));
            case STAY -> Component.translatable(line.textKey(), arg(line, 0));
            case ASSAULT -> Component.translatable(line.textKey(),
                    Component.translatable("oneforallsurvival.wound_nature." + arg(line, 0)), heldItem(arg(line, 1)),
                    arg(line, 2), date(parseLong(arg(line, 3))), arg(line, 4));
            case XRAY -> line.args().isEmpty() ? Component.translatable(line.textKey())
                    : Component.translatable(line.textKey(), arg(line, 0));
        };
    }

    /** Le nom à montrer à côté de la ligne ; « inconnu masqué » pour un geste fait sans visage ; vide sinon. */
    public static java.util.Optional<Component> author(RecordLine line) {
        if (!line.authorName().isEmpty()) {
            return java.util.Optional.of(Component.literal(line.authorName()));
        }
        boolean someone = switch (line.kind()) {
            case CARE, FIRST_AID, NOTE, XRAY, OPERATION, ASSAULT, DETOX -> true;
            case REVIVED -> line.textKey().equals(KEY + "revived.doctor")
                    || line.textKey().equals(KEY + "revived.defibrillator");
            case DOWNED, INFECTION, STAY -> false;
            case FRACTURE -> line.textKey().equals(KEY + "fracture.cast");
        };
        return someone ? java.util.Optional.of(NameVisibility.maskedName()) : java.util.Optional.empty();
    }

    /** Le jour du monde, qui change à minuit : le même que la liste des joueurs. */
    public static long day(long dayTime) {
        return Math.floorDiv(dayTime + 6000, 24000) + 1;
    }

    /** La date réelle, à l'heure du serveur. */
    public static String date(long epochMillis) {
        return DATE.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    private static long parseLong(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** « avec une épée en fer », ou « à mains nues » quand rien n'était tenu. */
    private static Component heldItem(String id) {
        return id.equals("minecraft:air") ? Component.translatable(KEY + "assault.bare_hands")
                : Component.translatable(KEY + "assault.with", item(id));
    }

    private static String arg(RecordLine line, int i) {
        return i < line.args().size() ? line.args().get(i) : "";
    }

    /** Le nom du type de mob ; un type disparu du pack garde son identifiant. */
    private static Component entity(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ENTITY_TYPE.containsKey(key)
                ? Component.translatable(BuiltInRegistries.ENTITY_TYPE.get(key).getDescriptionId())
                : Component.literal(id);
    }

    /** Le nom de l'objet (jamais celui d'une pile renommée) ; un objet disparu du pack garde son identifiant. */
    private static Component item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Item item = key != null && ForgeRegistries.ITEMS.containsKey(key) ? ForgeRegistries.ITEMS.getValue(key) : null;
        return item == null ? Component.literal(id) : Component.translatable(item.getDescriptionId());
    }
}
