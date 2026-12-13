package com.youyimc.verticalrenderingculling.mixin.sodium;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.CullingContext;
import com.youyimc.verticalrenderingculling.culling.CullingContextCache;
import com.youyimc.verticalrenderingculling.culling.CullingEngine;
import com.youyimc.verticalrenderingculling.culling.CullingStats;
import com.youyimc.verticalrenderingculling.culling.CullingTrace;
import com.youyimc.verticalrenderingculling.culling.SectionBounds;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces Sodium's cylinder-only distance test with the configurable rule engine.
 *
 * <p>Sodium calls this for every candidate section, so the fast path must stay cheap. The
 * config reads are cached fields, the camera context is reused for the whole traversal by
 * {@link CullingContextCache}, and the trace slot is only touched while the debug counters
 * are on.</p>
 */
@Mixin(value = OcclusionCuller.class, remap = false)
public abstract class SodiumOcclusionCullerMixin {
    @Inject(method = "isWithinRenderDistance", at = @At("HEAD"), cancellable = true)
    private static void vrc$cull(
            CameraTransform camera,
            RenderSection section,
            float maxDistance,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!Config.enabled()) {
            return;
        }

        CullingEngine engine = Config.engine();
        CullingContext context = CullingContextCache.get(
                engine,
                camera.x, camera.y, camera.z,
                maxDistance,
                Config.sphereVerticalScale()
        );
        SectionBounds bounds = SectionBounds.forSection(
                section.getChunkX(), section.getChunkY(), section.getChunkZ()
        );

        CullingTrace trace = CullingStats.enabled() ? CullingTrace.get() : null;
        if (engine.shouldCull(context, bounds, trace)) {
            cir.setReturnValue(false);
        }
    }
}
