package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhoneGallery.AddResult;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Les galeries des téléphones (lot T4, tâche 4) : plafond, ordre, doublon, retrait partout, sauvegarde tolérante. */
class PhoneGalleryTest {

    private static final UUID PHONE = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();

    private static PhotoRef ref(long at) {
        return new PhotoRef(UUID.randomUUID(), at, at % 2 == 0);
    }

    @Test
    void laPlusRecenteEstEnTeteEtUnDoublonNeSeRangePasDeuxFois() {
        PhoneGallery g = new PhoneGallery();
        PhotoRef a = ref(1);
        PhotoRef b = ref(2);
        assertEquals(AddResult.ADDED, g.add(PHONE, a, 10));
        assertEquals(AddResult.ADDED, g.add(PHONE, b, 10));
        assertEquals(List.of(b, a), g.photos(PHONE));
        assertEquals(AddResult.ALREADY, g.add(PHONE, a, 10));
        assertEquals(2, g.count(PHONE));
        assertEquals(List.of(b, a), g.photos(PHONE), "le doublon ne change pas l'ordre");
    }

    @Test
    void lePlafondRefuseSansRienChanger() {
        PhoneGallery g = new PhoneGallery();
        for (int i = 0; i < 3; i++) {
            assertEquals(AddResult.ADDED, g.add(PHONE, ref(i), 3));
        }
        PhotoRef trop = ref(99);
        assertEquals(AddResult.FULL, g.add(PHONE, trop, 3));
        assertFalse(g.contains(PHONE, trop.id()));
        assertEquals(3, g.count(PHONE));
        // Un doublon dans une galerie pleine se dit « déjà là », pas « pleine ».
        PhotoRef deja = g.photos(PHONE).get(0);
        assertEquals(AddResult.ALREADY, g.add(PHONE, deja, 3));
        // Chaque téléphone a sa galerie.
        assertEquals(AddResult.ADDED, g.add(AUTRE, ref(5), 3));
    }

    @Test
    void lePlafondDuJeuEstCeluiDuCahierEtNeDepasseJamaisLaBorneDure() {
        PhoneGallery g = new PhoneGallery();
        for (int i = 0; i < 200; i++) {
            assertEquals(AddResult.ADDED, g.add(PHONE, ref(i)), "photo " + i);
        }
        assertEquals(AddResult.FULL, g.add(PHONE, ref(200)));
        // Un plafond réglé au-delà de la borne dure ne la dépasse pas.
        PhoneGallery h = new PhoneGallery();
        for (int i = 0; i < PhoneGallery.MAX_PER_PHONE; i++) {
            h.add(PHONE, ref(i), Integer.MAX_VALUE);
        }
        assertEquals(PhoneGallery.MAX_PER_PHONE, h.count(PHONE));
        assertEquals(AddResult.FULL, h.add(PHONE, ref(1), Integer.MAX_VALUE));
    }

    @Test
    void retirerUnePhotoNeToucheQueCetteGalerie() {
        PhoneGallery g = new PhoneGallery();
        PhotoRef a = ref(1);
        g.add(PHONE, a, 10);
        g.add(AUTRE, a, 10);
        assertTrue(g.remove(PHONE, a.id()));
        assertFalse(g.remove(PHONE, a.id()));
        assertFalse(g.contains(PHONE, a.id()));
        assertTrue(g.contains(AUTRE, a.id()));
        assertEquals(Set.of(a.id()), g.referenced(), "l'autre galerie la cite encore");
    }

    @Test
    void retirerUnePhotoPartoutRendLesTelephonesQuiLaGardaient() {
        PhoneGallery g = new PhoneGallery();
        PhotoRef a = ref(1);
        PhotoRef b = ref(2);
        g.add(PHONE, a, 10);
        g.add(PHONE, b, 10);
        g.add(AUTRE, a, 10);
        assertEquals(Set.of(PHONE, AUTRE), g.removeEverywhere(a.id()));
        assertEquals(List.of(b), g.photos(PHONE));
        assertEquals(0, g.count(AUTRE));
        assertEquals(Set.of(b.id()), g.referenced());
        assertTrue(g.removeEverywhere(a.id()).isEmpty());
    }

