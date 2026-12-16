package dev.oneforallsurvival.casino.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class FrenchTextTest {

    @Test
    void remplitLesMarquesCommeLeJeu() {
        assertEquals("a b", FrenchText.format("%s %s", "a", "b"));
        assertEquals("b a", FrenchText.format("%2$s %1$s", "a", "b"));
        assertEquals("100 %", FrenchText.format("100 %%"));
        assertEquals("x %2$s", FrenchText.format("%1$s %2$s", "x"), "un argument manquant reste visible");
        assertEquals("50 % sûr", FrenchText.format("50 % sûr"));
    }

    @Test
    void rendLesArgumentsImbriques() {
        Map<String, String> table = Map.of("a", "Casino %1$s : %2$s", "b", "reste %s cuivres");
        Component texte = Component.translatable("a", "Le Port", Component.translatable("b", 120));
        assertEquals("Casino Le Port : reste 120 cuivres", FrenchText.render(texte, table::get));
        Component avecSuite = Component.literal("[").append(Component.translatable("b", 3)).append("]");
        assertEquals("[reste 3 cuivres]", FrenchText.render(avecSuite, table::get));
    }

    @Test
    void lesQuatreAlertesSeLisentEnFrancaisAvecFrFrJson() {
        Map<String, String> fr = FrenchText.table();
        String p = "message.oneforallsurvival.casino.alert.";
        for (String cle : new String[] {"refused", "above", "reminder", "recovered"}) {
            assertNotNull(fr.get(p + cle), cle);
        }
        String refus = FrenchText.render(Component.translatable(p + "refused", "Casino du Port", 40L, "Léo",
                Component.literal("120 cuivres"), Component.literal("280 cuivres"), Component.literal("1 900 cuivres")));
        assertTrue(refus.contains("Casino du Port"), refus);
        assertTrue(refus.contains("40 jetons"), refus);
        assertTrue(refus.contains("Léo"), refus);
        assertTrue(refus.contains("120 cuivres"), refus);
        assertTrue(refus.contains("280 cuivres") && refus.contains("1 900 cuivres"), refus);
        assertFalse(refus.contains("%"), refus);
        assertFalse(refus.contains("message.oneforallsurvival"), refus);
        String retablie = FrenchText.render(Component.translatable(p + "recovered", "Casino du Port",
                Component.literal("900 cuivres"), Component.literal("300 cuivres")));
        assertTrue(retablie.contains("trésorerie rétablie"), retablie);
    }

    @Test
    void uneCleInconnueNePlantePas() {
        String texte = FrenchText.render(Component.translatable("cle.qui.nexiste.pas.chez.nous", "x"));
        assertNotNull(texte);
        assertFalse(texte.isEmpty());
    }
}
