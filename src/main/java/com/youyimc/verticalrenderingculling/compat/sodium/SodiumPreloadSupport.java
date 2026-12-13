package com.youyimc.verticalrenderingculling.compat.sodium;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.CullingStats;
import com.youyimc.verticalrenderingculling.preload.PreloadRequest;
import com.youyimc.verticalrenderingculling.preload.PreloadSession;
import com.youyimc.verticalrenderingculling.preload.WarmPort;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.joml.Vector3dc;

/**
 * The parts of the preload pass that are identical for every Sodium generation.
 *
 * <p>Each generation has its own mixin, because the build queue speaks a different vocabulary
 * in each (see {@code SodiumRenderSectionManagerMixin} for 0.6/0.7 and
 * {@code Sodium08RenderSectionManagerMixin} for 0.8+). Only the queue interaction differs;
 * building the request, running the session and checking that the chunk data is really there
 * do not, so they live here and both mixins stay short.</p>
 */
public final class SodiumPreloadSupport {
    /** Sections appended per traversal before the dedupe set is trimmed as a safety valve. */
    public static final int DEDUPE_SET_LIMIT = 8192;

    /**
     * Radius of the square the last pass walked, in chunks. Diagnostics only: a radius of 0
     * means the preload window is closed, which is the difference between "nothing to do" and
     * "the window never opened".
     */
    private static volatile int lastRadiusChunks;
    private static volatile int lastQueued;
    private static volatile int lastBacklog;

    private SodiumPreloadSupport() {
    }

    public static int lastRadiusChunks() {
        return lastRadiusChunks;
    }

    public static int lastQueued() {
        return lastQueued;
    }

    /** Sections the last pass wanted to warm but whose chunk data had not arrived yet. */
    public static int lastBacklog() {
        return lastBacklog;
    }

    /** Runs one preload pass and records the result in the debug counters. */
    public static int runPass(
            PreloadSession session,
            LongOpenHashSet queued,
            Vector3dc camera,
            int renderDistanceChunks,
            ClientLevel level,
            WarmPort port
    ) {
        if (camera == null) {
            return 0;
        }
        if (Config.verticalBandsSuspended()) {
            // No strategy is culling while the shader guard is up, so there is no boundary to warm
            // for. Reporting zeros keeps the F3 line from looking like a stalled preloader.
            lastRadiusChunks = 0;
            lastQueued = 0;
            lastBacklog = 0;
            return 0;
        }
        if (queued.size() > DEDUPE_SET_LIMIT) {
            queued.clear();
        }
        PreloadRequest request = new PreloadRequest(
                camera.y(),
                SectionPos.blockToSectionCoord((int) Math.floor(camera.x())),
                SectionPos.blockToSectionCoord((int) Math.floor(camera.z())),
                renderDistanceChunks,
                level.getMinSectionY(),
                (level.getMaxSectionY() + 1),
                Config.preloadLeadDistanceBlocks(),
                Config.preloadStrategy(),
                Config.preloadMaxSectionsPerFrame()
        );
        int preloaded = session.run(request, Config.verticalBands(), port);
        lastRadiusChunks = session.radiusChunks();
        lastQueued = preloaded;
        lastBacklog = session.backlog();
        CullingStats.recordPreload(preloaded);
        return preloaded;
    }

    /**
     * Whether a section is worth a build, and if not, why.
     *
     * <p>Split out of the mixins because both generations need the same answer: a section whose
     * chunk data has not arrived would build an empty mesh and hide the real one later, and an
     * air section is pure waste. The preloader needs to tell those two apart — the first resolves
     * itself, the second never will.</p>
     */
    public enum SectionState {
        /** Real geometry the client already has; safe to queue a build for. */
        RENDERABLE,
        /** Chunk or section data is not on the client yet. Retry later. */
        MISSING_CHUNK,
        /** Data is here but the section is empty. Never worth building. */
        EMPTY,
        /** Outside the level's vertical bounds. */
        OUT_OF_BOUNDS
    }

    public static SectionState state(ClientLevel level, int sectionX, int sectionY, int sectionZ) {
        if (sectionY < level.getMinSectionY() || sectionY >= (level.getMaxSectionY() + 1)) {
            return SectionState.OUT_OF_BOUNDS;
        }
        ChunkAccess chunk = level.getChunkSource().getChunk(sectionX, sectionZ, false);
        if (!(chunk instanceof LevelChunk levelChunk)) {
            return SectionState.MISSING_CHUNK;
        }
        LevelChunkSection levelSection = levelChunk.getSection(level.getSectionIndexFromSectionY(sectionY));
        if (levelSection == null) {
            return SectionState.MISSING_CHUNK;
        }
        return levelSection.hasOnlyAir() ? SectionState.EMPTY : SectionState.RENDERABLE;
    }

    /** Convenience for callers that only care whether a build is worth queuing. */
    public static boolean isRenderable(ClientLevel level, int sectionX, int sectionY, int sectionZ) {
        return state(level, sectionX, sectionY, sectionZ) == SectionState.RENDERABLE;
    }
}
