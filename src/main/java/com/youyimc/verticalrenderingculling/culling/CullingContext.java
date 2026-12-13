package com.youyimc.verticalrenderingculling.culling;

/**
 * Immutable per-evaluation camera and video-settings snapshot.
 */
public record CullingContext(
        double cameraX,
        double cameraY,
        double cameraZ,
        int renderDistanceChunks,
        double verticalScale
) {
    public CullingContext {
        if (!Double.isFinite(cameraX) || !Double.isFinite(cameraY) || !Double.isFinite(cameraZ)) {
            throw new IllegalArgumentException("Camera position must be finite");
        }
        if (renderDistanceChunks < 2) {
            renderDistanceChunks = 2;
        }
        if (!Double.isFinite(verticalScale)) {
            verticalScale = 0.75;
        }
        verticalScale = Math.max(0.05, Math.min(2.0, verticalScale));
    }

    public int renderDistanceBlocks() {
        return renderDistanceChunks * SectionBounds.SECTION_SIZE;
    }
}
