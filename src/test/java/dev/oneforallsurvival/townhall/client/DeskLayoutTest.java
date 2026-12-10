package dev.oneforallsurvival.townhall.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.economy.CoinAccountMenu;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeskLayoutTest {

    /** La barre des cinq onglets prévus et les boîtes d'un onglet. */
    private static List<DeskLayout.Box> all(DeskTab tab, int tabs) {
        List<DeskLayout.Box> out = new ArrayList<>();
        for (int i = 0; i < tabs; i++) {
            out.add(DeskLayout.tab(i, tabs));
        }
        out.addAll(DeskLayout.boxes(tab));
        return out;
    }

    @Test
    void aucuneBoiteNEnRecouvreUneAutre() {
        for (DeskTab tab : DeskTab.values()) {
            for (int tabs : new int[] {3, 5}) {
                List<DeskLayout.Box> boxes = all(tab, tabs);
                for (int i = 0; i < boxes.size(); i++) {
                    for (int j = i + 1; j < boxes.size(); j++) {
                        assertFalse(boxes.get(i).overlaps(boxes.get(j)),
                                tab + " : " + boxes.get(i) + " et " + boxes.get(j));
                    }
                }
            }
        }
    }

    @Test
    void lesCasesDeLInventaireSontDansLeurBoite() {
        DeskLayout.Box box = DeskLayout.box(DeskTab.TREASURY, "inventory");
        for (int y : new int[] {CoinAccountMenu.INVENTORY_Y, CoinAccountMenu.HOTBAR_Y}) {
            for (int col : new int[] {0, 8}) {
                int x = CoinAccountMenu.INVENTORY_X + col * 18;
                assertTrue(box.contains(x - 1, y - 1) && box.contains(x + 16, y + 16), box + " : " + x + ", " + y);
            }
        }
        assertEquals(CoinAccountMenu.INVENTORY_X - 1, box.x());
    }

    @Test
    void lesOngletsRestentLisibles() {
        assertTrue(DeskLayout.tab(0, 5).w() >= 56, "cinq onglets : " + DeskLayout.tab(0, 5).w());
    }
}
