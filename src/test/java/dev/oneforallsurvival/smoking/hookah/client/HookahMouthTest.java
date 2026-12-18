package dev.oneforallsurvival.smoking.hookah.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class HookahMouthTest {

    @Test
    void theHoseEndsJustInFrontAndBelowTheMouth() {
        Vector3f end = HookahMouth.hoseEnd(0.0F, 0.0F, 1);
        assertEquals(1.7F, end.y(), 0.3F);
        assertEquals(-8.45F, end.z(), 0.3F);
        assertTrue(Math.abs(end.x()) < 6.0F);
    }

    @Test
    void theLeftHandMirrorsTheRightOne() {
        Vector3f right = HookahMouth.hoseEnd(0.2F, 0.0F, 1);
        Vector3f left = HookahMouth.hoseEnd(0.2F, 0.0F, -1);
        assertEquals(-right.x(), left.x(), 1.0e-3F);
        assertEquals(right.y(), left.y(), 1.0e-3F);
        assertEquals(right.z(), left.z(), 1.0e-3F);
    }

    @Test
    void theHoseFollowsTheHead() {
        assertTrue(HookahMouth.hoseEnd(0.5F, 0.0F, 1).y() > HookahMouth.hoseEnd(0.0F, 0.0F, 1).y());
    }
}
