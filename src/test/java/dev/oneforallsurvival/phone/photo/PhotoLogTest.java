package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoLog.Kind;
import dev.oneforallsurvival.phone.photo.PhotoLog.Line;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le journal des photos : borné à 2 000 lignes, la plus ancienne tombe ; relecture tolérante. */
class PhotoLogTest {

    private static final UUID AUTHOR = UUID.randomUUID();
    private static final UUID PHONE = UUID.randomUUID();

    private static Line line(long at, Kind kind) {
        return new Line(at, kind, UUID.randomUUID(), AUTHOR, "Alice", PHONE, 100);
    }

    @Test
    void leJournalEstBorneEtLaPlusAncienneTombe() {
        PhotoLog log = new PhotoLog();
        for (int i = 0; i < PhotoLog.MAX_LINES + 25; i++) {
            log.append(line(i, Kind.UPLOAD));
        }
        assertEquals(PhotoLog.MAX_LINES, log.size());
        List<Line> latest = log.latest(PhotoLog.MAX_LINES + 100);
        assertEquals(PhotoLog.MAX_LINES, latest.size());
        assertEquals(PhotoLog.MAX_LINES + 24, latest.get(0).atMillis(), "la plus récente en tête");
        assertEquals(25, latest.get(latest.size() - 1).atMillis(), "les 25 plus anciennes sont tombées");
    }

    @Test
    void latestRendLesPlusRecentesDAbord() {
        PhotoLog log = new PhotoLog();
        log.append(line(1, Kind.UPLOAD));
        log.append(line(2, Kind.STAFF_REMOVED));
        log.append(line(3, Kind.SWEPT));
        assertEquals(List.of(3L, 2L), log.latest(2).stream().map(Line::atMillis).toList());
        assertTrue(log.latest(0).isEmpty());
    }

    @Test
    void lAllerRetourNbtGardeLOrdreEtLesChamps() {
        PhotoLog log = new PhotoLog();
        Line a = new Line(5, Kind.STAFF_REMOVED, UUID.randomUUID(), AUTHOR, "Alice", PHONE, 777);
        log.append(line(4, Kind.UPLOAD));
        log.append(a);
        PhotoLog back = PhotoLog.load(log.save(new CompoundTag()));
        assertEquals(2, back.size());
        assertEquals(a, back.latest(1).get(0));
    }

    @Test
    void uneLigneIllisibleOuUnGenreInconnuEstIgnore() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        CompoundTag odd = new CompoundTag();
        odd.putUUID("photo", UUID.randomUUID());
        odd.putUUID("author", AUTHOR);
        odd.putUUID("phone", PHONE);
        odd.putString("kind", "NOUVEAU_GENRE");
        list.add(odd);
        CompoundTag good = odd.copy();
        good.putString("kind", "SWEPT");
        good.putInt("bytes", -3);
        list.add(good);
        tag.put("lines", list);
        PhotoLog log = PhotoLog.load(tag);
        assertEquals(1, log.size());
        assertEquals(0, log.latest(1).get(0).bytes());
        assertEquals(0, PhotoLog.load(new CompoundTag()).size());
    }

    @Test
    void unNbtDePlusDeLignesQueLaBorneNeGardeQueLesDernieres() {
        PhotoLog big = new PhotoLog();
        for (int i = 0; i < PhotoLog.MAX_LINES; i++) {
            big.append(line(i, Kind.UPLOAD));
        }
        CompoundTag tag = big.save(new CompoundTag());
        ListTag lines = tag.getList("lines", 10);
        for (int i = 0; i < 50; i++) {
            CompoundTag extra = lines.getCompound(0).copy();
            extra.putLong("at", 10_000 + i);
            lines.add(extra);
        }
        PhotoLog back = PhotoLog.load(tag);
        assertEquals(PhotoLog.MAX_LINES, back.size());
        assertEquals(10_049, back.latest(1).get(0).atMillis());
    }
}
