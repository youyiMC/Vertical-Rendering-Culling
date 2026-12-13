package com.youyimc.verticalrenderingculling.culling.strategy;

import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategyListTest {
    @Test
    void sortsByPriorityDescending() {
        StrategyList list = StrategyList.of(List.of(spec(10, "低"), spec(100, "高"), spec(50, "中")));

        assertEquals(List.of("高", "中", "低"), names(list));
    }

    @Test
    void keepsTiesInInsertionOrder() {
        StrategyList list = StrategyList.of(List.of(spec(10, "甲"), spec(10, "乙"), spec(20, "丙")));

        assertEquals(List.of("丙", "甲", "乙"), names(list));
    }

    @Test
    void reportsTheBoundsOfATiedGroup() {
        StrategyList list = StrategyList.of(List.of(spec(10, "甲"), spec(10, "乙"), spec(5, "丙")));

        // Both tied entries report the same group bounds.
        assertEquals(0, list.groupStart(0));
        assertEquals(2, list.groupEnd(0));
        assertEquals(0, list.groupStart(1));
        assertEquals(2, list.groupEnd(1));
        assertEquals(2, list.groupStart(2));
        assertEquals(3, list.groupEnd(2));
    }

    @Test
    void newEntriesLandAtTheLowestPriority() {
        StrategyList list = StrategyList.of(List.of(spec(10, "甲")));

        StrategySpec added = spec(list.priorityForNewEntry(), "新");
        StrategyList next = list.withAdded(added);

        assertEquals(List.of("甲", "新"), names(next));
        assertTrue(next.get(1).priority() < next.get(0).priority());
    }

    @Test
    void removesAndRenamesWithoutReordering() {
        StrategyList list = StrategyList.of(List.of(spec(10, "甲"), spec(5, "乙")));

        assertEquals(List.of("甲"), names(list.withRemoved(1)));
        assertEquals(List.of("改名", "乙"), names(list.withRenamed(0, "改名")));
    }

    @Test
    void serializesInDisplayOrder() {
        StrategyList list = StrategyList.of(List.of(spec(5, "乙"), spec(10, "甲")));

        assertEquals(2, list.serialize().size());
        assertTrue(list.serialize().get(0).startsWith("10|甲|when"));
        assertTrue(list.serialize().get(1).startsWith("5|乙|when"));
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
