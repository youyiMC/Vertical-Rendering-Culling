package com.youyimc.verticalrenderingculling.compat.sodium;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the rule that decides which Sodium preload adapter gets installed.
 *
 * <p>This is the rule whose violation crashed world loading: the Stage 3 adapter was gated on
 * "Sodium present" instead of "this generation", so 0.8 got an adapter that referenced
 * {@code ChunkUpdateType}, the class 0.8 removed. The assertion that matters most is the last
 * one: for no combination of inputs may both adapters be active.</p>
 */
class SodiumCompatAdapterTest {
    private static final SodiumCompat.Flavor LEGACY = SodiumCompat.Flavor.LEGACY_06_07;
    private static final SodiumCompat.Flavor MODERN = SodiumCompat.Flavor.MODERN_08;
    private static final SodiumCompat.Flavor NONE = SodiumCompat.Flavor.NONE;

    @Test
    void legacyAdapterNeedsTheLegacyGenerationAndVocabulary() {
        assertTrue(SodiumCompat.useLegacyChunkAdapter(LEGACY, true));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(LEGACY, false));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(MODERN, true));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(NONE, true));
    }

    @Test
    void modernAdapterNeedsTheModernGenerationAndVocabulary() {
        assertTrue(SodiumCompat.useModernChunkAdapter(MODERN, true));
        assertFalse(SodiumCompat.useModernChunkAdapter(MODERN, false));
        assertFalse(SodiumCompat.useModernChunkAdapter(LEGACY, true));
        assertFalse(SodiumCompat.useModernChunkAdapter(NONE, true));
    }

    @Test
    void theTwoAdaptersAreNeverActiveTogether() {
        for (SodiumCompat.Flavor flavor : SodiumCompat.Flavor.values()) {
            for (boolean legacyVocabulary : new boolean[]{true, false}) {
                for (boolean modernVocabulary : new boolean[]{true, false}) {
                    boolean legacy = SodiumCompat.useLegacyChunkAdapter(flavor, legacyVocabulary);
                    boolean modern = SodiumCompat.useModernChunkAdapter(flavor, modernVocabulary);
                    assertFalse(legacy && modern, "both adapters selected for " + flavor);
                }
            }
        }
    }
}
