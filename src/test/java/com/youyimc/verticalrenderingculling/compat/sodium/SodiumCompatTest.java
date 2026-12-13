package com.youyimc.verticalrenderingculling.compat.sodium;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Band 1.21.6-1.21.10 pins Sodium 0.7: the old options screen is still there, the queue already
 * moved to {@code TaskQueueType}.
 */
class SodiumCompatTest {
    @Test
    void detectsTheLegacyGuiGeneration() {
        assertEquals(SodiumCompat.Flavor.LEGACY_06_07, SodiumCompat.detect());
        assertTrue(SodiumCompat.isLegacy());
    }

    @Test
    void usesTheModernQueueVocabularyDespiteTheLegacyGui() {
        assertTrue(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/client/gui/SodiumGameOptionPages"));
        assertTrue(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/client/render/chunk/TaskQueueType"));
        assertFalse(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/client/render/chunk/ChunkUpdateType"));
        assertFalse(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/api/config/ConfigEntryPoint"));
    }
}