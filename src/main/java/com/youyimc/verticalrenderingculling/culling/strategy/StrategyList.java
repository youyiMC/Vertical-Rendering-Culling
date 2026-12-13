package com.youyimc.verticalrenderingculling.culling.strategy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The user's strategy list, kept sorted so index 0 is the highest priority.
 *
 * <p>Equal priorities are allowed and stay together as a group; the ordering inside a group is
 * the order they were added in, and {@link StrategyLayout} is what turns this into the rows the
 * GUI draws. This class only owns the list arithmetic, so it can be tested without the game.</p>
 */
public final class StrategyList {
    private static final Comparator<StrategySpec> BY_PRIORITY_DESC =
            Comparator.comparingInt(StrategySpec::priority).reversed();

    private final List<StrategySpec> entries;

    private StrategyList(List<StrategySpec> entries) {
        this.entries = List.copyOf(entries);
    }

    public static StrategyList empty() {
        return new StrategyList(List.of());
    }

    /** Accepts already parsed specs and sorts them. */
    public static StrategyList of(List<StrategySpec> specs) {
        List<StrategySpec> sorted = new ArrayList<>(specs);
        // List.sort is stable, so equal priorities keep their relative order.
        sorted.sort(BY_PRIORITY_DESC);
        return new StrategyList(sorted);
    }

    /** Index of the first entry of the group {@code index} belongs to. */
    public int groupStart(int index) {
        int priority = entries.get(index).priority();
        int start = index;
        while (start > 0 && entries.get(start - 1).priority() == priority) {
            start--;
        }
        return start;
    }

    /** Index just past the last entry of the group {@code index} belongs to. */
    public int groupEnd(int index) {
        int priority = entries.get(index).priority();
        int end = index + 1;
        while (end < entries.size() && entries.get(end).priority() == priority) {
            end++;
        }
        return end;
    }

    /**
     * Adds a strategy. When it ties with the bottom group it simply joins that group; a brand
     * new strategy therefore lands at the lowest priority without disturbing anything.
     */
    public StrategyList withAdded(StrategySpec spec) {
        List<StrategySpec> next = new ArrayList<>(entries);
        next.add(spec);
        next.sort(BY_PRIORITY_DESC);
        return new StrategyList(next);
    }

    public StrategyList withRemoved(int index) {
        List<StrategySpec> next = new ArrayList<>(entries);
        next.remove(index);
        return new StrategyList(next);
    }

    /** Used by the editor: replaces one entry, which may change its priority and re-sort it. */
    public StrategyList withReplaced(int index, StrategySpec spec) {
        List<StrategySpec> next = new ArrayList<>(entries);
        next.set(index, spec);
        next.sort(BY_PRIORITY_DESC);
        return new StrategyList(next);
    }

    public StrategyList withRenamed(int index, String name) {
        return withReplaced(index, entries.get(index).withName(name));
    }

    public List<StrategySpec> entries() {
        return entries;
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public StrategySpec get(int index) {
        return entries.get(index);
    }

    /** Priority a newly created strategy should take: one step below the current lowest. */
    public int priorityForNewEntry() {
        if (entries.isEmpty()) {
            return 0;
        }
        return Math.max(0, entries.get(entries.size() - 1).priority() - 1);
    }

    public List<String> serialize() {
        List<String> lines = new ArrayList<>(entries.size());
        for (StrategySpec spec : entries) {
            lines.add(spec.serialize());
        }
        return lines;
    }

    @Override
    public String toString() {
        return "StrategyList" + entries;
    }
}
