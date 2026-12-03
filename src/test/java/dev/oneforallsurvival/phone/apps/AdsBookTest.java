package dev.oneforallsurvival.phone.apps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le livre des petites annonces : ordre, comptes par auteur, expiration à sept jours, disque, textes masqués. */
class AdsBookTest {

    private static final UUID ANA = new UUID(1, 1);
    private static final UUID BOB = new UUID(2, 2);
    private static final long DAY = 86_400_000L;

    private static AdsBook.Ad ad(int n, UUID author, long at) {
        return new AdsBook.Ad(new UUID(9, n), author, "Ana", "Titre secret " + n, "Texte caché " + n, "3 pains",
                "0612345678", at);
    }

    private static List<String> titres(List<AdsBook.Ad> ads) {
        return ads.stream().map(AdsBook.Ad::title).toList();
    }

    @Test
    void laPlusRecenteDAbordEtLeCurseurSuit() {
        AdsBook book = new AdsBook();
        for (int i = 0; i < 5; i++) {
            book.add(ad(i, i % 2 == 0 ? ANA : BOB, 1_000 + i));
        }
        List<AdsBook.Ad> first = book.page(a -> true, null, 2);
        assertEquals(List.of("Titre secret 4", "Titre secret 3"), titres(first));
        assertEquals(List.of("Titre secret 2", "Titre secret 1"), titres(book.page(a -> true, first.get(1).id(), 2)));
        assertEquals(List.of(), book.page(a -> true, new UUID(5, 5), 2), "curseur inconnu : rien");
        assertEquals(List.of("Titre secret 3", "Titre secret 1"),
                titres(book.page(a -> a.author().equals(BOB), null, 10)));
        assertEquals(3, book.countOf(ANA));
        assertEquals(2, book.countOf(BOB));
    }

    @Test
    void uneAnnonceExpireAuBoutDeSeptJoursPile() {
        AdsBook book = new AdsBook();
        book.add(ad(1, ANA, 0));
        book.add(ad(2, ANA, DAY));
        assertEquals(0, book.sweep(7 * DAY - 1, 7));
        assertEquals(1, book.sweep(7 * DAY, 7));
        assertEquals(1, book.size());
        assertEquals(1, book.countOf(ANA));
    }

    @Test
    void uneDateDansLeFuturEstRameneeAMaintenant() {
        AdsBook book = new AdsBook();
        book.add(ad(1, ANA, 100 * DAY));
        assertEquals(0, book.sweep(DAY, 7), "l'horloge a reculé : l'annonce reste");
        assertEquals(DAY, book.get(new UUID(9, 1)).orElseThrow().at());
        assertEquals(1, book.sweep(8 * DAY, 7), "et ne vit pas plus de sept jours");
    }

    @Test
    void retirerRendLAnnonce() {
        AdsBook book = new AdsBook();
        book.add(ad(1, ANA, 0));
        assertTrue(book.remove(new UUID(9, 1)).isPresent());
        assertTrue(book.remove(new UUID(9, 1)).isEmpty());
        assertEquals(0, book.size());
    }

    @Test
    void disqueAllerRetour() {
        AdsBook book = new AdsBook();
        book.add(ad(1, ANA, 5));
        book.add(new AdsBook.Ad(new UUID(9, 2), BOB, "Bob", "Sans rien", "", "", "", 6));
        AdsBook back = AdsBook.load(book.save(new CompoundTag()));
        assertEquals(book.page(a -> true, null, 10), back.page(a -> true, null, 10));
        assertFalse(back.get(new UUID(9, 2)).orElseThrow().hasNumber());
        assertTrue(back.get(new UUID(9, 1)).orElseThrow().hasNumber());
    }

    @Test
    void unDisqueCorrompuNeLevePasEtBorneLesTextes() {
        CompoundTag bad = new CompoundTag();
        bad.putString("ads", "x");
        assertEquals(0, AdsBook.load(bad).size());

        ListTag list = new ListTag();
        list.add(new CompoundTag());
        CompoundTag sansTitre = new CompoundTag();
        sansTitre.putUUID("id", new UUID(9, 3));
        sansTitre.putUUID("author", ANA);
        list.add(sansTitre);
        CompoundTag long_ = new CompoundTag();
        long_.putUUID("id", new UUID(9, 4));
        long_.putUUID("author", ANA);
        long_.putString("title", "t".repeat(500));
        long_.putString("text", "x".repeat(5_000));
        long_.putString("price", "p".repeat(500));
        long_.putString("number", "9".repeat(500));
        long_.putLong("at", -50);
        list.add(long_);
        CompoundTag tag = new CompoundTag();
        tag.put("ads", list);
        AdsBook back = AdsBook.load(tag);
        assertEquals(1, back.size());
        AdsBook.Ad ad = back.get(new UUID(9, 4)).orElseThrow();
        assertEquals(AdsBook.MAX_TITLE, ad.title().length());
        assertEquals(AdsBook.MAX_TEXT, ad.text().length());
        assertEquals(AdsBook.MAX_PRICE, ad.price().length());
        assertEquals("", ad.number(), "un numéro hors format n'est pas gardé");
        assertEquals(0, ad.at());
    }

    @Test
    void aucunTexteDansUnToString() {
        AdsBook book = new AdsBook();
        book.add(ad(1, ANA, 5));
        String all = book + " " + book.page(a -> true, null, 10);
        for (String secret : List.of("Titre", "Texte", "pains", "0612345678", "Ana", ANA.toString())) {
            assertFalse(all.contains(secret), "fuite dans un toString");
        }
    }
}
