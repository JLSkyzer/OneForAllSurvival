package dev.oneforallsurvival.townhall.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** L'en-tête des plafonds de l'onglet Réseaux dit « demain » quand la valeur affichée n'est pas celle du jour. */
class TownDeskCapsHeaderTest {

    private static final String JOUR = "gui.oneforallsurvival.desk.networks.caps";
    private static final String DEMAIN = "gui.oneforallsurvival.desk.networks.caps_next";

    private static TownDeskView.Networks vue(long courantDemain, long forfaitDemain) {
        return new TownDeskView.Networks(0, 100_000L, courantDemain < 0 ? 20 : courantDemain, 50,
                forfaitDemain < 0 ? 20 : forfaitDemain,
                List.of(new TownDeskView.Setting(DeskAction.POWER_CAP, "", "100000", 20, courantDemain, 1000),
                        new TownDeskView.Setting(DeskAction.PHONE_CAP, "", "", 20, forfaitDemain, 1000)),
                List.of());
    }

    @Test
    void sansChangementAnnonceCeSontLesPlafondsDuJour() {
        assertEquals(JOUR, vue(-1, -1).capsKey());
    }

    @Test
    void unPlafondAnnonceDitQueLesValeursSontCellesDeDemain() {
        assertEquals(DEMAIN, vue(3, -1).capsKey(), "plafond du courant annoncé");
        assertEquals(DEMAIN, vue(-1, 5).capsKey(), "plafond du forfait annoncé");
    }
}
