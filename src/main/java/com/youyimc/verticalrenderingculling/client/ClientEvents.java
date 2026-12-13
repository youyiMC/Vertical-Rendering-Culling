package com.youyimc.verticalrenderingculling.client;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;
import com.youyimc.verticalrenderingculling.compat.dh.DhCompat;
import com.youyimc.verticalrenderingculling.compat.dh.DhLodTakeover;
import com.youyimc.verticalrenderingculling.compat.sodium.SodiumPreloadSupport;
import com.youyimc.verticalrenderingculling.compat.shaders.ShadersCompat;
import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.CullingStats;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.List;
import java.util.Locale;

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

    /**
     * Appends the counters to the F3 screen. Only the left column is touched, and only when
     * the user opted in, so a normal play session never sees this.
     */
    public static void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
        if (!CullingStats.enabled()) {
            return;
        }
        CullingStats.Snapshot snapshot = CullingStats.lastFrame();
        List<String> left = event.getLeft();
        left.add("");
        left.add(String.format(
                Locale.ROOT,
                "[vrc] culled %d | sphere %d | brute %d | fogKept %d | preload %d (radius %d, notReady %d)",
                snapshot.culled(),
                snapshot.sphere(),
                snapshot.brute(),
                snapshot.fogKept(),
                snapshot.preload(),
                SodiumPreloadSupport.lastRadiusChunks(),
                SodiumPreloadSupport.lastBacklog()
        ));
        if (!Config.bruteForceEnabled()) {
            left.add("[vrc] vertical rules are OFF (bruteForce.enabled=false)");
        } else if (Config.verticalBandsSuspended()) {
            left.add("[vrc] vertical rules paused (shader pack active; baseline sphere still on)");
        }
        if (DhCompat.isPresent() && Config.lodTakeoverEnabled()) {
            left.add(DhLodTakeover.isApplied()
                    ? "[vrc] DH LODs are covering the culled sections"
                    : "[vrc] DH LOD takeover armed (idle)");
        }
    }
}
