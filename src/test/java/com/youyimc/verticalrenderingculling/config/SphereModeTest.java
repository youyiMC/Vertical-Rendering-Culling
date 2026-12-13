package com.youyimc.verticalrenderingculling.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SphereModeTest {
    @Test
    void parsesTheThreeCycleStates() {
        assertEquals(SphereMode.OFF, SphereMode.parse("off"));
        assertEquals(SphereMode.NEAREST_POINT, SphereMode.parse("NEAREST_POINT"));
        assertEquals(SphereMode.CENTER, SphereMode.parse("center"));
    }

    @Test
    void fallsBackToNearestPointForUnknownValues() {
        assertEquals(SphereMode.NEAREST_POINT, SphereMode.parse("nonsense"));
        assertFalse(SphereMode.isValid("nonsense"));
        assertTrue(SphereMode.isValid("section_center"));
    }
}