    @Test
    void effacerUnTelephoneVideSaGalerieEtLaisseLesAutres() {
        PhoneGallery g = new PhoneGallery();
        PhotoRef a = ref(1);
        PhotoRef b = ref(2);
        g.add(PHONE, a, 10);
        g.add(AUTRE, b, 10);
        assertEquals(List.of(a), g.clear(PHONE));
        assertEquals(0, g.count(PHONE));
        assertEquals(List.of(b), g.photos(AUTRE));
        assertEquals(Set.of(b.id()), g.referenced());
        assertTrue(g.clear(PHONE).isEmpty());
    }

    @Test
    void laGalerieSurvitAUneEcritureEtUneLecture() {
        PhoneGallery g = new PhoneGallery();
        PhotoRef a = ref(10);
        PhotoRef b = ref(11);
        g.add(PHONE, a, 10);
        g.add(PHONE, b, 10);
        g.add(AUTRE, a, 10);
        PhoneGallery relue = PhoneGallery.load(g.save(new CompoundTag()));
        assertEquals(List.of(b, a), relue.photos(PHONE));
        assertEquals(List.of(a), relue.photos(AUTRE));
        assertEquals(g.referenced(), relue.referenced());
    }

    @Test
    void unNbtAbimeNeLeveJamaisEtGardeLeBon() {
        // Vide, sans liste, liste du mauvais genre.
        assertEquals(0, PhoneGallery.load(new CompoundTag()).phones());
        CompoundTag mauvais = new CompoundTag();
        mauvais.putInt("phones", 5);
        assertEquals(0, PhoneGallery.load(mauvais).phones());

        PhoneGallery g = new PhoneGallery();
        PhotoRef bonne = ref(7);
        g.add(PHONE, bonne, 10);
        CompoundTag tag = g.save(new CompoundTag());
        ListTag phones = tag.getList("phones", Tag.TAG_COMPOUND);
        // Une ligne sans téléphone, une sans photos, une avec des photos mal formées, un doublon.
        phones.add(new CompoundTag());
        CompoundTag sansPhotos = new CompoundTag();
        sansPhotos.putUUID("phone", UUID.randomUUID());
        phones.add(sansPhotos);
        CompoundTag melangee = new CompoundTag();
        melangee.putUUID("phone", AUTRE);
        ListTag photos = new ListTag();
        photos.add(new CompoundTag());
        CompoundTag p = new CompoundTag();
        p.putUUID("id", bonne.id());
        p.putLong("at", -5L);
        photos.add(p);
        photos.add(p.copy());
        melangee.put("photos", photos);
        phones.add(melangee);
        PhoneGallery relue = PhoneGallery.load(tag);
        assertEquals(List.of(bonne), relue.photos(PHONE));
        assertEquals(1, relue.count(AUTRE), "la photo mal formée est sautée, le doublon aussi");
        assertEquals(0L, relue.photos(AUTRE).get(0).atMillis(), "date négative ramenée à zéro");
        assertEquals(2, relue.phones());
    }

    @Test
    void uneGalerieTropLongueALaLectureEstCoupeeALaBorne() {
        CompoundTag tag = new CompoundTag();
        ListTag phones = new ListTag();
        CompoundTag line = new CompoundTag();
        line.putUUID("phone", PHONE);
        ListTag photos = new ListTag();
        for (int i = 0; i < PhoneGallery.MAX_PER_PHONE + 50; i++) {
            CompoundTag p = new CompoundTag();
            p.putUUID("id", UUID.randomUUID());
            photos.add(p);
        }
        line.put("photos", photos);
        phones.add(line);
        tag.put("phones", phones);
        assertEquals(PhoneGallery.MAX_PER_PHONE, PhoneGallery.load(tag).count(PHONE));
    }
}
