package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuleSetTest {
    private static final CullingContext CONTEXT = new CullingContext(0, 32, 0, 8, 0.75);

    @Test
    void higherPriorityCullBeatsLowerPriorityKeep() {
        CullingRule keep = new FixedRule("keep", 10, CullingDecision.KEEP);
        CullingRule cull = new FixedRule("cull", 20, CullingDecision.CULL);

        RuleSet set = new RuleSet(List.of(keep, cull), RuleSet.TieBreaker.KEEP_WINS);
        assertEquals(CullingDecision.CULL, set.evaluate(CONTEXT, section()));
    }

    @Test
    void tieBreakerCanProtectAgainstACull() {
        CullingRule keep = new FixedRule("keep", 10, CullingDecision.KEEP);
        CullingRule cull = new FixedRule("cull", 10, CullingDecision.CULL);

        RuleSet keepWins = new RuleSet(List.of(keep, cull), RuleSet.TieBreaker.KEEP_WINS);
        RuleSet cullWins = new RuleSet(List.of(keep, cull), RuleSet.TieBreaker.CULL_WINS);

        assertEquals(CullingDecision.KEEP, keepWins.evaluate(CONTEXT, section()));
        assertEquals(CullingDecision.CULL, cullWins.evaluate(CONTEXT, section()));
    }

    @Test
    void keepBandWinsOverACullBandWhenItHasTheHigherPriority() {
        RuleSet set = new RuleSet(
                List.of(cullBand(50), keepBand(200)),
                RuleSet.TieBreaker.CULL_WINS
        );

        assertEquals(CullingDecision.KEEP, set.evaluate(CONTEXT, belowZero()));
    }

    @Test
    void cullBandWinsOverAKeepBandWhenItHasTheHigherPriority() {
        RuleSet set = new RuleSet(
                List.of(cullBand(200), keepBand(50)),
                RuleSet.TieBreaker.KEEP_WINS
        );

        assertEquals(CullingDecision.CULL, set.evaluate(CONTEXT, belowZero()));
    }

    @Test
    void bandsWithEqualPriorityAreMergedByTheTieBreaker() {
        RuleSet keepWins = new RuleSet(
                List.of(cullBand(100), keepBand(100)),
                RuleSet.TieBreaker.KEEP_WINS
        );
        RuleSet cullWins = new RuleSet(
                List.of(cullBand(100), keepBand(100)),
                RuleSet.TieBreaker.CULL_WINS
        );

        assertEquals(CullingDecision.KEEP, keepWins.evaluate(CONTEXT, belowZero()));
        assertEquals(CullingDecision.CULL, cullWins.evaluate(CONTEXT, belowZero()));
    }

    @Test
    void sectionsOutsideEveryBandPass() {
        RuleSet set = new RuleSet(List.of(cullBand(100)), RuleSet.TieBreaker.KEEP_WINS);

        // Section 0 is the camera's own floor and lies outside the [-16, 0) band.
        assertEquals(CullingDecision.PASS, set.evaluate(CONTEXT, section()));
    }

    @Test
    void traceReportsTheWinningRuleAndItsKind() {
        VerticalBandCullRule brute = cullBand(100);
        RuleSet set = new RuleSet(List.of(brute), RuleSet.TieBreaker.KEEP_WINS);
        CullingTrace trace = CullingTrace.get();

        set.evaluate(CONTEXT, belowZero(), trace);

        assertEquals(CullingDecision.CULL, trace.decision());
        assertEquals(brute.id(), trace.ruleId());
        assertEquals(CullingKind.BRUTE, trace.kind());
    }

    @Test
    void traceIsEmptyWhenNoRuleFires() {
        RuleSet set = new RuleSet(List.of(), RuleSet.TieBreaker.KEEP_WINS);
        CullingTrace trace = CullingTrace.get();

        set.evaluate(CONTEXT, section(), trace);

        assertEquals(CullingDecision.PASS, trace.decision());
        assertEquals("", trace.ruleId());
        assertEquals(CullingKind.OTHER, trace.kind());
    }

    /** The shader guard suspends strategies, not the baseline ellipsoid. */
    @Test
    void suspendingBandsLeavesTheSphereRuleRunning() {
        CullingRule sphere = new FixedRule("sphere", 0, CullingDecision.CULL);
        RuleSet set = new RuleSet(List.of(sphere, cullBand(100)), RuleSet.TieBreaker.KEEP_WINS);

        assertEquals(CullingDecision.CULL, set.evaluate(CONTEXT, section(), null, true));
    }

    @Test
    void suspendingBandsDropsBothCullAndKeepBands() {
        RuleSet cullSet = new RuleSet(List.of(cullBand(100)), RuleSet.TieBreaker.KEEP_WINS);
        RuleSet keepSet = new RuleSet(List.of(keepBand(100)), RuleSet.TieBreaker.KEEP_WINS);

        assertEquals(CullingDecision.CULL, cullSet.evaluate(CONTEXT, belowZero()));
        assertEquals(CullingDecision.PASS, cullSet.evaluate(CONTEXT, belowZero(), null, true));

        assertEquals(CullingDecision.KEEP, keepSet.evaluate(CONTEXT, belowZero()));
        assertEquals(CullingDecision.PASS, keepSet.evaluate(CONTEXT, belowZero(), null, true));
    }

    private static VerticalBandCullRule cullBand(int priority) {
        return new VerticalBandCullRule(
                "brute-cull",
                new YTrigger(YTrigger.Comparison.GE, 0),
                -16,
                0,
                priority
        );
    }

    private static VerticalBandCullRule keepBand(int priority) {
        return new VerticalBandCullRule(
                "protect-keep",
                "",
                new YTrigger(YTrigger.Comparison.GE, 0),
                StrategyAction.KEEP,
                -16,
                0,
                priority
        );
    }

    private static SectionBounds section() {
        return SectionBounds.forSection(0, 1, 0);
    }

    private static SectionBounds belowZero() {
        return SectionBounds.forSection(0, -1, 0);
    }

    private record FixedRule(String id, int priority, CullingDecision decision) implements CullingRule {
        @Override
        public CullingDecision evaluate(CullingContext context, SectionBounds section) {
            return decision;
        }
    }
}
