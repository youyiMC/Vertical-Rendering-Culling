package com.youyimc.verticalrenderingculling.preload;

/**
 * Result of one progressive-preload calculation.
 *
 * <p>{@code radiusChunks} is the half-width of the square that should be warmed around the
 * player chunk, so the warmed area is {@code squareSideChunks x squareSideChunks} chunk
 * columns.</p>
 *
 * @param active           whether warming should happen at all this pass
 * @param boundaryY        the Y coordinate of the culling limit being approached
 * @param distanceBlocks   absolute distance to that limit
 * @param progress         0 at the outer edge of the preload window, 1 at the limit
 * @param windowBlocks     effective window length (lead distance scaled by the strategy)
 * @param radiusChunks     half-width of the warmed square, in chunks
 * @param squareSideChunks full side length of the warmed square, in chunks
 * @param sectionBudget    sections that may be queued this pass
 */
public record PreloadPlan(
        boolean active,
        double boundaryY,
        double distanceBlocks,
        double progress,
        int windowBlocks,
        int radiusChunks,
        int squareSideChunks,
        int sectionBudget
) {
    public static PreloadPlan inactive(double boundaryY, double distanceBlocks) {
        return new PreloadPlan(false, boundaryY, distanceBlocks, 0.0, 0, 0, 0, 0);
    }
}
