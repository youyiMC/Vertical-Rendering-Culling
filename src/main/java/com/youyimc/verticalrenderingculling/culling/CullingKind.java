package com.youyimc.verticalrenderingculling.culling;

/**
 * Coarse grouping of a rule, used by the debug counters.
 *
 * <p>The counters need to answer "how many sections did the sphere cull this frame versus
 * the brute-force rules". Matching on rule ids as strings would couple {@code CullingStats}
 * to the concrete rule classes, so every rule declares its kind instead.</p>
 */
public enum CullingKind {
    /** The baseline BRD-style ellipsoid. */
    SPHERE,
    /** A user-defined Y-band rule. */
    BRUTE,
    /** A rule that keeps rather than culls (for example the DH horizontal ring). */
    PROTECT,
    /** Anything else, such as a rule supplied by a future integration. */
    OTHER
}
