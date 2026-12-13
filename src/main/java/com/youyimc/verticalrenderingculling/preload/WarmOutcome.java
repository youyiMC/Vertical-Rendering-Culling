package com.youyimc.verticalrenderingculling.preload;

/**
 * What happened when the preloader asked a section to be built.
 *
 * <p>The distinction matters for diagnostics, not for the walk: "nothing to do" and "cannot keep
 * up" both queue zero sections, so a plain {@code boolean} made them indistinguishable on the F3
 * screen. {@link #MISSING_DATA} is the only outcome that means the client is behind, because the
 * chunk simply has not arrived yet and the same section will be warmable on a later pass.</p>
 */
public enum WarmOutcome {
    /** The section was appended to the build queue during this pass. */
    QUEUED,

    /** Built already, being built, or queued by us earlier this pass — nothing left to do. */
    ALREADY_READY,

    /** The client does not have the section's chunk data yet; retry on a later pass. */
    MISSING_DATA,

    /** The section exists but holds nothing but air, so a mesh build would be wasted work. */
    EMPTY,

    /** Outside the level, or the build queue is full — Sodium's own limits, not a backlog. */
    BLOCKED
}
