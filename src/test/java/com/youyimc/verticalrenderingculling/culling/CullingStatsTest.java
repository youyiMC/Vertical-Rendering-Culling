package com.youyimc.verticalrenderingculling.culling;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CullingStatsTest {
    private static final CullingContext CONTEXT = new CullingContext(0, 64, 0, 8, 0.75);

    @AfterEach
    void tearDown() {
        CullingStats.setEnabled(false);
        CullingStats.clear();
    }

    @Test
    void countsCullsByRuleKind() {
        CullingStats.setEnabled(true);

        CullingStats.recordCull(CullingKind.SPHERE);
        CullingStats.recordCull(CullingKind.BRUTE);
        CullingStats.recordCull(CullingKind.BRUTE);
        CullingStats.recordFogKeep();
        CullingStats.beginFrame();

        CullingStats.Snapshot snapshot = CullingStats.lastFrame();
        assertEquals(3, snapshot.culled());
        assertEquals(1, snapshot.sphere());
        assertEquals(2, snapshot.brute());
        assertEquals(1, snapshot.fogKept());
    }

    @Test
    void beginFrameStartsANewCount() {
        CullingStats.setEnabled(true);
        CullingStats.recordCull(CullingKind.SPHERE);
        CullingStats.beginFrame();

        CullingStats.beginFrame();

        assertEquals(0, CullingStats.lastFrame().culled());
    }

    @Test
    void disabledCountersRecordNothing() {
        CullingStats.setEnabled(false);

        CullingStats.recordCull(CullingKind.SPHERE);
        CullingStats.beginFrame();

        assertEquals(0, CullingStats.lastFrame().culled());
    }

    @Test
    void engineRecordsThroughTheTrace() {
        CullingStats.setEnabled(true);
        CullingEngine engine = new CullingEngine(alwaysCullRules(CullingKind.SPHERE), 0);

        engine.shouldCull(CONTEXT, SectionBounds.forSection(0, 4, 0), CullingTrace.get());
        engine.shouldCull(CONTEXT, SectionBounds.forSection(1, 4, 0), CullingTrace.get());
        CullingStats.beginFrame();

        assertEquals(2, CullingStats.lastFrame().culled());
        assertEquals(2, CullingStats.lastFrame().sphere());
    }

    @Test
    void fogGuardIsCountedAsKeptInsteadOfCulled() {
        CullingStats.setEnabled(true);
        // The guard only protects against Y-band rules; the baseline ellipsoid is exempt.
        CullingEngine engine = new CullingEngine(alwaysCullRules(CullingKind.BRUTE), 32);
        CullingTrace trace = CullingTrace.get();

        boolean culled = engine.shouldCull(CONTEXT, SectionBounds.forSection(6, 4, 0), trace);
        CullingStats.beginFrame();

        assertFalse(culled);
        assertEquals(0, CullingStats.lastFrame().culled());
        assertEquals(1, CullingStats.lastFrame().fogKept());
        assertEquals(CullingEngine.FOG_GUARD_ID, trace.ruleId());
    }

    private static RuleSet alwaysCullRules(CullingKind kind) {
        CullingRule cull = new CullingRule() {
            @Override
            public String id() {
                return "test-sphere";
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
