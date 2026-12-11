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
    void lesBoutonsDesLignesTiennentDansLeurListeSansSeToucher() {
        List<DeskLayout.Box> taxes = new ArrayList<>();
        for (int row = 0; row < DeskLayout.ROWS; row++) {
            taxes.add(DeskLayout.changeButton(row));
        }
        within(DeskLayout.box(DeskTab.TAXES, "list"), taxes);
        List<DeskLayout.Box> networks = new ArrayList<>();
        for (int row = 0; row < DeskLayout.NETWORK_ROWS; row++) {
            within(DeskLayout.box(DeskTab.NETWORKS, "list"), List.of(DeskLayout.network(row)));
            for (int i = 0; i < 4; i++) {
                networks.add(DeskLayout.networkButton(row, i));
                within(DeskLayout.network(row), List.of(DeskLayout.networkButton(row, i)));
            }
        }
        within(DeskLayout.box(DeskTab.NETWORKS, "list"), networks);
        assertEquals(dev.oneforallsurvival.townhall.desk.TownDeskView.NETWORKS_PER_PAGE, DeskLayout.NETWORK_ROWS);
    }

    private static void within(DeskLayout.Box outer, List<DeskLayout.Box> boxes) {
        for (int i = 0; i < boxes.size(); i++) {
            DeskLayout.Box b = boxes.get(i);
            assertTrue(b.x() >= outer.x() && b.y() >= outer.y() && b.x() + b.w() <= outer.x() + outer.w()
                    && b.y() + b.h() <= outer.y() + outer.h(), b + " sort de " + outer);
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(b.overlaps(boxes.get(j)), b + " et " + boxes.get(j));
            }
        }
    }

    @Test
    void lesDeuxBoutonsDePlafondOntLeurPlace() {
        DeskLayout.Box power = DeskLayout.box(DeskTab.NETWORKS, "cap.power");
        DeskLayout.Box phone = DeskLayout.box(DeskTab.NETWORKS, "cap.phone");
        assertFalse(power.overlaps(phone), power + " et " + phone);
        for (DeskLayout.Box button : List.of(power, phone)) {
            assertTrue(button.w() >= 120 && button.h() >= 12, "trop petit : " + button);
            for (String id : new String[] {"note", "status", "list", "prev", "page", "next"}) {
                assertFalse(button.overlaps(DeskLayout.box(DeskTab.NETWORKS, id)), button + " recouvre " + id);
            }
        }
        // Les boutons d'une ligne ne descendent pas sur ses deux textes (nom puis termes).
        assertTrue(DeskLayout.networkButton(0, 0).y() >= DeskLayout.network(0).y() + 21, "boutons trop hauts");
    }

    @Test
    void lesOngletsRestentLisibles() {
        assertTrue(DeskLayout.tab(0, 5).w() >= 56, "cinq onglets : " + DeskLayout.tab(0, 5).w());
    }
}
