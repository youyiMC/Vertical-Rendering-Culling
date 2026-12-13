package com.youyimc.verticalrenderingculling.culling.strategy;

import java.util.ArrayList;
import java.util.List;

/**
 * Display model for the strategy list: one flat row list where the baseline sphere appears as
 * an uneditable row, plus the "move one group up/down" operation the arrows use.
 *
 * <p>Grouping makes ties behave sanely. Two strategies may share a priority; they are drawn
 * side by side and the arrow moves the <em>whole</em> group past the neighbouring group, so a
 * tie can never be silently broken by a move.</p>
 *
 * <p>The sphere shares the same priority space as the strategies: it is just another group
 * (a group of one, with no editable fields), so it can be dragged past them.</p>
 */
public final class StrategyLayout {
    /** One priority level: the sphere and/or every strategy that ties at this priority. */
    public record Group(int priority, boolean containsSphere, List<StrategySpec> specs) {
    }

    /** A single drawn row. {@code spec} is {@code null} for the sphere row. */
    public record Row(int groupIndex, StrategySpec spec, boolean sphere) {
    }

    /** Result of a move: the new list, the new sphere priority, and where the group landed. */
    public record MoveResult(StrategyList list, int spherePriority, int groupIndex) {
    }

    private StrategyLayout() {
    }

    public static List<Group> groups(StrategyList list, int spherePriority) {
        List<Group> groups = new ArrayList<>();
        int index = 0;
        while (index < list.size()) {
            int priority = list.get(index).priority();
            // The sphere joins the group with the same priority, or opens a new one.
            boolean sphereHere = spherePriority == priority;
            int end = list.groupEnd(index);
            List<StrategySpec> specs = new ArrayList<>(list.entries().subList(index, end));
            groups.add(new Group(priority, sphereHere, List.copyOf(specs)));
            index = end;
        }
        if (!containsPriority(groups, spherePriority)) {
            groups.add(new Group(spherePriority, true, List.of()));
        }
        groups.sort((left, right) -> Integer.compare(right.priority(), left.priority()));
        return groups;
    }

    public static List<Row> rows(StrategyList list, int spherePriority) {
        List<Row> rows = new ArrayList<>();
        List<Group> groups = groups(list, spherePriority);
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            Group group = groups.get(groupIndex);
            if (group.containsSphere()) {
                rows.add(new Row(groupIndex, null, true));
            }
            for (StrategySpec spec : group.specs()) {
                rows.add(new Row(groupIndex, spec, false));
            }
        }
        return rows;
    }

    public static MoveResult moveGroupUp(StrategyList list, int spherePriority, int groupIndex) {
        return move(list, spherePriority, groupIndex, -1);
    }

    public static MoveResult moveGroupDown(StrategyList list, int spherePriority, int groupIndex) {
        return move(list, spherePriority, groupIndex, 1);
    }

    /**
     * Swaps the priority of group {@code groupIndex} with its neighbour in {@code direction}.
     *
     * <p>Swapping the two priority values is what "move" means here: it keeps every priority
     * value in use, so dragging one strategy cannot accidentally merge it into an unrelated
     * group.</p>
     */
    private static MoveResult move(StrategyList list, int spherePriority, int groupIndex, int direction) {
        List<Group> groups = groups(list, spherePriority);
        int targetIndex = groupIndex + direction;
        if (groupIndex < 0 || groupIndex >= groups.size() || targetIndex < 0 || targetIndex >= groups.size()) {
            return new MoveResult(list, spherePriority, groupIndex);
        }

        Group moving = groups.get(groupIndex);
        Group other = groups.get(targetIndex);
        int movingPriority = moving.priority();
        int otherPriority = other.priority();

        List<StrategySpec> next = new ArrayList<>(list.size());
        for (StrategySpec spec : list.entries()) {
            if (spec.priority() == movingPriority) {
                next.add(spec.withPriority(otherPriority));
            } else if (spec.priority() == otherPriority) {
                next.add(spec.withPriority(movingPriority));
            } else {
                next.add(spec);
            }
        }

        int newSpherePriority = spherePriority;
        if (moving.containsSphere()) {
            newSpherePriority = otherPriority;
        } else if (other.containsSphere()) {
            newSpherePriority = movingPriority;
        }

        return new MoveResult(StrategyList.of(next), newSpherePriority, targetIndex);
    }

    private static boolean containsPriority(List<Group> groups, int priority) {
        for (Group group : groups) {
            if (group.priority() == priority) {
                return true;
            }
        }
        return false;
    }
}
