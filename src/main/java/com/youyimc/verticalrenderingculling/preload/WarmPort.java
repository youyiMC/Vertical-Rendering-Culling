package com.youyimc.verticalrenderingculling.preload;

/**
 * Bridge between the game-free preload logic and whatever can actually build a section.
 *
 * <p>The Sodium adapter implements this to push a section into its asynchronous build
 * queue. Implementations are called from the render thread and must not block.</p>
 */
public interface WarmPort {
    /**
     * Asks for one section's mesh to be built ahead of time.
     *
     * @return what actually happened; only {@link WarmOutcome#QUEUED} counts as work done
     */
    WarmOutcome warm(int sectionX, int sectionY, int sectionZ);
}
