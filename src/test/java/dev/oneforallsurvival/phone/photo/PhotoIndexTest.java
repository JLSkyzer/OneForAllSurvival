package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoIndex.Entry;
import dev.oneforallsurvival.phone.photo.PhotoIndex.Removal;
import dev.oneforallsurvival.phone.photo.PhotoIndex.Room;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

/** L'index des photos : quota par auteur et sur le serveur, retirées non comptées, relecture tolérante. */
class PhotoIndexTest {

    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();
    private static final UUID PHONE = UUID.randomUUID();

    private static Entry entry(UUID author, long at) {
        return new Entry(UUID.randomUUID(), author, author == ALICE ? "Alice" : "Bob", PHONE, at, 1_000, false, null);
    }

    private static PhotoIndex reload(PhotoIndex index) {
        return PhotoIndex.load(index.save(new CompoundTag()));
    }

    @Test
    void leQuotaDUnAuteurSeCompteParAuteur() {
        PhotoIndex index = new PhotoIndex();
        for (int i = 0; i < 3; i++) {
            index.add(entry(ALICE, i));
        }
        index.add(entry(BOB, 9));
        assertEquals(3, index.countBy(ALICE));
        assertEquals(1, index.countBy(BOB));
        assertEquals(Room.YES, index.room(ALICE, 4, 100));
        assertEquals(Room.PLAYER_FULL, index.room(ALICE, 3, 100));
        assertEquals(Room.YES, index.room(BOB, 3, 100));
    }

    @Test
    void leQuotaDuServeurCompteTousLesAuteurs() {
        PhotoIndex index = new PhotoIndex();
        index.add(entry(ALICE, 1));
        index.add(entry(ALICE, 2));
        index.add(entry(BOB, 3));
        assertEquals(Room.SERVER_FULL, index.room(BOB, 10, 3));
        assertEquals(Room.YES, index.room(BOB, 10, 4));
        // Le plafond du joueur passe avant celui du serveur.
        assertEquals(Room.PLAYER_FULL, index.room(ALICE, 2, 3));
    }

    @Test
    void lesRetireesNeComptentNiPourLAuteurNiPourLeServeur() {
        PhotoIndex index = new PhotoIndex();
        Entry a = entry(ALICE, 1);
        Entry b = entry(ALICE, 2);
        index.add(a);
        index.add(b);
        assertEquals(Room.PLAYER_FULL, index.room(ALICE, 2, 10));
        assertTrue(index.markRemoved(a.id(), new Removal(UUID.randomUUID(), 50)));
        assertEquals(1, index.countBy(ALICE));
        assertEquals(1, index.liveCount());
        assertEquals(Room.YES, index.room(ALICE, 2, 10));
        assertEquals(2, index.size(), "la retirée reste à l'index");
        assertFalse(index.live().contains(a.id()));
        assertTrue(index.live().contains(b.id()));
        assertTrue(index.get(a.id()).orElseThrow().removed() != null);
        // Retirer deux fois, ou une inconnue, ne fait rien.
        assertFalse(index.markRemoved(a.id(), new Removal(UUID.randomUUID(), 60)));
        assertFalse(index.markRemoved(UUID.randomUUID(), new Removal(UUID.randomUUID(), 60)));
    }

    @Test
    void byRendLesPhotosDeLAuteurLaPlusRecenteEnTeteRetireesComprises() {
        PhotoIndex index = new PhotoIndex();
        Entry old = entry(ALICE, 10);
        Entry recent = entry(ALICE, 30);
        Entry mid = entry(ALICE, 20);
        index.add(old);
        index.add(recent);
        index.add(mid);
        index.add(entry(BOB, 99));
        index.markRemoved(mid.id(), new Removal(UUID.randomUUID(), 1));
        List<Entry> by = index.by(ALICE);
        assertEquals(List.of(recent.id(), mid.id(), old.id()), by.stream().map(Entry::id).toList());
    }

    @Test
    void unIdentifiantDejaRangeEstRefuse() {
        PhotoIndex index = new PhotoIndex();
        Entry e = entry(ALICE, 1);
        assertTrue(index.add(e));
        assertFalse(index.add(e));
        assertEquals(1, index.size());
    }

