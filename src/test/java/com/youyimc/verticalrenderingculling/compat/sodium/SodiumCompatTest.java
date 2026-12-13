package com.youyimc.verticalrenderingculling.compat.sodium;

import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SodiumCompatTest {
    @Test
    void detectsTheModernApiWhenTheConfigApiIsPresent() {
        assertEquals(SodiumCompat.Flavor.MODERN_08, SodiumCompat.detect());
        assertTrue(SodiumCompat.isModern());
    }

    @Test
    void modernEntryPointImplementsTheApiAndCarriesTheForgeMarker() {
        assertTrue(ConfigEntryPoint.class.isAssignableFrom(Sodium08ConfigEntryPoint.class));
        assertNotNull(Sodium08ConfigEntryPoint.class.getAnnotation(ConfigEntryPointForge.class));
    }
}
