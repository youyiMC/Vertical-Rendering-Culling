package com.youyimc.verticalrenderingculling.preload;

/**
 * Everything one preload pass needs from the client, bundled so the session stays free of
 * Minecraft types.
 *
 * @param cameraY              camera Y in blocks (not the feet position; the eye is what
 *                             Sodium culls against)
 * @param centerChunkX         X of the chunk column under the camera
 * @param centerChunkZ         Z of the chunk column under the camera
 * @param renderDistanceChunks current render distance in chunks
 * @param minSection           lowest section Y of the dimension
 * @param maxSectionExclusive  one past the highest section Y of the dimension
 * @param leadDistanceBlocks   configured preload lead distance
 * @param strategy             configured strategy (scales the window)
 * @param maxSectionsPerPass   configured per-pass section budget
 */
public record PreloadRequest(
        double cameraY,
        int centerChunkX,
        int centerChunkZ,
        int renderDistanceChunks,
        int minSection,
        int maxSectionExclusive,
        int leadDistanceBlocks,
        PreloadStrategy strategy,
        int maxSectionsPerPass
) {
}
