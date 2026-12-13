package com.youyimc.verticalrenderingculling.preload;

import java.util.Locale;

/**
 * How early the preload window opens relative to {@code preload.leadDistanceBlocks}.
 *
 * <p>The strategy scales the <em>window length</em>, never the final coverage: all three
 * presets converge to the full render distance when the player reaches the boundary. The
 * difference is how far away the warming starts, which trades wasted work against the risk
 * of a long frame at the crossing.</p>
 */
public enum PreloadStrategy {
    /** Window = full lead distance. Start warming as soon as the lead is entered. */
    AGGRESSIVE(1.0),
    /** Window = 60% of the lead distance. Good default for normal play. */
    BALANCED(0.6),
    /** Window = 30% of the lead distance. Least work, latest warming. */
    CONSERVATIVE(0.3);

    private final double windowScale;

    PreloadStrategy(double windowScale) {
        this.windowScale = windowScale;
    }

    public double windowScale() {
        return windowScale;
    }

    /**
     * Effective length of the preload window in blocks. Always at least one block so a
     * huge lead distance with the conservative preset still produces a usable window.
     */
    public int windowBlocks(int leadDistanceBlocks) {
        if (leadDistanceBlocks <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(leadDistanceBlocks * windowScale));
    }

    public static PreloadStrategy parse(String raw) {
        if (raw == null) {
            return BALANCED;
        }
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        for (PreloadStrategy strategy : values()) {
            if (strategy.name().equals(trimmed)) {
                return strategy;
            }
        }
        return BALANCED;
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        for (PreloadStrategy strategy : values()) {
            if (strategy.name().equals(trimmed)) {
                return true;
            }
        }
        return false;
    }
}
