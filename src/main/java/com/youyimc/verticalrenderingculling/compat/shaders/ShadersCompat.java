package com.youyimc.verticalrenderingculling.compat.shaders;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;

import java.lang.reflect.Method;

/**
 * Detects Iris (and its Forge/NeoForge ports, which keep the same API namespace) and asks whether
 * a shader pack is currently in use.
 *
 * <p>Reflection-only on purpose, exactly like {@code DhCompat}: shaders are an optional dependency,
 * so "Iris absent" has to be an ordinary configuration, not a {@code NoClassDefFoundError}. The
 * looked-up method handles are cached because this is read once per frame; the call itself is a
 * plain interface dispatch on Iris's side.</p>
 *
 * <p>Why the mod cares at all: the LOD takeover fills the holes vertical culling opens in the
 * G-buffer, but the shadow map is a different story — Iris only renders LODs into it when the
 * shader pack enables {@code dhShadow}, which most packs leave off. Culling under shaders therefore
 * costs shadows rather than pixels, so it is paused instead. See {@code docs/DH-ANALYSIS.md} §11.</p>
 */
public final class ShadersCompat {
    private static final String IRIS_API = "net.irisshaders.iris.api.v0.IrisApi";

    private static volatile Boolean present;
    private static volatile Object apiInstance;
    private static volatile Method shaderPackInUse;
    /** Latches only when the API shape itself is unusable; a failed call is retried next frame. */
    private static volatile boolean lookupFailed;
    private static volatile boolean callFailureLogged;

    private ShadersCompat() {
    }

    /** Whether an Iris-compatible shader loader is on the classpath. */
    public static boolean isPresent() {
        Boolean cached = present;
        if (cached == null) {
            cached = probe();
            present = cached;
        }
        return cached;
    }

    /**
     * Whether a shader pack is active right now.
     *
     * <p>Returns {@code false} whenever anything goes wrong — no Iris, an API shape we do not
     * recognise, an exception inside Iris. Failing open is the deliberate choice: a broken probe
     * must not silently switch a feature off for players who are not even using shaders.</p>
     */
    public static boolean isShaderPackInUse() {
        if (!isPresent()) {
            return false;
        }
        Object api = api();
        Method method = shaderPackInUse;
        if (api == null || method == null) {
            return false;
        }
        try {
            Object result = method.invoke(api);
            return result instanceof Boolean inUse && inUse;
        } catch (Throwable throwable) {
            // Do not latch: the API may simply not be ready yet (mod construction runs before the
            // shader pipeline is up), and a permanent false would disable the guard for the session.
            if (!callFailureLogged) {
                callFailureLogged = true;
                VerticalRenderingCulling.LOGGER.warn(
                        "Could not read the Iris shader-pack state; treating shaders as off for now",
                        throwable
                );
            }
            return false;
        }
    }

    private static Object api() {
        Object cached = apiInstance;
        if (cached != null || lookupFailed) {
            return cached;
        }
        try {
            Class<?> type = Class.forName(IRIS_API, false, ShadersCompat.class.getClassLoader());
            Object instance = type.getMethod("getInstance").invoke(null);
            Method method = type.getMethod("isShaderPackInUse");
            shaderPackInUse = method;
            apiInstance = instance;
            return instance;
        } catch (Throwable throwable) {
            lookupFailed = true;
            VerticalRenderingCulling.LOGGER.warn(
                    "Iris is present but its API could not be used; shader detection is off",
                    throwable
            );
            return null;
        }
    }

    private static boolean probe() {
        try {
            Class.forName(IRIS_API, false, ShadersCompat.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Human-readable state for the startup log. Never invokes the API before the game is up. */
    public static String describe() {
        return isPresent() ? "present" : "absent";
    }
}