    @Test
    void lAllerRetourNbtGardeToutCeQuiCompte() {
        PhotoIndex index = new PhotoIndex();
        Entry kept = new Entry(UUID.randomUUID(), ALICE, "Alice", PHONE, 12_345L, 4_321, true, null);
        Entry gone = entry(BOB, 7);
        UUID staff = UUID.randomUUID();
        index.add(kept);
        index.add(gone);
        index.markRemoved(gone.id(), new Removal(staff, 99L));
        index.addNotice(BOB, gone.id());
        PhotoIndex back = reload(index);
        assertEquals(kept, back.get(kept.id()).orElseThrow());
        Entry g = back.get(gone.id()).orElseThrow();
        assertEquals(new Removal(staff, 99L), g.removed());
        assertEquals(BOB, g.author());
        assertEquals(1, back.countBy(ALICE));
        assertEquals(0, back.countBy(BOB));
        assertEquals(List.of(gone.id()), back.takeNotices(BOB));
        assertTrue(back.takeNotices(BOB).isEmpty(), "un avis ne se rend qu'une fois");
    }

    @Test
    void unNbtCorrompuEstToleré() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        // Sans identifiant, sans auteur, un élément qui n'est pas un composé n'est pas dans la liste (liste typée).
        list.add(new CompoundTag());
        CompoundTag half = new CompoundTag();
        half.putUUID("id", UUID.randomUUID());
        list.add(half);
        CompoundTag good = new CompoundTag();
        UUID id = UUID.randomUUID();
        good.putUUID("id", id);
        good.putUUID("author", ALICE);
        good.putUUID("phone", PHONE);
        good.putString("name", "x".repeat(500));
        good.putInt("bytes", -5);
        list.add(good);
        list.add(good.copy());
        tag.put("photos", list);
        // Une liste du mauvais type est lue comme absente.
        ListTag wrong = new ListTag();
        wrong.add(StringTag.valueOf("n'importe quoi"));
        tag.put("notices", wrong);
        PhotoIndex index = PhotoIndex.load(tag);
        assertEquals(1, index.size(), "une seule entrée valide, sans doublon");
        Entry e = index.get(id).orElseThrow();
        assertEquals(PhotoIndex.MAX_NAME, e.authorName().length());
        assertEquals(0, e.bytes());
        assertEquals(0, PhotoIndex.load(new CompoundTag()).size());
        // Un NBT d'un autre type de données ne plante pas.
        CompoundTag alien = new CompoundTag();
        alien.putString("photos", "oups");
        assertEquals(0, PhotoIndex.load(alien).size());
    }

    @Test
    void lesRetireesGardeesSontBornees() {
        PhotoIndex index = new PhotoIndex();
        UUID first = null;
        for (int i = 0; i < PhotoIndex.MAX_REMOVED + 5; i++) {
            Entry e = entry(ALICE, i);
            index.add(e);
            index.markRemoved(e.id(), new Removal(UUID.randomUUID(), i));
            if (i == 0) {
                first = e.id();
            }
        }
        assertEquals(PhotoIndex.MAX_REMOVED, index.size());
        assertFalse(index.get(first).isPresent(), "la plus ancienne retirée s'oublie");
    }

    @Test
    void lesAvisSontBornesParAuteur() {
        PhotoIndex index = new PhotoIndex();
        for (int i = 0; i < PhotoIndex.MAX_NOTICES_PER_AUTHOR + 10; i++) {
            index.addNotice(ALICE, UUID.randomUUID());
        }
        assertEquals(PhotoIndex.MAX_NOTICES_PER_AUTHOR, index.pendingNotices(ALICE));
        UUID same = UUID.randomUUID();
        index.addNotice(BOB, same);
        index.addNotice(BOB, same);
        assertEquals(1, index.pendingNotices(BOB));
    }

    @Test
    void leToStringNeSortNiAuteurNiTelephone() {
        Entry e = entry(ALICE, 1);
        String text = e.toString() + new Removal(ALICE, 3) + new PhotoLog.Line(1, PhotoLog.Kind.UPLOAD, e.id(), ALICE,
                "Alice", PHONE, 12);
        assertFalse(text.contains(ALICE.toString()), text);
        assertFalse(text.contains(PHONE.toString()), text);
        assertFalse(text.contains("Alice"), text);
        assertTrue(text.contains(e.id().toString()));
    }
}
