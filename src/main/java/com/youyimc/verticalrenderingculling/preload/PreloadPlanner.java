package com.youyimc.verticalrenderingculling.preload;

/**
 * Pure math for "warm the sections before the player crosses a culling boundary".
 *
 * <p>The player is at distance {@code d} from the limit and the window has length
 * {@code w} (the configured lead distance scaled by the strategy). Then</p>
 *
 * <pre>
 * P = clamp(1 - d / w, 0, 1)
 * R = floor(renderDistanceChunks * P)
 * L = 2R + 1
 * </pre>
 *
 * <p>So the warmed area grows from nothing at the outer edge of the window to the whole
 * render distance exactly at the limit, and the strategy only decides how early the window
 * opens. Everything here is independent of Sodium so it can be tested without the game.</p>
 */
public final class PreloadPlanner {
    private PreloadPlanner() {
    }

    public static PreloadPlan plan(
            double currentY,
            double boundaryY,
            int renderDistanceChunks,
            int leadDistanceBlocks,
            PreloadStrategy strategy,
            int maxSectionsPerPass
    ) {
        double distance = Math.abs(currentY - boundaryY);
        int window = strategy.windowBlocks(leadDistanceBlocks);
        if (window <= 0 || !Double.isFinite(distance) || distance > window) {
            return PreloadPlan.inactive(boundaryY, distance);
        }

        double progress = clamp01(1.0 - distance / window);
        int renderDistance = Math.max(1, renderDistanceChunks);
        int radius = (int) Math.floor(renderDistance * progress);
        radius = Math.max(0, Math.min(renderDistance, radius));
        if (radius <= 0) {
            return PreloadPlan.inactive(boundaryY, distance);
        }

        // Ramp the budget with progress too: early on we only trickle a few sections, and
        // near the limit the full per-pass budget is available.
        int perPass = Math.max(1, maxSectionsPerPass);
        int budget = Math.max(1, (int) Math.ceil(perPass * progress));

        return new PreloadPlan(
                true,
                boundaryY,
                distance,
                progress,
                window,
                radius,
                radius * 2 + 1,
                budget
        );
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
