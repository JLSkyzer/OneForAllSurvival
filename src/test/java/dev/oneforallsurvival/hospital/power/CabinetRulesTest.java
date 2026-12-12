package dev.oneforallsurvival.hospital.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.power.CabinetRules.Candidate;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Les règles chiffrées du coffret électrique médical : charge, rayon, propriétaire unique d'une station. */
class CabinetRulesTest {

    private static final BlockPos CENTRE = new BlockPos(100, 64, -40);

    // --- charge ---

    @Test
    void laChargeEstLaVeillePlusLaSommeDesChargesDeclarees() {
        assertEquals(2 + 25 + 10, CabinetRules.load(2, List.of(25, 10)));
        assertEquals(2, CabinetRules.load(2, List.of()));
    }

    @Test
    void laChargeNeDescendJamaisSousZero() {
        assertEquals(0, CabinetRules.load(-5, List.of()));
        assertEquals(10, CabinetRules.load(-5, List.of(10)));
        // Une charge négative ne rend rien : elle est ignorée, elle ne retranche pas la veille.
        assertEquals(2, CabinetRules.load(2, List.of(-40)));
        assertEquals(12, CabinetRules.load(2, List.of(-40, 10)));
    }

    @Test
    void laSommeEstBorneeSansDebordement() {
        int charge = CabinetRules.load(Integer.MAX_VALUE, List.of(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertTrue(charge >= 0, "pas de débordement : " + charge);
        assertEquals(CabinetRules.MAX_LOAD, charge);
    }

    // --- rayon ---

    @Test
    void leRayonInclutSesBornes() {
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE, 8.0));
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE.east(8), 8.0), "8,0 est dedans");
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE.north(8), 8.0));
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE.above(8), 8.0));
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE.east(9), 8.0), "9 est dehors");
        // Le rayon est une distance euclidienne : la diagonale (6, 6, 0) fait 8,49.
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE.offset(6, 6, 0), 8.0));
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE.offset(4, 4, 4), 8.0));
    }

    @Test
    void leRayonFranchitUnPeuMoinsQueSaBorne() {
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE.east(8), 7.99), "8,0 contre un rayon de 7,99");
        assertTrue(CabinetRules.inRange(CENTRE, CENTRE.east(8), 8.01));
    }

    @Test
    void unRayonNanOuNegatifNeCouvreRien() {
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE, Double.NaN));
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE, -1.0));
        assertFalse(CabinetRules.inRange(CENTRE, CENTRE.east(1), Double.NEGATIVE_INFINITY));
    }

    // --- propriétaire ---

    @Test
    void lePlusProcheEstLePropriétaire() {
        BlockPos station = new BlockPos(0, 64, 0);
        Candidate loin = new Candidate(new BlockPos(7, 64, 0), 8.0);
        Candidate pres = new Candidate(new BlockPos(3, 64, 0), 8.0);
        assertEquals(Optional.of(pres), CabinetRules.pickOwner(List.of(loin, pres), station));
        assertEquals(Optional.of(pres), CabinetRules.pickOwner(List.of(pres, loin), station));
    }

    @Test
    void uneEgaliteSeRegleParLaPositionLaPlusPetite() {
        BlockPos station = new BlockPos(0, 64, 0);
        Candidate est = new Candidate(new BlockPos(4, 64, 0), 8.0);
        Candidate ouest = new Candidate(new BlockPos(-4, 64, 0), 8.0);
        assertEquals(Optional.of(ouest), CabinetRules.pickOwner(List.of(est, ouest), station));
        assertEquals(Optional.of(ouest), CabinetRules.pickOwner(List.of(ouest, est), station));
    }

    @Test
    void uneEgaliteSurXSeRegleParYPuisZ() {
        BlockPos station = new BlockPos(0, 64, 0);
        Candidate haut = new Candidate(new BlockPos(3, 64, 4), 8.0);
        Candidate bas = new Candidate(new BlockPos(3, 64, -4), 8.0);
        assertEquals(Optional.of(bas), CabinetRules.pickOwner(List.of(haut, bas), station));
        Candidate dessus = new Candidate(new BlockPos(3, 68, 0), 8.0);
        Candidate dessous = new Candidate(new BlockPos(3, 60, 0), 8.0);
        assertEquals(Optional.of(dessous), CabinetRules.pickOwner(List.of(dessus, dessous), station));
    }

    @Test
    void unCoffretHorsDePortéeNePossedePas() {
        BlockPos station = new BlockPos(0, 64, 0);
        Candidate hors = new Candidate(new BlockPos(9, 64, 0), 8.0);
        Candidate dedans = new Candidate(new BlockPos(8, 64, 0), 8.0);
        assertEquals(Optional.empty(), CabinetRules.pickOwner(List.of(hors), station));
        assertEquals(Optional.of(dedans), CabinetRules.pickOwner(List.of(hors, dedans), station));
        assertEquals(Optional.empty(), CabinetRules.pickOwner(List.of(), station));
    }

    @Test
    void chaqueCoffretPorteSonPropreRayon() {
        BlockPos station = new BlockPos(0, 64, 0);
        Candidate petit = new Candidate(new BlockPos(2, 64, 0), 1.0);
        Candidate grand = new Candidate(new BlockPos(6, 64, 0), 8.0);
        assertEquals(Optional.of(grand), CabinetRules.pickOwner(List.of(petit, grand), station));
    }
}
