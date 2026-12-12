package dev.oneforallsurvival.hospital.xray;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class XrayRulesTest {

    private static final BlockPos STAND = new BlockPos(10, 5, 10);
    private static final double RANGE = 1.5;

    /** Un patient à {@code along} blocs du centre du support, dans le sens du regard (sud : +z), décalé de {@code side}. */
    private static Vec3 southOf(double along, double side, double dy) {
        return new Vec3(10.5 + side, 5 + dy, 10.5 + along);
    }

    @Test
    void devantLeSupportALaPorteeOnEstRadiographie() {
        assertTrue(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, 0, 0), RANGE));
        assertTrue(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(0.6, 0, 0), RANGE));
    }

    @Test
    void auxBornesDeLaPorteeOnEstEncoreDevant() {
        assertTrue(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.5, 0, 0), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.51, 0, 0), RANGE));
        assertTrue(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, 0.75, 0), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, 0.76, 0), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, -0.76, 0), RANGE));
    }

    @Test
    void derriereOuDansLeSupportOnNEstPasRadiographie() {
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(-1.0, 0, 0), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(0.0, 0, 0), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(-0.1, 0, 0), RANGE));
    }

    @Test
    void lesQuatreOrientationsSuiventLeRegardDuSupport() {
        Vec3 nord = new Vec3(10.5, 5, 9.5);
        Vec3 est = new Vec3(11.5, 5, 10.5);
        assertTrue(XrayRules.patientFront(STAND, Direction.NORTH, nord, RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, nord, RANGE));
        assertTrue(XrayRules.patientFront(STAND, Direction.EAST, est, RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.WEST, est, RANGE));
    }

    @Test
    void parDessusOuParDessousOnNEstPasRadiographie() {
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, 0, 1.5), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.SOUTH, southOf(1.0, 0, -1.5), RANGE));
        assertFalse(XrayRules.patientFront(STAND, Direction.UP, southOf(1.0, 0, 0), RANGE));
    }

    @Test
    void leSupportDoitEtreAPorteeDeLaMachine() {
        BlockPos machine = new BlockPos(0, 0, 0);
        assertTrue(XrayRules.standInReach(machine, new BlockPos(6, 0, 0), 6));
        assertFalse(XrayRules.standInReach(machine, new BlockPos(7, 0, 0), 6));
        assertTrue(XrayRules.standInReach(machine, new BlockPos(3, 3, 3), 6));
        assertFalse(XrayRules.standInReach(machine, new BlockPos(4, 4, 4), 6));
    }

    private static Wound fracture(EnumPlayerPart part, int flags) {
        return new Wound(part, WoundKind.FRACTURE, 0, flags, 0);
    }

    @Test
    void leClicheMarqueLesFracturesCacheesComprises() {
        List<Mark> marks = XrayRules.marks(List.of(
                fracture(EnumPlayerPart.LEFT_ARM, FractureRules.HIDDEN),
                fracture(EnumPlayerPart.RIGHT_LEG, 0),
                fracture(EnumPlayerPart.LEFT_FOOT, FractureRules.OPEN)));
        assertEquals(List.of(
                new Mark("left_arm", Kind.FRACTURE, true),
                new Mark("left_foot", Kind.OPEN_FRACTURE, false),
                new Mark("right_leg", Kind.FRACTURE, false)), marks);
    }

    @Test
    void lAttelleEtLePlatreNeChangentPasLaMarque() {
        List<Mark> marks = XrayRules.marks(List.of(
                fracture(EnumPlayerPart.LEFT_ARM, FractureRules.SPLINTED | FractureRules.CAST)));
        assertEquals(List.of(new Mark("left_arm", Kind.FRACTURE, false)), marks);
    }

    @Test
    void seulesLesFracturesSontMarquees() {
        List<Mark> marks = XrayRules.marks(List.of(
                new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0, 0, 0),
                new Wound(EnumPlayerPart.HEAD, WoundKind.INFECTION, 0, 0, 0),
                new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_LIGHT, 0, 0, 0)));
        assertTrue(marks.isEmpty());
        assertTrue(XrayRules.marks(List.of()).isEmpty());
    }

    @Test
    void lOrdreDesMarquesNeDependPasDeCeluiDesBlessures() {
        Wound a = fracture(EnumPlayerPart.RIGHT_FOOT, 0);
        Wound b = fracture(EnumPlayerPart.LEFT_ARM, 0);
        assertEquals(XrayRules.marks(List.of(a, b)), XrayRules.marks(List.of(b, a)));
    }
}
