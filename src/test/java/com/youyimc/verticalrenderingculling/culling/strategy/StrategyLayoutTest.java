package com.youyimc.verticalrenderingculling.culling.strategy;

import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategyLayoutTest {
    private static final int SPHERE = 0;

    @Test
    void theSphereIsARowInTheSamePrioritySpace() {
        StrategyList list = StrategyList.of(List.of(spec(100, "高"), spec(-5, "低")));

        List<StrategyLayout.Row> rows = StrategyLayout.rows(list, SPHERE);

        assertEquals(3, rows.size());
        assertEquals("高", rows.get(0).spec().name());
        assertTrue(rows.get(1).sphere());
        assertEquals("低", rows.get(2).spec().name());
    }

    @Test
    void theSphereJoinsTheGroupWithTheSamePriority() {
        StrategyList list = StrategyList.of(List.of(spec(0, "并列")));

        List<StrategyLayout.Group> groups = StrategyLayout.groups(list, SPHERE);

        assertEquals(1, groups.size());
        assertTrue(groups.get(0).containsSphere());
        assertEquals(1, groups.get(0).specs().size());
    }

    @Test
    void movingAGroupUpSwapsPriorityWithItsNeighbour() {
        StrategyList list = StrategyList.of(List.of(spec(100, "高"), spec(50, "中"), spec(10, "低")));

        // "低" is group 2 (groups are 高=100, 中=50, 低=10, sphere=0); move it past "中".
        StrategyLayout.MoveResult result = StrategyLayout.moveGroupUp(list, SPHERE, 2);

        assertEquals(List.of("高", "低", "中"), names(result.list()));
        assertEquals(50, result.list().get(1).priority());
        assertEquals(10, result.list().get(2).priority());
        assertEquals(1, result.groupIndex());
    }

    @Test
    void aTiedGroupMovesAsOneUnit() {
        StrategyList list = StrategyList.of(List.of(
                spec(100, "高"), spec(50, "甲"), spec(50, "乙"), spec(10, "低")
        ));

        // Groups: 高(100), 甲+乙(50), 低(10), sphere(0). Move the tied group over "高".
        StrategyLayout.MoveResult result = StrategyLayout.moveGroupUp(list, SPHERE, 1);

        assertEquals(List.of("甲", "乙", "高", "低"), names(result.list()));
        assertEquals(100, result.list().get(0).priority());
        assertEquals(100, result.list().get(1).priority());
        assertEquals(50, result.list().get(2).priority());
        assertEquals(10, result.list().get(3).priority());
    }

    @Test
    void movingTheSphereRowCarriesTheSpherePriority() {
        StrategyList list = StrategyList.of(List.of(spec(100, "高"), spec(10, "低")));

        // Groups: 高(100), sphere(30), 低(10). Move the sphere up past 高.
        StrategyLayout.MoveResult result = StrategyLayout.moveGroupUp(list, 30, 1);

        assertEquals(100, result.spherePriority());
        // The sphere is not in the list, so the strategies keep their relative order; only the
        // rank of the sphere changed, which is what its priority expresses.
        assertEquals(List.of("高", "低"), names(result.list()));
        assertEquals(30, result.list().get(0).priority());
        assertEquals(10, result.list().get(1).priority());
    }

    @Test
    void movingAtTheEndsIsANoOp() {
        StrategyList list = StrategyList.of(List.of(spec(100, "高"), spec(10, "低")));

        StrategyLayout.MoveResult top = StrategyLayout.moveGroupUp(list, SPHERE, 0);
        StrategyLayout.MoveResult bottom = StrategyLayout.moveGroupDown(list, SPHERE, 2);

        assertEquals(names(list), names(top.list()));
        assertEquals(names(list), names(bottom.list()));
        assertEquals(SPHERE, top.spherePriority());
        assertEquals(SPHERE, bottom.spherePriority());
    }

    @Test
    void downAndUpAreInverse() {
        StrategyList list = StrategyList.of(List.of(spec(100, "高"), spec(50, "中"), spec(10, "低")));

        StrategyLayout.MoveResult down = StrategyLayout.moveGroupDown(list, SPHERE, 0);
        StrategyLayout.MoveResult back = StrategyLayout.moveGroupUp(down.list(), down.spherePriority(), 1);

        assertEquals(names(list), names(back.list()));
    }

    private static StrategySpec spec(int priority, String name) {
        return StrategySpec.of(
                priority, name, YTrigger.Comparison.GE, 16, StrategyAction.CULL, YTrigger.Comparison.LT, 0
        );
    }

    private static List<String> names(StrategyList list) {
        return list.entries().stream().map(StrategySpec::name).toList();
    }
}
