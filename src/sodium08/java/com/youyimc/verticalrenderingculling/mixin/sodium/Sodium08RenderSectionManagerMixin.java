package com.youyimc.verticalrenderingculling.mixin.sodium;

import com.youyimc.verticalrenderingculling.compat.sodium.SodiumPreloadSupport;
import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.preload.PreloadSession;
import com.youyimc.verticalrenderingculling.preload.WarmOutcome;
import com.youyimc.verticalrenderingculling.preload.WarmPort;
import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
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
 * Progressive-preload adapter for Sodium 0.8+.
 *
 * <p>Same job as the 0.6/0.7 adapter, different vocabulary. 0.8 replaced the
 * {@code ChunkUpdateType} enum with the {@code ChunkUpdateTypes} bitmask plus
 * {@code TaskQueueType} queues, and replaced the task cancellation token with
 * {@code RenderSection#getRunningJob()}. It also records when the pending update was set,
 * which has to be written alongside the mask.</p>
 *
 * <p>Compiled in its own {@code sodium08} source set against the real 0.8 implementation jar,
 * because both generations declare the same class names with incompatible members, so a single
 * compilation unit can only ever see one of them. {@code VrcMixinPlugin} installs exactly one
 * of the two adapters based on the generation it detects at startup.</p>
 */
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class Sodium08RenderSectionManagerMixin implements WarmPort {
    @Shadow
    private Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists;

    @Shadow
    private Long2ReferenceMap<RenderSection> sectionByPosition;

    @Shadow
    private ClientLevel level;

    @Shadow
    private int renderDistance;

    @Shadow
    private Vector3dc cameraPosition;

    /** Timestamp 0.8 stores next to the pending-update mask. */
    @Shadow
    private long lastFrameAtTime;

    @Unique
    private final PreloadSession vrc$session = new PreloadSession();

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
        if (section == null || section.isDisposed()) {
            return WarmOutcome.MISSING_DATA;
        }
        if (section.isBuilt() || section.getRunningJob() != null) {
            return WarmOutcome.ALREADY_READY;
        }
        int pending = section.getPendingUpdate();
        // Idle, or already waiting for the very build we are about to request. Anything else
        // (rebuild, sort, important variants) belongs to Sodium.
        if (pending != 0 && !ChunkUpdateTypes.isInitialBuild(pending)) {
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

        ArrayDeque<RenderSection> queue = this.taskLists.get(TaskQueueType.INITIAL_BUILD);
        if (queue == null || queue.size() >= TaskQueueType.INITIAL_BUILD.queueSizeLimit()) {
            return WarmOutcome.BLOCKED;
        }

        section.setPendingUpdate(
                ChunkUpdateTypes.join(pending, ChunkUpdateTypes.INITIAL_BUILD),
                this.lastFrameAtTime
        );
        queue.add(section);
        this.vrc$queued.add(key);
        return WarmOutcome.QUEUED;
    }
}
