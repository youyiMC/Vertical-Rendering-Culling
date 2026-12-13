package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.SphereCullRule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SphereCullRuleTest {
    private static final CullingContext CONTEXT = new CullingContext(0, 64, 0, 8, 0.75);
    private static final SphereCullRule RULE = new SphereCullRule(0, 0.75);

    @Test
    void keepsTheSectionContainingTheCamera() {
        assertEquals(CullingDecision.PASS, RULE.evaluate(CONTEXT, SectionBounds.forSection(0, 4, 0)));
    }

    @Test
    void cullsBeyondTheHorizontalRadius() {
        // 8 chunks + 0.25 padding = 132 blocks; this section starts at x=144.
        assertEquals(CullingDecision.CULL, RULE.evaluate(CONTEXT, SectionBounds.forSection(9, 4, 0)));
    }

    @Test
    void cullsBeyondTheVerticalRadius() {
        // round(8 * 0.75) = 6 chunks, radius = 6.5 * 16 = 104 blocks.
        // Section y=176 starts 112 blocks above the camera.
        assertEquals(CullingDecision.CULL, RULE.evaluate(CONTEXT, SectionBounds.forSection(0, 11, 0)));
    }

    @Test
    void keepsNearbySectionsJustInsideTheRadius() {
        assertEquals(CullingDecision.PASS, RULE.evaluate(CONTEXT, SectionBounds.forSection(8, 4, 0)));
        assertEquals(CullingDecision.PASS, RULE.evaluate(CONTEXT, SectionBounds.forSection(0, 2, 0)));
    }

    @Test
    void centerModeCullsTheEdgeSectionThatNearestPointKeeps() {
        SphereCullRule center = new SphereCullRule(0, 0.75, SphereCullRule.SectionTest.CENTER);
        SectionBounds edge = SectionBounds.forSection(8, 4, 0);

        assertEquals(CullingDecision.PASS, RULE.evaluate(CONTEXT, edge));
        assertEquals(CullingDecision.CULL, center.evaluate(CONTEXT, edge));
    }
}
