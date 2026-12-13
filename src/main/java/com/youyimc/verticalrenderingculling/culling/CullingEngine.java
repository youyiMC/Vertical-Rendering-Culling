package com.youyimc.verticalrenderingculling.culling;

/**
 * Thin facade used by the client integration. Keeping this separate from {@link RuleSet}
 * gives the Sodium hook one stable entry point while the rule engine evolves.
 */
public final class CullingEngine {
    /** Reported through {@link CullingTrace} when the fog guard, not a rule, kept a section. */
    public static final String FOG_GUARD_ID = "fog-guard";

    private final RuleSet rules;
    private final int fogGuardBlocks;

    /**
     * While true every {@link com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule}
     * is ignored and the baseline sphere keeps working.
     *
     * <p>Driven by {@code Config} from the shader guard: an active shader pack gets LODs filling
     * the G-buffer holes but usually no LODs in the shadow map, so vertical strategies are paused
     * instead of leaving the player with terrain that casts no shadow.</p>
     */
    private volatile boolean verticalBandsSuspended;

    public CullingEngine(RuleSet rules) {
        this(rules, 0);
    }

    public CullingEngine(RuleSet rules, int fogGuardBlocks) {
        this.rules = rules;
        this.fogGuardBlocks = Math.max(0, fogGuardBlocks);
    }

    public static CullingEngine disabled() {
        return new CullingEngine(RuleSet.empty());
    }

    public RuleSet rules() {
        return rules;
    }

    public int fogGuardBlocks() {
        return fogGuardBlocks;
    }

    public boolean verticalBandsSuspended() {
        return verticalBandsSuspended;
    }

    public void setVerticalBandsSuspended(boolean suspended) {
        this.verticalBandsSuspended = suspended;
    }

    public CullingDecision evaluate(CullingContext context, SectionBounds section) {
        return rules.evaluate(context, section, null, verticalBandsSuspended);
    }

    public CullingDecision evaluate(CullingContext context, SectionBounds section, CullingTrace trace) {
        return rules.evaluate(context, section, trace, verticalBandsSuspended);
    }

    public boolean shouldCull(CullingContext context, SectionBounds section) {
        return shouldCull(context, section, null);
    }

    /**
     * Also feeds the per-frame debug counters. Passing {@code null} keeps the call free of
     * tracing work; the counters themselves are no-ops while {@code debug.showStats} is off.
     */
    public boolean shouldCull(CullingContext context, SectionBounds section, CullingTrace trace) {
        boolean guardBand = isInsideFogGuardBand(context, section);
        // The guard band is a thin ring, so reading the winning rule there is cheap; elsewhere
        // the trace is only materialised when the caller asked for stats.
        CullingTrace effectiveTrace = trace != null ? trace : (guardBand ? CullingTrace.get() : null);

        CullingDecision decision = rules.evaluate(context, section, effectiveTrace, verticalBandsSuspended);
        if (decision == CullingDecision.CULL) {
            if (guardBand && effectiveTrace != null && effectiveTrace.kind() != CullingKind.SPHERE) {
                effectiveTrace.setKeep(FOG_GUARD_ID);
                CullingStats.recordFogKeep();
                return false;
            }
            CullingStats.recordCull(effectiveTrace == null ? CullingKind.OTHER : effectiveTrace.kind());
            return true;
        }
        return false;
    }

    /**
     * The outer ring of the vanilla render distance is where distance fog blends the
     * terrain into the sky. Culling that ring removes the geometry the fog is drawn on,
     * which reads as "the fog disappeared". Keep the ring regardless of the rule.
     */
    private boolean isInsideFogGuardBand(CullingContext context, SectionBounds section) {
        if (fogGuardBlocks <= 0) {
            return false;
        }
        double innerRadius = Math.max(0.0, context.renderDistanceBlocks() - fogGuardBlocks);
        double dx = section.nearestX(context.cameraX()) - context.cameraX();
        double dz = section.nearestZ(context.cameraZ()) - context.cameraZ();
        return dx * dx + dz * dz >= innerRadius * innerRadius;
    }
}
