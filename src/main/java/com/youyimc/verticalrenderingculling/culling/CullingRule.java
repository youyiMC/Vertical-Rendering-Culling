package com.youyimc.verticalrenderingculling.culling;

/**
 * One independently configurable culling policy.
 *
 * <p>Rules only ever judge ordinary Minecraft sections. There used to be a
 * {@code CullingTarget} dimension so the same rules could also be evaluated against Distant
 * Horizons LOD columns, but that path never had an injection point: DH is driven through
 * {@code DhLodTakeover} (its overdraw prevention), not through this engine. Keeping the target
 * around made the DH config options look functional while doing nothing, so the dimension was
 * removed. See {@code docs/DH-ANALYSIS.md} §10.</p>
 */
public interface CullingRule {
    String id();

    int priority();

    CullingDecision evaluate(CullingContext context, SectionBounds section);

    /**
     * Coarse grouping used by the per-frame debug counters. Rules that do not override this
     * are counted as {@link CullingKind#OTHER}.
     */
    default CullingKind kind() {
        return CullingKind.OTHER;
    }
}
