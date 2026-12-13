package com.youyimc.verticalrenderingculling.culling.strategy;

import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategySpecTest {
    @Test
    void parsesTheLegacyBareRuleText() {
        StrategySpec spec = StrategySpec.parse("when y>=16 cull y<0", 100);

        assertEquals(100, spec.priority());
        assertEquals("", spec.name());
        assertEquals(YTrigger.Comparison.GE, spec.triggerComparison());
        assertEquals(16.0, spec.triggerValue(), 1.0E-9);
        assertEquals(StrategyAction.CULL, spec.action());
        assertEquals(YTrigger.Comparison.LT, spec.targetComparison());
        assertEquals(Integer.MIN_VALUE, spec.bandMinY());
        assertEquals(0, spec.bandMaxYExclusive());
    }

    @Test
    void parsesThePrefixedFormat() {
        StrategySpec spec = StrategySpec.parse("77|地表|when y<-16 keep y>0", 100);

        assertEquals(77, spec.priority());
        assertEquals("地表", spec.name());
        assertEquals(StrategyAction.KEEP, spec.action());
        assertEquals(1, spec.bandMinY());
        assertEquals(Integer.MAX_VALUE, spec.bandMaxYExclusive());
    }

    @Test
    void roundTripsThroughSerialize() {
        StrategySpec spec = StrategySpec.of(
                42, "洞穴", YTrigger.Comparison.GE, 16, StrategyAction.CULL, YTrigger.Comparison.LE, 5
        );

        StrategySpec parsed = StrategySpec.parse(spec.serialize(), 0);

        assertEquals(spec, parsed);
        assertTrue(spec.serialize().startsWith("42|洞穴|when y>=16 cull"));
    }

    @Test
    void supportsEveryComparisonOnBothSides() {
        assertEquals(6, StrategySpec.parse("when y<=4 cull y<=5", 0).bandMaxYExclusive());
        assertEquals(Integer.MIN_VALUE, StrategySpec.parse("when y=4 cull y<0", 0).bandMinY());

        // "=" names the 16-block section containing that Y, since sections are the cull unit.
        StrategySpec equal = StrategySpec.parse("when y>=0 cull y=64", 0);
        assertEquals(64, equal.bandMinY());
        assertEquals(80, equal.bandMaxYExclusive());

        StrategySpec equalInside = StrategySpec.parse("when y>=0 cull y=70", 0);
        assertEquals(64, equalInside.bandMinY());
        assertEquals(80, equalInside.bandMaxYExclusive());

        StrategySpec greater = StrategySpec.parse("when y>=0 cull y>0", 0);
        assertEquals(1, greater.bandMinY());
        assertEquals(Integer.MAX_VALUE, greater.bandMaxYExclusive());
    }

    @Test
    void keepsTheStraddlingSectionForInequalities() {
        // y>=0 must include the section that starts at 0, y<0 must exclude it.
        assertEquals(0, StrategySpec.parse("when y>=0 cull y>=0", 0).bandMinY());
        assertEquals(0, StrategySpec.parse("when y>=0 cull y<0", 0).bandMaxYExclusive());
    }

    @Test
    void sanitizesTheFieldSeparatorOutOfNames() {
        // The separator cannot appear in a name: parse() would not know where the name ends.
        StrategySpec spec = StrategySpec.of(
                1, "a|b", YTrigger.Comparison.GE, 16, StrategyAction.CULL, YTrigger.Comparison.LT, 0
        );
        assertEquals("a b", spec.name());
        assertTrue(spec.serialize().startsWith("1|a b|when"));
    }

    @Test
    void rejectsMalformedLines() {
        assertThrows(IllegalArgumentException.class, () -> StrategySpec.parse("y>=16 cull y<0", 0));
        assertThrows(IllegalArgumentException.class, () -> StrategySpec.parse("when y>=16 y<0", 0));
        assertThrows(IllegalArgumentException.class, () -> StrategySpec.parse("when q>=16 cull y<0", 0));
        assertThrows(IllegalArgumentException.class, () -> StrategySpec.parse("x|y", 0));
        assertThrows(IllegalArgumentException.class, () -> StrategySpec.parse("", 0));
    }
}
