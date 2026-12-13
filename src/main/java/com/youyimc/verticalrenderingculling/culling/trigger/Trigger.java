package com.youyimc.verticalrenderingculling.culling.trigger;

/**
 * A condition evaluated against the player's current Y coordinate.
 */
public interface Trigger {
    boolean isActive(double playerY);

    String describe();

    /**
     * The Y coordinate at which this trigger flips state, or {@link Double#NaN} when the
     * trigger has no single boundary (or none at all).
     *
     * <p>The progressive preload uses this to compute how far the player still is from the
     * crossing, so a trigger that cannot answer simply does not participate in preloading.</p>
     */
    default double boundaryY() {
        return Double.NaN;
    }
}
