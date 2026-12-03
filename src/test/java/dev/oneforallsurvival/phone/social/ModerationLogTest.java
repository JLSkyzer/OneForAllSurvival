package dev.oneforallsurvival.phone.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.social.ModerationLog.Family;
import dev.oneforallsurvival.phone.social.ModerationLog.Kind;
import dev.oneforallsurvival.phone.social.ModerationLog.Line;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le journal de modération : borné par famille, plus récent d'abord, relu sans planter, auteur jamais dans un texte. */
class ModerationLogTest {

    private static final UUID TARGET = new UUID(1, 1);
    private static final UUID AUTHOR = new UUID(2, 2);
    private static final UUID STAFF = new UUID(3, 3);

    private static Line line(long at, Family family) {
        return new Line(at, family, Kind.REMOVED, new UUID(9, at), AUTHOR, "Ines", STAFF);
    }

    @Test
    void lePlusRecentVientEnPremier() {
        ModerationLog log = new ModerationLog();
        log.add(line(1, Family.ECHO));
        log.add(line(2, Family.ECHO));
        log.add(line(3, Family.ECHO));
        List<Line> out = log.recent(Family.ECHO, 2);
        assertEquals(2, out.size());
        assertEquals(3, out.get(0).at());
        assertEquals(2, out.get(1).at());
    }

    @Test
    void lOrdreEstCeluiDEcritureMemeSiLHorlogeRecule() {
        ModerationLog log = new ModerationLog();
        log.add(line(5_000, Family.SHADOW));
        log.add(line(100, Family.SHADOW));
        assertEquals(100, log.recent(Family.SHADOW, 1).get(0).at(), "la dernière écrite, quelle que soit l'heure");
    }

    @Test
    void chaqueFamilleEstBorneeSeule() {
        ModerationLog log = new ModerationLog();
        for (int i = 0; i < ModerationLog.MAX_PER_FAMILY + 50; i++) {
            log.add(line(i, Family.ECHO));
        }
        log.add(line(0, Family.STORE));
        assertEquals(ModerationLog.MAX_PER_FAMILY, log.size(Family.ECHO));
        assertEquals(1, log.size(Family.STORE));
        assertEquals(0, log.size(Family.SHADOW));
        // Les plus anciennes sont tombées : la plus ancienne gardée est la 51e écrite.
        List<Line> all = log.recent(Family.ECHO, 10_000);
        assertEquals(ModerationLog.MAX_PER_FAMILY, all.size());
        assertEquals(50, all.get(all.size() - 1).at());
        assertEquals(ModerationLog.MAX_PER_FAMILY + 49, all.get(0).at());
    }

    @Test
    void lesBornesDeLecture() {
        ModerationLog log = new ModerationLog();
        log.add(line(1, Family.ECHO));
        assertTrue(log.recent(Family.ECHO, 0).isEmpty());
        assertTrue(log.recent(Family.ECHO, -3).isEmpty());
        assertEquals(1, log.recent(Family.ECHO, 100).size());
        assertTrue(log.recent(Family.ADS, 5).isEmpty());
    }

    @Test
    void laLigneAUnAuteurFacultatifEtUnNomBorne() {
        Line anonyme = new Line(7, Family.STORE, Kind.PUBLISHED, TARGET, null, "", null);
        assertNull(anonyme.author());
        assertNull(anonyme.staff());
        Line long_ = new Line(7, Family.ECHO, Kind.POSTED, TARGET, AUTHOR, "x".repeat(500), null);
        assertEquals(Line.MAX_NAME, long_.authorName().length());
        assertEquals(0, new Line(-9, Family.ECHO, Kind.POSTED, TARGET, null, "", null).at(), "pas d'heure négative");
    }

    @Test
    void ecritureEtRelectureDonnentLaMemeChose() {
        ModerationLog log = new ModerationLog();
        log.add(line(1, Family.ECHO));
        log.add(new Line(2, Family.SHADOW, Kind.BANNED, TARGET, null, "", STAFF));
        log.add(new Line(3, Family.STORE, Kind.PUBLISHED, TARGET, null, "", STAFF));
        CompoundTag tag = log.save(new CompoundTag());
        ModerationLog back = ModerationLog.load(tag);
        for (Family f : Family.values()) {
            assertEquals(log.recent(f, 100), back.recent(f, 100), f.name());
        }
        assertFalse(back.isDirty());
    }

    @Test
    void unNbtCorrompuNePlantePasEtNeGardeQueLeValide() {
        CompoundTag tag = new CompoundTag();
        ListTag echo = new ListTag();
        echo.add(new CompoundTag());
        CompoundTag mauvaisGenre = lineTag(1, "ECHO", "NOPE");
        echo.add(mauvaisGenre);
        CompoundTag sansCible = lineTag(2, "ECHO", "REMOVED");
        sansCible.remove("target");
        echo.add(sansCible);
        echo.add(lineTag(4, "ECHO", "REMOVED"));
        CompoundTag negatif = lineTag(-5, "ECHO", "POSTED");
        echo.add(negatif);
        tag.put("lines", echo);
        ModerationLog back = ModerationLog.load(tag);
        List<Line> kept = back.recent(Family.ECHO, 10);
        assertEquals(2, kept.size(), "seules les deux lignes lisibles restent");
        assertEquals(0, kept.get(0).at(), "l'heure négative est ramenée à zéro");
        assertEquals(4, kept.get(1).at());
        // Une famille inconnue est ignorée, un « lines » absent ou d'un autre type donne un journal vide.
        assertEquals(0, ModerationLog.load(new CompoundTag()).size(Family.ECHO));
        CompoundTag bizarre = new CompoundTag();
        bizarre.putString("lines", "x");
        assertEquals(0, ModerationLog.load(bizarre).size(Family.ECHO));
    }

    @Test
    void unNbtTropGrosEstRameneAuPlafondEnGardantLesPlusRecentes() {
        CompoundTag tag = new CompoundTag();
        ListTag lines = new ListTag();
        for (int i = 0; i < ModerationLog.MAX_PER_FAMILY + 10; i++) {
            lines.add(lineTag(i, "SHADOW", "BANNED"));
        }
        tag.put("lines", lines);
        ModerationLog back = ModerationLog.load(tag);
        assertEquals(ModerationLog.MAX_PER_FAMILY, back.size(Family.SHADOW));
        assertEquals(ModerationLog.MAX_PER_FAMILY + 9, back.recent(Family.SHADOW, 1).get(0).at());
    }

    @Test
    void leToStringNeMontreNiAuteurNiNomNiIdentifiant() {
        Line l = new Line(1, Family.ECHO, Kind.REMOVED, TARGET, AUTHOR, "Ines", STAFF);
        String text = l.toString();
        assertFalse(text.contains("Ines"));
        assertFalse(text.contains(AUTHOR.toString()));
        assertFalse(text.contains(TARGET.toString()));
        assertFalse(text.contains(STAFF.toString()));
        ModerationLog log = new ModerationLog();
        log.add(l);
        assertFalse(log.toString().contains("Ines"));
    }

    private static CompoundTag lineTag(long at, String family, String kind) {
        CompoundTag t = new CompoundTag();
        t.putLong("at", at);
        t.putString("family", family);
        t.putString("kind", kind);
        t.putUUID("target", new UUID(5, at));
        t.putUUID("author", AUTHOR);
        t.putString("authorName", "Ines");
        return t;
    }
}
