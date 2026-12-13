package com.youyimc.verticalrenderingculling.compat.dh;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;

/**
 * Detects Distant Horizons without loading any of its classes.
 *
 * <p>DH is an optional dependency: everything that touches its API lives in
 * {@link DhLodTakeover}, which is only loaded once this check says the API is present. Keeping
 * the probe reflection-only is what makes "DH absent" a supported configuration instead of a
 * {@code NoClassDefFoundError}.</p>
 */
public final class DhCompat {
    private static final String DH_API_CLASS = "com.seibel.distanthorizons.api.DhApi";

    private static volatile Boolean present;

    private DhCompat() {
    }

    public static boolean isPresent() {
        Boolean cached = present;
        if (cached == null) {
            cached = probe();
            present = cached;
        }
        return cached;
    }

    /**
     * Hooks the LOD takeover. Must only be called when {@link #isPresent()} is true; the very
     * first line of the called class would otherwise fail to link.
     */
    public static void registerTakeover() {
        if (!isPresent()) {
            return;
        }
        try {
            DhTakeoverHook.register();
        } catch (Throwable throwable) {
            VerticalRenderingCulling.LOGGER.warn(
                    "Could not hook Distant Horizons; LOD takeover stays off", throwable
            );
        }
    }

    private static boolean probe() {
        try {
            Class.forName(DH_API_CLASS, false, DhCompat.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
