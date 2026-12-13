package com.youyimc.verticalrenderingculling.culling;

import java.util.concurrent.atomic.LongAdder;

/**
 * Per-frame counters for the sections the rule engine removed from the visible set.
 *
 * <p>Counting is opt-in ({@code debug.showStats}). When it is disabled every recording call
 * returns after a single boolean read, so the hot path does not pay for the feature.</p>
 *
 * <p>LongAdder is used instead of plain longs because Sodium may evaluate sections from more
 * than one thread; increments are cheap and the read only happens once per frame.</p>
 */
public final class CullingStats {
    /**
     * Immutable snapshot of one finished frame.
     *
     * @param culled    total sections culled
     * @param sphere    sections culled by the baseline sphere rule
     * @param brute     sections culled by a user-defined Y-band rule
     * @param fogKept   sections the fog guard prevented a rule from culling
     * @param preload   sections queued for an ahead-of-time build by the preloader
     */
    public record Snapshot(long culled, long sphere, long brute, long fogKept, long preload) {
        public static final Snapshot EMPTY = new Snapshot(0, 0, 0, 0, 0);
    }

    private static volatile boolean enabled;

    private static final LongAdder CULLED = new LongAdder();
    private static final LongAdder SPHERE = new LongAdder();
    private static final LongAdder BRUTE = new LongAdder();
    private static final LongAdder FOG_KEPT = new LongAdder();
    private static final LongAdder PRELOAD = new LongAdder();

    private static volatile Snapshot lastFrame = Snapshot.EMPTY;

    private CullingStats() {
    }

    public static boolean enabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
        if (!value) {
            clear();
        }
    }

    /**
     * Closes the current frame: publishes it as {@link #lastFrame()} and starts a new count.
     * Called once per frame from the client render loop, before Sodium builds its visible set.
     */
    public static void beginFrame() {
        if (!enabled) {
            return;
        }
        lastFrame = new Snapshot(
                CULLED.sum(),
                SPHERE.sum(),
                BRUTE.sum(),
                FOG_KEPT.sum(),
                PRELOAD.sum()
        );
        CULLED.reset();
        SPHERE.reset();
        BRUTE.reset();
        FOG_KEPT.reset();
        PRELOAD.reset();
    }

    /**
     * Counters of the most recently finished frame.
     */
    public static Snapshot lastFrame() {
        return lastFrame;
    }

    public static void recordCull(CullingKind kind) {
        if (!enabled) {
            return;
        }
        CULLED.increment();
        if (kind == CullingKind.SPHERE) {
            SPHERE.increment();
        } else if (kind == CullingKind.BRUTE) {
            BRUTE.increment();
        }
    }

    public static void recordFogKeep() {
        if (!enabled) {
            return;
        }
        FOG_KEPT.increment();
    }

    /** Counts sections the progressive preloader queued for an ahead-of-time build. */
    public static void recordPreload(int sections) {
        if (!enabled || sections <= 0) {
            return;
        }
        PRELOAD.add(sections);
    }

    /**
     * Clears counters and the published snapshot. Used on config reload and by tests.
     */
    public static void clear() {
        CULLED.reset();
        SPHERE.reset();
        BRUTE.reset();
        FOG_KEPT.reset();
        PRELOAD.reset();
        lastFrame = Snapshot.EMPTY;
    }
}
