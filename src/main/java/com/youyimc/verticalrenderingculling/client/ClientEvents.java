package com.youyimc.verticalrenderingculling.client;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;
import com.youyimc.verticalrenderingculling.compat.dh.DhCompat;
import com.youyimc.verticalrenderingculling.compat.dh.DhLodTakeover;
import com.youyimc.verticalrenderingculling.compat.sodium.SodiumPreloadSupport;
import com.youyimc.verticalrenderingculling.compat.shaders.ShadersCompat;
import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.CullingStats;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;


/**
 * Client-side glue for the debug counters.
 *
 * <p>The counters are per frame, so they have to be rotated exactly once per frame rather
 * than once per tick. {@link RenderFrameEvent.Pre} fires once per rendered frame, before
 * Sodium builds its visible set, which makes it the only correct place to call
 * {@link CullingStats#beginFrame()}.</p>
 */
public final class ClientEvents {
    private static final long LOG_INTERVAL_NS = 10_000_000_000L;

    private static long lastLogNanos;
    private static long frameCount;

    private ClientEvents() {
    }

    public static void onFrame(RenderFrameEvent.Pre event) {
        if (!CullingStats.enabled()) {
            return;
        }
        CullingStats.beginFrame();
        frameCount++;

        long now = System.nanoTime();
        if (now - lastLogNanos < LOG_INTERVAL_NS) {
            return;
        }
        lastLogNanos = now;
        CullingStats.Snapshot snapshot = CullingStats.lastFrame();
        VerticalRenderingCulling.LOGGER.debug(
                "[vrc] frame {}: culled {} (sphere {}, brute {}, fogKept {}), preloaded {}",
                frameCount,
                snapshot.culled(),
                snapshot.sphere(),
                snapshot.brute(),
                snapshot.fogKept(),
                snapshot.preload()
        );
    }

    /**
     * Keeps the Distant Horizons takeover in sync with whether anything is being culled.
     *
     * <p>Runs every frame but only touches DH on a state change. The whole path is skipped when
     * DH is absent, so its classes are never loaded in that case.</p>
     */
    /**
     * Keeps the shader guard in sync.
     *
     * <p>Under an active shader pack the LOD takeover fills the holes in the rendered image but
     * almost never in the shadow map, so the vertical strategies pause and everything else keeps
     * its behaviour. Runs before {@link #onFrameTakeover} so the takeover sees the new state in
     * the same frame.</p>
     */
    public static void onFrameShaderGuard(RenderFrameEvent.Pre event) {
        if (!Config.shadersPauseBrute() || !ShadersCompat.isPresent()) {
            Config.setVerticalBandsSuspended(false);
            return;
        }
        Config.setVerticalBandsSuspended(ShadersCompat.isShaderPackInUse());
    }

    public static void onFrameTakeover(RenderFrameEvent.Pre event) {
        if (!DhCompat.isPresent()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            DhLodTakeover.update(false);
            return;
        }
        if (!Config.lodTakeoverEnabled()) {
            DhLodTakeover.update(false);
            return;
        }
        double cameraY = minecraft.gameRenderer.getMainCamera().getPosition().y;
        DhLodTakeover.update(Config.anyVerticalCullActive(cameraY));
    }


    // NOTE(1.21.6+): the F3 overlay hook moved to RegisterDebugEntriesEvent + DebugScreenEntry.
    // This band relies on the 10 s DEBUG summary from onFrame() instead; see docs/MULTIVERSION.md.
}
