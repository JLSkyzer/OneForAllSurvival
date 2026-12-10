package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExtractLayoutTest {

    @Test
    void coupeAuxEspacesEtCoupeUnMotTropLong() {
        assertEquals(List.of("Confiscation : 3 ×", "sac 2026-0001"),
                ExtractLayout.wrap("Confiscation : 3 × sac 2026-0001", 19));
        assertEquals(List.of("a".repeat(19), "a".repeat(6)), ExtractLayout.wrap("a".repeat(25), 19));
        assertEquals(List.of("@@@@@@@@@", "@"), ExtractLayout.wrap("@".repeat(10), 19), "un « @ » compte double");
        assertTrue(ExtractLayout.wrap("   ", 19).isEmpty());
    }

    @Test
    void jamaisPlusDeQuatorzeLignesNiUneEntreeCoupee() {
        List<List<ExtractLayout.Piece<String>>> entries = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            entries.add(entree("e" + i, 5));
        }
        ExtractLayout.Pages<String> out = ExtractLayout.paginate(entries, "");
        assertFalse(out.cut());
        assertEquals(5, out.pages().size(), "deux entrées de 5 lignes et une ligne vide par page");
        for (List<ExtractLayout.Piece<String>> page : out.pages()) {
            assertTrue(lignes(page) <= 14, "page de " + lignes(page));
            assertFalse(page.get(0).content().isEmpty(), "pas de ligne vide en tête");
        }
    }

    @Test
    void uneEntreeTropLongueCouleEtLeLivreEstBorneACinquantePages() {
        ExtractLayout.Pages<String> longue = ExtractLayout.paginate(List.of(entree("l", 20)), "");
        assertEquals(2, longue.pages().size());
        assertEquals(14, lignes(longue.pages().get(0)));
        assertEquals(6, lignes(longue.pages().get(1)));

        ExtractLayout.Pages<String> plein = ExtractLayout.paginate(Collections.nCopies(200, entree("x", 5)), "");
        assertTrue(plein.cut());
        assertEquals(50, plein.pages().size());
    }

    private static List<ExtractLayout.Piece<String>> entree(String nom, int n) {
        return Collections.nCopies(n, new ExtractLayout.Piece<>(nom, 1));
    }

    private static int lignes(List<ExtractLayout.Piece<String>> page) {
        return page.stream().mapToInt(ExtractLayout.Piece::lines).sum();
    }
}
