package com.youyimc.verticalrenderingculling.compat.sodium;

import com.youyimc.verticalrenderingculling.config.SphereMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The legacy (0.6/0.7) options are built with real Sodium classes, so constructing them here
 * catches a signature drift before the game does.
 */
class SodiumOptionsIntegrationTest {
    @Test
    void buildsTheThreeStateCycleOption() {
        var option = SodiumOptionsIntegration.createSphereModeOption();

        assertNotNull(option);
        assertNotNull(option.getControl());
        assertEquals(SphereMode.NEAREST_POINT, option.getValue());
    }

    @Test
    void buildsTheBruteForceToggle() {
        var option = SodiumOptionsIntegration.createBruteForceOption();

        assertNotNull(option);
        assertNotNull(option.getControl());
        // The name is a translatable component; resolving it would need Minecraft's language
        // manager, which does not exist in a headless test.
        assertNotNull(option.getName());
    }

    @Test
    void buildsTheStrategyManagerButton() {
        var option = SodiumOptionsIntegration.createOpenStrategiesOption();

        assertNotNull(option);
        assertNotNull(option.getControl());
        assertTrue(option.getControl() instanceof OpenStrategyScreenControl);
        // The dummy value must match its storage, otherwise Sodium marks the row as modified.
        assertEquals(Boolean.FALSE, option.getValue());
        assertFalse(option.hasChanged());
    }

    @Test
    void theManagerRowReservesRoomForThePaintedButton() {
        var option = SodiumOptionsIntegration.createOpenStrategiesOption();

        // Creating the element itself needs Minecraft.getInstance().font, so only the layout
        // contract is asserted here.
        assertEquals(OpenStrategyScreenControl.BUTTON_MAX_WIDTH, option.getControl().getMaxWidth());
    }
}
