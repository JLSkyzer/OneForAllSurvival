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
            case DOWNED, REVIVED -> Component.translatable(line.textKey());
            case FRACTURE, INFECTION, OPERATION -> Component.translatable(line.textKey(),
                    Component.translatable(PART_KEY + arg(line, 0)));
            case STAY -> Component.translatable(line.textKey(), arg(line, 0));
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
            case CARE, FIRST_AID, NOTE, XRAY, OPERATION -> true;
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

    private static String arg(RecordLine line, int i) {
        return i < line.args().size() ? line.args().get(i) : "";
    }

    /** Le nom de l'objet (jamais celui d'une pile renommée) ; un objet disparu du pack garde son identifiant. */
    private static Component item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Item item = key != null && ForgeRegistries.ITEMS.containsKey(key) ? ForgeRegistries.ITEMS.getValue(key) : null;
        return item == null ? Component.literal(id) : Component.translatable(item.getDescriptionId());
    }
}
