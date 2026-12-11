package dev.oneforallsurvival.police;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * L'extrait de casier : un livre écrit vanilla, que tout le monde lit et dont la copie au craft porte la mention du jeu.
 * Minecraft borne le titre enregistré à 32 caractères (au-delà le livre est dit invalide) : le titre enregistré est
 * court, le titre entier est le nom de la pile.
 */
final class RecordExtract {

    static final String AUTHOR = "Police";
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM/yy HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private RecordExtract() {}

    static ItemStack book(String name, List<CriminalRecords.Line> lines, long now) {
        List<List<ExtractLayout.Piece<Component>>> entries = new ArrayList<>();
        List<ExtractLayout.Piece<Component>> head = new ArrayList<>();
        plain(head, "Extrait de casier");
        plain(head, name);
        plain(head, "Établi le " + DAY.format(Instant.ofEpochMilli(now)));
        entries.add(head);
        if (lines.isEmpty()) {
            List<ExtractLayout.Piece<Component>> none = new ArrayList<>();
            plain(none, "Aucune ligne au casier.");
            entries.add(none);
        }
        for (int i = lines.size() - 1; i >= 0; i--) {
            entries.add(entry(lines.get(i), name));
        }
        ExtractLayout.Pages<Component> laid = ExtractLayout.paginate(entries, Component.empty());

        ListTag pages = new ListTag();
        for (int p = 0; p < laid.pages().size(); p++) {
            List<ExtractLayout.Piece<Component>> page = new ArrayList<>(laid.pages().get(p));
            if (laid.cut() && p == laid.pages().size() - 1) {
                // La dernière ligne dit que des lignes plus anciennes manquent.
                page.set(page.size() - 1, new ExtractLayout.Piece<>(Component.literal("(suite coupée)"), 1));
            }
            MutableComponent text = Component.empty();
            for (int i = 0; i < page.size(); i++) {
                if (i > 0) {
                    text.append("\n");
                }
                text.append(page.get(i).content());
            }
            pages.add(StringTag.valueOf(Component.Serializer.toJson(text)));
        }

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Casier : " + name);
        tag.putString("author", AUTHOR);
        tag.putBoolean("resolved", true);
        tag.put("pages", pages);
        book.setHoverName(Component.literal("Extrait de casier : " + name).withStyle(s -> s.withItalic(false)));
        return book;
    }

    private static List<ExtractLayout.Piece<Component>> entry(CriminalRecords.Line line, String subject) {
        List<ExtractLayout.Piece<Component>> out = new ArrayList<>();
        plain(out, TIME.format(Instant.ofEpochMilli(line.time())));
        String text = line.action() == PoliceAction.RECORD_NOTE ? "Note : " + line.text() : line.text();
        Matcher item = PoliceText.ITEM.matcher(line.text());
        if (line.action() == PoliceAction.CONFISCATE && item.find()) {
            // Le nom traduit n'est connu que du client, qui coupera lui-même : place comptée large, d'un seul bloc.
            String widest = text.replace(item.group(1), "x".repeat(2 * ExtractLayout.WIDTH));
            out.add(new ExtractLayout.Piece<>(PoliceText.detail(line.action(), line.text()),
                    ExtractLayout.wrap(widest, ExtractLayout.WIDTH).size() + 1));
        } else {
            plain(out, text);
        }
        if (PoliceText.endedByItself(line, subject)) {
            return out;
        }
        if (line.authorName().isEmpty()) {
            out.add(new ExtractLayout.Piece<>(Component.literal("par ").append(PoliceText.author(line)), 1));
        } else {
            plain(out, "par " + line.authorName());
        }
        return out;
    }

    private static void plain(List<ExtractLayout.Piece<Component>> out, String text) {
        for (String line : ExtractLayout.wrap(text, ExtractLayout.WIDTH)) {
            out.add(new ExtractLayout.Piece<>(Component.literal(line), 1));
        }
    }
}
