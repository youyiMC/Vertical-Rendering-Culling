package com.youyimc.verticalrenderingculling.culling;

/**
 * Reuses one {@link CullingContext} for the whole culling traversal of a frame.
 *
 * <p>Sodium asks {@code OcclusionCuller.isWithinRenderDistance} about every candidate section
 * after one camera transform. All those calls share the same camera position and the same
 * {@code maxDistance}, so the context can be built once and reused. On 1.21.1 with 12 chunks
 * of render distance that is thousands of avoided allocations per frame.</p>
 *
 * <p>The cache is per thread: Sodium is free to move the traversal off the render thread in a
 * later version, and a shared instance would then be a data race for no benefit.</p>
 */
public final class CullingContextCache {
    private static final ThreadLocal<State> STATE = ThreadLocal.withInitial(State::new);

    private CullingContextCache() {
    }

    /**
     * Returns a context for these exact inputs, allocating only when they changed.
     *
     * <p>{@code engine} is part of the key: a config reload produces a new engine, and the
     * cached context must not outlive the rule set it was built for.</p>
     */
    public static CullingContext get(
            CullingEngine engine,
            double cameraX,
            double cameraY,
            double cameraZ,
            float maxDistance,
            double verticalScale
    ) {
        State state = STATE.get();
        if (state.primed
                && state.engine == engine
                && state.maxDistance == maxDistance
                && state.verticalScale == verticalScale
                && state.cameraX == cameraX
                && state.cameraY == cameraY
                && state.cameraZ == cameraZ) {
            return state.context;
        }

        int renderDistanceChunks = Math.max(2, Math.round(maxDistance / (float) SectionBounds.SECTION_SIZE));
        state.engine = engine;
        state.maxDistance = maxDistance;
        state.verticalScale = verticalScale;
        state.cameraX = cameraX;
        state.cameraY = cameraY;
        state.cameraZ = cameraZ;
        state.context = new CullingContext(cameraX, cameraY, cameraZ, renderDistanceChunks, verticalScale);
        state.primed = true;
        return state.context;
    }

    /**
     * Drops this thread's cached context, forcing the next call to rebuild it.
     */
    public static void invalidate() {
        STATE.get().primed = false;
    }

    private static final class State {
        private boolean primed;
        private CullingEngine engine;
        private double cameraX;
        private double cameraY;
        private double cameraZ;
        private float maxDistance;
        private double verticalScale;
        private CullingContext context;
    }
}
