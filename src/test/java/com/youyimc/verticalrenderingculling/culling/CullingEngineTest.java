package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CullingEngineTest {
    private static final CullingContext CONTEXT = new CullingContext(0, 64, 0, 8, 0.75);

    @Test
    void fogGuardKeepsTheOuterRenderDistanceRing() {
        CullingEngine engine = new CullingEngine(alwaysCullRules(), 32);

        assertTrue(engine.shouldCull(CONTEXT, SectionBounds.forSection(0, 4, 0)));
        assertFalse(engine.shouldCull(CONTEXT, SectionBounds.forSection(6, 4, 0)));
    }

    @Test
    void zeroGuardRestoresNormalCulling() {
        CullingEngine engine = new CullingEngine(alwaysCullRules(), 0);

        assertTrue(engine.shouldCull(CONTEXT, SectionBounds.forSection(6, 4, 0)));
    }

    /**
     * The guard exists so a Y-band rule does not cut a visible hole into the horizon. It must
     * not override the baseline ellipsoid: keeping the outer ring while the ellipsoid shrinks
     * leaves a detached ring of terrain floating over the culled interior.
     */
    @Test
    void fogGuardDoesNotRescueSectionsFromTheSphereRule() {
        CullingEngine engine = new CullingEngine(alwaysCullRules(CullingKind.SPHERE), 32);

        assertTrue(engine.shouldCull(CONTEXT, SectionBounds.forSection(6, 4, 0)));
    }

    @Test
    void fogGuardStillProtectsAgainstVerticalBands() {
        CullingEngine engine = new CullingEngine(alwaysCullRules(CullingKind.BRUTE), 32);

        assertFalse(engine.shouldCull(CONTEXT, SectionBounds.forSection(6, 4, 0)));
    }

    /** Shader guard: the Y-band strategies stop, everything else is untouched. */
    @Test
    void suspendingVerticalBandsStopsThemFromCulling() {
        VerticalBandCullRule band = new VerticalBandCullRule(
                "brute",
                new YTrigger(YTrigger.Comparison.GE, 0),
                -64,
                0,
                100
        );
        CullingEngine engine = new CullingEngine(
                new RuleSet(List.of(band), RuleSet.TieBreaker.KEEP_WINS),
                0
        );
        SectionBounds below = SectionBounds.forSection(0, -2, 0);

        assertTrue(engine.shouldCull(CONTEXT, below));

        engine.setVerticalBandsSuspended(true);
        assertFalse(engine.shouldCull(CONTEXT, below));

        engine.setVerticalBandsSuspended(false);
        assertTrue(engine.shouldCull(CONTEXT, below));
    }

    private static RuleSet alwaysCullRules() {
        return alwaysCullRules(CullingKind.OTHER);
    }

    private static RuleSet alwaysCullRules(CullingKind kind) {
        CullingRule cull = new CullingRule() {
            @Override
            public String id() {
                return "test-cull";
            }

            @Override
            public int priority() {
                return 0;
            }

            @Override
            public CullingKind kind() {
                return kind;
            }

            @Override
            public CullingDecision evaluate(CullingContext context, SectionBounds section) {
                return CullingDecision.CULL;
            }
        };
        return new RuleSet(List.of(cull), RuleSet.TieBreaker.KEEP_WINS);
    }
}
