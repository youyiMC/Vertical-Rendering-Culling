package com.youyimc.verticalrenderingculling.compat.sodium;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Band 1.21.2-1.21.5 pins the Sodium 0.6 line: there is no 0.8 build for these Minecraft
 * versions, so the compile classpath carries the legacy GUI and the enum task vocabulary.
 */
class SodiumCompatTest {
    @Test
    void detectsTheLegacyGenerationWhenTheOlderGuiIsPresent() {
        assertEquals(SodiumCompat.Flavor.LEGACY_06_07, SodiumCompat.detect());
        assertTrue(SodiumCompat.isLegacy());
    }

    @Test
    void theModernQueueVocabularyIsAbsentInThisBand() {
        assertFalse(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/client/render/chunk/TaskQueueType"));
        assertTrue(SodiumCompat.hasClass("net/caffeinemc/mods/sodium/client/render/chunk/ChunkUpdateType"));
    }
}