package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleParserTest {
    private static final CullingContext AT_Y16 = new CullingContext(0, 16, 0, 8, 0.75);
    private static final CullingContext AT_Y15 = new CullingContext(0, 15, 0, 8, 0.75);
    private static final CullingContext AT_Y_MINUS_16 = new CullingContext(0, -16, 0, 8, 0.75);
    private static final CullingContext AT_Y_MINUS_17 = new CullingContext(0, -17, 0, 8, 0.75);

    @Test
    void parsesTheRequestedBelowZeroExample() {
        VerticalBandCullRule rule = RuleParser.parse(
                "when y>=16 cull y<0",
                100
        );

        assertTrue(rule.trigger().isActive(16));
        assertFalse(rule.trigger().isActive(15.99));
        assertEquals(CullingDecision.CULL, rule.evaluate(AT_Y16, section(0, -1, 0)));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y16, section(0, 0, 0)));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y15, section(0, -1, 0)));
    }

    @Test
    void parsesTheRequestedAboveZeroExample() {
        VerticalBandCullRule rule = RuleParser.parse(
                "when y<-16 cull y>0",
                100
        );

        assertFalse(rule.trigger().isActive(-16));
        assertTrue(rule.trigger().isActive(-17));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y_MINUS_16, section(0, 1, 0)));
        assertEquals(CullingDecision.CULL, rule.evaluate(AT_Y_MINUS_17, section(0, 1, 0)));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y_MINUS_17, section(0, 0, 0)));
    }

    @Test
    void acceptsArrowAndColonForms() {
        assertTrue(RuleParser.isValid("when y>=16 -> cull y<0"));
        assertTrue(RuleParser.isValid("when y >= 16 : cull y < 0"));
    }

    @Test
    void rejectsGarbage() {
        assertFalse(RuleParser.isValid("cull everything"));
        assertFalse(RuleParser.isValid("when q>=16 cull y<0"));
        assertFalse(RuleParser.isValid("when y>=16"));
        assertThrows(IllegalArgumentException.class, () -> RuleParser.parse("nonsense", 0));
    }

    @Test
    void acceptsKeepStrategies() {
        VerticalBandCullRule rule = RuleParser.parse(
                "when y>=16 keep y<0",
                60
        );

        assertEquals(StrategyAction.KEEP, rule.action());
        assertEquals(CullingKind.PROTECT, rule.kind());
        assertEquals(CullingDecision.KEEP, rule.evaluate(AT_Y16, section(0, -1, 0)));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y15, section(0, -1, 0)));
    }

    @Test
    void acceptsAnEqualityTargetAsASingleSectionBand() {
        VerticalBandCullRule rule = RuleParser.parse(
                "when y>=16 cull y=0",
                100
        );

        assertEquals(0, rule.minY());
        assertEquals(16, rule.maxYExclusive());
        assertEquals(CullingDecision.CULL, rule.evaluate(AT_Y16, section(0, 0, 0)));
        assertEquals(CullingDecision.PASS, rule.evaluate(AT_Y16, section(0, 1, 0)));
    }

    @Test
    void carriesTheStrategyNameAndPriority() {
        VerticalBandCullRule rule = RuleParser.parse(
                "77|地表|when y>=16 cull y<0",
                100
        );

        assertEquals("地表", rule.displayName());
        assertEquals(77, rule.priority());
    }

    private static SectionBounds section(int sx, int sy, int sz) {
        return SectionBounds.forSection(sx, sy, sz);
    }

    @Test
    void triggerFormattingIsStable() {
        YTrigger trigger = new YTrigger(YTrigger.Comparison.GE, 16);
        assertEquals("y>=16", trigger.describe());
    }
}
