package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;

import java.util.List;

/**
 * "Is anything being culled right now?" — the question the Distant Horizons takeover needs.
 *
 * <p>Separate from {@code Config} so it can be unit tested: the takeover switches a global
 * renderer setting, and getting this predicate wrong means either holes in the world (missed
 * takeover) or LODs drawn over intact terrain (unnecessary takeover).</p>
 */
public final class ActiveCulling {
    private ActiveCulling() {
    }

    public static boolean anyCullActive(List<VerticalBandCullRule> bands, double cameraY) {
        if (bands == null) {
            return false;
        }
        for (VerticalBandCullRule band : bands) {
            // Only a culling strategy opens a hole. A keep strategy protects geometry, so it
            // must never trigger the takeover.
            if (band.action() == StrategyAction.CULL && band.trigger().isActive(cameraY)) {
                return true;
            }
        }
        return false;
    }
}
