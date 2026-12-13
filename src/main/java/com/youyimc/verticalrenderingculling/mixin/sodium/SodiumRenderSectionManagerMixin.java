package com.youyimc.verticalrenderingculling.mixin.sodium;

import com.youyimc.verticalrenderingculling.compat.sodium.SodiumPreloadSupport;
import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.preload.PreloadSession;
import com.youyimc.verticalrenderingculling.preload.WarmOutcome;
import com.youyimc.verticalrenderingculling.preload.WarmPort;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateType;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;
import java.util.Map;

/**
 * Progressive-preload adapter for Sodium 0.6 / 0.7.
 *
 * <p>Sodium only builds the sections its occlusion traversal actually visits. A section that
 * the Y-band rule culls is never visited, so it can stay unbuilt for as long as the rule is
 * active — and the moment the player crosses the boundary, every one of those sections has to
 * be built at once. That is the stutter the preloader removes.</p>
 *
 * <p>This mixin does not change visibility. It only takes the sections the rule is currently
 * culling and appends the ones that are still unbuilt to Sodium's own {@code INITIAL_BUILD}
 * queue, where Sodium's existing budget decides how many are compiled per frame.</p>
 *
 * <p>0.6/0.7 vocabulary: {@link ChunkUpdateType} enum keys, {@code setPendingUpdate(enum)} and
 * {@code getTaskCancellationToken()} for the in-flight check. The 0.8+ counterpart lives in
 * {@code Sodium08RenderSectionManagerMixin}; {@code VrcMixinPlugin} installs exactly one.</p>
 */
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class SodiumRenderSectionManagerMixin implements WarmPort {
    @Shadow
    private Map<ChunkUpdateType, ArrayDeque<RenderSection>> taskLists;

    @Shadow
    private Long2ReferenceMap<RenderSection> sectionByPosition;

    @Shadow
    private ClientLevel level;

    @Shadow
    private int renderDistance;

    @Shadow
    private Vector3dc cameraPosition;

    @Unique
    private final PreloadSession vrc$session = new PreloadSession();

    /**
     * Sections already appended to {@link #taskLists} since the last traversal. The traversal
     * rebuilds the queues, so the set is dropped there as well; keeping it in between stops a
     * queue that was not fully drained from receiving the same section twice.
     */
    @Unique
    private final LongOpenHashSet vrc$queued = new LongOpenHashSet();

    @Inject(method = "update", at = @At("TAIL"))
    private void vrc$onTraversalRebuilt(Camera camera, Viewport viewport, boolean spectator, CallbackInfo ci) {
        this.vrc$queued.clear();
    }

    @Inject(method = "updateChunks", at = @At("HEAD"))
    private void vrc$preload(boolean updateImmediately, CallbackInfo ci) {
        if (!Config.enabled() || !Config.preloadEnabled()) {
            return;
        }
        SodiumPreloadSupport.runPass(
                this.vrc$session, this.vrc$queued, this.cameraPosition, this.renderDistance, this.level, this
        );
    }

    @Override
    public WarmOutcome warm(int sectionX, int sectionY, int sectionZ) {
        if (sectionY < this.level.getMinSection() || sectionY >= this.level.getMaxSection()) {
            return WarmOutcome.BLOCKED;
        }
        long key = SectionPos.asLong(sectionX, sectionY, sectionZ);
        RenderSection section = this.sectionByPosition.get(key);
        if (section == null) {
            return WarmOutcome.MISSING_DATA;
        }
        if (section.isBuilt() || section.getTaskCancellationToken() != null) {
            return WarmOutcome.ALREADY_READY;
        }
        ChunkUpdateType pending = section.getPendingUpdate();
        // Anything Sodium is already doing with the section is left alone; a section still
        // waiting for its initial build counts as idle because a rebuilt queue may have dropped
        // it without clearing the flag.
        if (pending != null && pending != ChunkUpdateType.INITIAL_BUILD) {
            return WarmOutcome.ALREADY_READY;
        }
        if (this.vrc$queued.contains(key)) {
            return WarmOutcome.ALREADY_READY;
        }
        switch (SodiumPreloadSupport.state(this.level, sectionX, sectionY, sectionZ)) {
            case MISSING_CHUNK -> {
                return WarmOutcome.MISSING_DATA;
            }
            case EMPTY -> {
                return WarmOutcome.EMPTY;
            }
            case OUT_OF_BOUNDS -> {
                return WarmOutcome.BLOCKED;
            }
            case RENDERABLE -> {
                // Fall through to the queue check.
            }
        }

        ArrayDeque<RenderSection> queue = this.taskLists.get(ChunkUpdateType.INITIAL_BUILD);
        if (queue == null || queue.size() >= ChunkUpdateType.INITIAL_BUILD.getMaximumQueueSize()) {
            return WarmOutcome.BLOCKED;
        }

        section.setPendingUpdate(ChunkUpdateType.INITIAL_BUILD);
        queue.add(section);
        this.vrc$queued.add(key);
        return WarmOutcome.QUEUED;
    }
}
