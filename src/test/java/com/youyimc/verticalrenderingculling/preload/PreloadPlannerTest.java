package com.youyimc.verticalrenderingculling.preload;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreloadPlannerTest {
    private static final int RENDER_DISTANCE = 8;
    private static final int LEAD = 64;

    @Test
    void radiusGrowsAsThePlayerApproachesTheBoundary() {
        PreloadPlan far = plan(30);
        PreloadPlan near = plan(10);

        assertTrue(far.active());
        assertTrue(near.active());
        assertTrue(near.radiusChunks() > far.radiusChunks());
        assertEquals(near.radiusChunks() * 2 + 1, near.squareSideChunks());
    }

    @Test
    void atTheBoundaryTheWholeRenderDistanceIsWarm() {
        PreloadPlan plan = plan(0);
        assertEquals(RENDER_DISTANCE, plan.radiusChunks());
        assertEquals(RENDER_DISTANCE * 2 + 1, plan.squareSideChunks());
        assertEquals(1.0, plan.progress(), 1.0E-9);
    }

    @Test
    void outsideTheWindowNothingHappens() {
        // BALANCED opens the window at 60% of 64 = 38 blocks.
        assertFalse(plan(39).active());
        assertFalse(plan(64).active());
        assertEquals(0, plan(39).radiusChunks());
    }

    @Test
    void conservativeOpensTheWindowLater() {
        PreloadPlan balanced = PreloadPlanner.plan(30, 0, RENDER_DISTANCE, LEAD, PreloadStrategy.BALANCED, 32);
        PreloadPlan conservative = PreloadPlanner.plan(30, 0, RENDER_DISTANCE, LEAD, PreloadStrategy.CONSERVATIVE, 32);
        PreloadPlan aggressive = PreloadPlanner.plan(30, 0, RENDER_DISTANCE, LEAD, PreloadStrategy.AGGRESSIVE, 32);

        assertTrue(balanced.active());
        // 30% of 64 = 19, so 30 blocks away is still outside the conservative window.
        assertFalse(conservative.active());
        assertTrue(aggressive.active());
        assertTrue(aggressive.radiusChunks() >= balanced.radiusChunks());
    }

    @Test
    void everyStrategyConvergesToTheFullRenderDistanceAtTheBoundary() {
        for (PreloadStrategy strategy : PreloadStrategy.values()) {
            PreloadPlan plan = PreloadPlanner.plan(0, 0, RENDER_DISTANCE, LEAD, strategy, 32);
            assertEquals(RENDER_DISTANCE, plan.radiusChunks(), strategy.name());
        }
    }

    @Test
    void budgetScalesWithProgress() {
        PreloadPlan early = plan(36);
        PreloadPlan late = plan(2);
        assertTrue(late.sectionBudget() > early.sectionBudget());
        assertTrue(late.sectionBudget() <= 32);
    }

    @Test
    void aDisabledLeadDistanceDisablesThePlanner() {
        PreloadPlan plan = PreloadPlanner.plan(0, 0, RENDER_DISTANCE, 0, PreloadStrategy.BALANCED, 32);
        assertFalse(plan.active());
    }

    private static PreloadPlan plan(double cameraY) {
        return PreloadPlanner.plan(cameraY, 0, RENDER_DISTANCE, LEAD, PreloadStrategy.BALANCED, 32);
    }
}
