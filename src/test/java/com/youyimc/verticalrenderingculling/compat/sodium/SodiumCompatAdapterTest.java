package com.youyimc.verticalrenderingculling.compat.sodium;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins which Sodium preload adapter gets installed.
 *
 * <p>Selection is driven by the queue vocabulary that is actually on the classpath, not by the
 * options-screen generation. Sodium 0.7 keeps the old options screen but already uses
 * {@code TaskQueueType}, so gating on the GUI generation left 0.7 with neither adapter and
 * preloading silently did nothing. The two adapters must also never be active together: they
 * reference the same class names with incompatible members.</p>
 */
class SodiumCompatAdapterTest {
    @Test
    void aLegacyVocabularySelectsTheLegacyAdapter() {
        assertTrue(SodiumCompat.useLegacyChunkAdapter(true, false));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(false, true));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(true, true));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(false, false));
    }

    @Test
    void aModernVocabularySelectsTheModernAdapter() {
        assertTrue(SodiumCompat.useModernChunkAdapter(false, true));
        assertFalse(SodiumCompat.useModernChunkAdapter(true, false));
        assertFalse(SodiumCompat.useModernChunkAdapter(true, true));
        assertFalse(SodiumCompat.useModernChunkAdapter(false, false));
    }

    @Test
    void theTwoAdaptersAreNeverActiveTogether() {
        for (boolean legacy : new boolean[]{true, false}) {
            for (boolean modern : new boolean[]{true, false}) {
                assertFalse(
                        SodiumCompat.useLegacyChunkAdapter(legacy, modern)
                                && SodiumCompat.useModernChunkAdapter(legacy, modern),
                        "both adapters selected for legacy=" + legacy + " modern=" + modern
                );
            }
        }
    }

    @Test
    void sodium07KeepsTheLegacyGuiButUsesTheModernQueue() {
        // The combination that motivated the vocabulary check.
        assertTrue(SodiumCompat.useModernChunkAdapter(false, true));
        assertFalse(SodiumCompat.useLegacyChunkAdapter(false, true));
    }
}