package com.youyimc.verticalrenderingculling.culling;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class CullingContextCacheTest {
    private static final CullingEngine ENGINE = CullingEngine.disabled();

    @Test
    void reusesTheContextForOneTraversal() {
        CullingContext first = CullingContextCache.get(ENGINE, 1.5, 64.0, 2.5, 128.0f, 0.75);
        CullingContext second = CullingContextCache.get(ENGINE, 1.5, 64.0, 2.5, 128.0f, 0.75);

        assertSame(first, second);
        assertEquals(8, first.renderDistanceChunks());
    }

    @Test
    void rebuildsWhenTheCameraMoves() {
        CullingContext first = CullingContextCache.get(ENGINE, 0.0, 64.0, 0.0, 128.0f, 0.75);
        CullingContext second = CullingContextCache.get(ENGINE, 0.0, 65.0, 0.0, 128.0f, 0.75);

        assertNotSame(first, second);
        assertEquals(65.0, second.cameraY());
    }

    @Test
    void rebuildsWhenTheRenderDistanceChanges() {
        CullingContext first = CullingContextCache.get(ENGINE, 0.0, 64.0, 0.0, 128.0f, 0.75);
        CullingContext second = CullingContextCache.get(ENGINE, 0.0, 64.0, 0.0, 192.0f, 0.75);

        assertNotSame(first, second);
        assertEquals(12, second.renderDistanceChunks());
    }

    @Test
    void rebuildsWhenTheRuleEngineIsReplaced() {
        CullingEngine replacement = CullingEngine.disabled();
        CullingContext first = CullingContextCache.get(ENGINE, 0.0, 64.0, 0.0, 128.0f, 0.75);
        CullingContext second = CullingContextCache.get(replacement, 0.0, 64.0, 0.0, 128.0f, 0.75);

        assertNotSame(first, second);
    }

    @Test
    void keepsTheVanillaFloorOfTwoChunks() {
        CullingContext tiny = CullingContextCache.get(ENGINE, 0.0, 64.0, 0.0, 0.0f, 0.75);

        assertEquals(2, tiny.renderDistanceChunks());
    }
}
