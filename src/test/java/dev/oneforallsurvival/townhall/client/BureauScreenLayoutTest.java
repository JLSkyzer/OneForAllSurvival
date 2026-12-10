package dev.oneforallsurvival.townhall.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.townhall.desk.DeskTab;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BureauScreenLayoutTest {

    /** Les tailles d'interface à tenir : la plus petite (320 x 240), 427 x 240, et des plus grandes. */
    private static final int[][] SCREENS = {{320, 240}, {427, 240}, {480, 270}, {640, 360}};

    @Test
    void rienNeSortDeLEcran() {
        for (int[] screen : SCREENS) {
            int left = (screen[0] - DeskLayout.W) / 2;
            int top = (screen[1] - DeskLayout.H) / 2;
            for (DeskTab tab : DeskTab.values()) {
                List<DeskLayout.Box> boxes = new ArrayList<>(DeskLayout.boxes(tab));
                for (int i = 0; i < DeskTab.values().length; i++) {
                    boxes.add(DeskLayout.tab(i, DeskTab.values().length));
                }
                for (DeskLayout.Box box : boxes) {
                    assertTrue(box.x() >= 0 && box.y() >= 0 && box.x() + box.w() <= DeskLayout.W
                            && box.y() + box.h() <= DeskLayout.H, tab + " sort du cadre : " + box);
                    DeskLayout.Box at = box.at(left, top);
                    assertTrue(at.x() >= 0 && at.y() >= 0 && at.x() + at.w() <= screen[0]
                            && at.y() + at.h() <= screen[1], tab + " sort de " + screen[0] + " x " + screen[1]
                                    + " : " + at);
                }
            }
        }
    }
}
