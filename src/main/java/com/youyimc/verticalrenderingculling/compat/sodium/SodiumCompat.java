package com.youyimc.verticalrenderingculling.compat.sodium;

import java.util.Locale;

/**
 * Detects which Sodium generation is present without loading any Sodium classes.
 *
 * <p>Sodium 0.6/0.7 still expose the old {@code SodiumGameOptionPages} GUI, while
 * 0.8+ exposes the {@code ConfigEntryPoint} API. The visibility hook class exists in
 * both generations with the same target method, so only the config UI needs a branch.</p>
 */
public final class SodiumCompat {
    public enum Flavor {
        NONE,
        LEGACY_06_07,
        MODERN_08
    }

    private static final String CONFIG_ENTRY_POINT =
            "net/caffeinemc/mods/sodium/api/config/ConfigEntryPoint.class";
    private static final String LEGACY_OPTIONS_PAGE =
            "net/caffeinemc/mods/sodium/client/gui/SodiumGameOptionPages.class";

    private static volatile Flavor cachedFlavor;

    private SodiumCompat() {
    }

    public static Flavor flavor() {
        Flavor result = cachedFlavor;
        if (result == null) {
            result = detect();
            cachedFlavor = result;
        }
        return result;
    }

    public static boolean isModern() {
        return flavor() == Flavor.MODERN_08;
    }

    public static boolean isLegacy() {
        return flavor() == Flavor.LEGACY_06_07;
    }

    public static boolean isPresent() {
        return flavor() != Flavor.NONE;
    }

    public static Flavor detect() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        ClassLoader own = SodiumCompat.class.getClassLoader();
        if (hasResource(context, CONFIG_ENTRY_POINT) || hasResource(own, CONFIG_ENTRY_POINT)) {
            return Flavor.MODERN_08;
        }
        if (hasResource(context, LEGACY_OPTIONS_PAGE) || hasResource(own, LEGACY_OPTIONS_PAGE)) {
            return Flavor.LEGACY_06_07;
        }
        return Flavor.NONE;
    }

    public static String describe() {
        return flavor().name().toLowerCase(Locale.ROOT);
    }

    /**
     * Checks whether a Sodium internal class exists on the classpath.
     *
     * <p>The chunk manager was rewritten between 0.6/0.7 and 0.8: the old code schedules builds
     * through {@code ChunkUpdateType}, the new one through {@code TaskQueueType} and
     * {@code ChunkUpdateTypes}. A mixin that references the wrong one fails at attach time and
     * takes the whole world load down, so the adapters are gated on these checks rather than on
     * the generation alone.</p>
     *
     * @param internalName class name in internal form, e.g. {@code a/b/C}
     */
    public static boolean hasClass(String internalName) {
        String path = internalName + ".class";
        return hasResource(Thread.currentThread().getContextClassLoader(), path)
                || hasResource(SodiumCompat.class.getClassLoader(), path);
    }

    /**
     * Whether the 0.6/0.7 preload adapter may be installed.
     *
     * <p>The two adapters reference different Sodium classes under the same names, so at most
     * one may be applied. The generation decides; the vocabulary check corroborates it, so a
     * Sodium line that drops either vocabulary leaves preloading off rather than failing at
     * mixin attach time (which aborts the world load).</p>
     */
    public static boolean useLegacyChunkAdapter(boolean hasLegacyVocabulary, boolean hasModernVocabulary) {
        return hasLegacyVocabulary && !hasModernVocabulary;
    }

    /** Whether the 0.8+ preload adapter may be installed. See {@link #useLegacyChunkAdapter}. */
    public static boolean useModernChunkAdapter(boolean hasLegacyVocabulary, boolean hasModernVocabulary) {
        return hasModernVocabulary && !hasLegacyVocabulary;
    }

    /**
     * Exact Sodium version, for logs only. Safe to call after mod loading.
     */
    public static String version() {
        try {
            return net.neoforged.fml.ModList.get()
                    .getModContainerById("sodium")
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("not installed");
        } catch (Throwable throwable) {
            return "unknown";
        }
    }

    private static boolean hasResource(ClassLoader loader, String path) {
        return loader != null && loader.getResource(path) != null;
    }
}
