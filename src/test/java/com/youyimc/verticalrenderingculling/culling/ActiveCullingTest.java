package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the predicate that decides whether the Distant Horizons takeover engages. It runs per
 * frame, so a wrong answer is either a visible hole or permanently drawn LOD overdraw.
 */
class ActiveCullingTest {
    @Test
    void anActiveCullBandTriggersTheTakeover() {
        assertTrue(ActiveCulling.anyCullActive(List.of(cull("when y>=16 cull y<0")), 20));
    }

    @Test
    void anInactiveTriggerDoesNot() {
        assertFalse(ActiveCulling.anyCullActive(List.of(cull("when y>=16 cull y<0")), 15));
    }

    @Test
    void aKeepBandNeverTriggersTheTakeover() {
        VerticalBandCullRule keep = RuleParser.parse(
                "when y>=16 keep y<0", 100
        );
        assertTrue(keep.trigger().isActive(20));
        assertFalse(ActiveCulling.anyCullActive(List.of(keep), 20));
    }

    @Test
    void oneActiveBandAmongSeveralIsEnough() {
        List<VerticalBandCullRule> bands = List.of(
                cull("when y>=16 cull y<0"),
                cull("when y<-16 cull y>0")
        );
        assertTrue(ActiveCulling.anyCullActive(bands, -20));
        assertTrue(ActiveCulling.anyCullActive(bands, 20));
        assertFalse(ActiveCulling.anyCullActive(bands, 0));
    }

    @Test
    void noBandsMeansNoTakeover() {
        assertFalse(ActiveCulling.anyCullActive(List.of(), 0));
        assertFalse(ActiveCulling.anyCullActive(null, 0));
    }

    @Test
    void boundaryIsInclusiveLikeTheTrigger() {
        VerticalBandCullRule band = cull("when y>=16 cull y<0");
        assertTrue(band.action() == StrategyAction.CULL);
        assertTrue(ActiveCulling.anyCullActive(List.of(band), 16.0));
        assertFalse(ActiveCulling.anyCullActive(List.of(band), 15.999));
    }

    private static VerticalBandCullRule cull(String text) {
        return RuleParser.parse(text, 100);
    }
}
