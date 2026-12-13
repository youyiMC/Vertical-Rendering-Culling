package com.youyimc.verticalrenderingculling.config;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;
import com.youyimc.verticalrenderingculling.culling.ActiveCulling;
import com.youyimc.verticalrenderingculling.culling.CullingEngine;
import com.youyimc.verticalrenderingculling.culling.CullingRule;
import com.youyimc.verticalrenderingculling.culling.CullingStats;
import com.youyimc.verticalrenderingculling.culling.RuleParser;
import com.youyimc.verticalrenderingculling.culling.RuleSet;
import com.youyimc.verticalrenderingculling.culling.rules.SphereCullRule;
import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyList;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategySpec;
import com.youyimc.verticalrenderingculling.preload.PreloadStrategy;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Master switch for all vertical culling.")
            .define("enabled", true);

    public static final ModConfigSpec.ConfigValue<String> SPHERE_MODE = BUILDER
            .comment("Baseline sphere mode: OFF, NEAREST_POINT, or CENTER.")
            .define("defaultSphere.mode", SphereMode.NEAREST_POINT.name(), Config::validateSphereMode);

    public static final ModConfigSpec.IntValue SPHERE_PRIORITY = BUILDER
            .comment("Priority of the baseline sphere rule.")
            .defineInRange("defaultSphere.priority", 0, 0, 10_000);

    public static final ModConfigSpec.DoubleValue SPHERE_VERTICAL_SCALE = BUILDER
            .comment("Vertical radius = render distance * this scale. Lower values save more.")
            .defineInRange("defaultSphere.verticalScale", 0.75, 0.05, 2.0);

    public static final ModConfigSpec.BooleanValue BRUTE_ENABLED = BUILDER
            .comment("Enable the user-defined brute-force Y-band rules.")
            .define("bruteForce.enabled", false);

    public static final ModConfigSpec.IntValue BRUTE_PRIORITY = BUILDER
            .comment("Priority of every brute-force rule. Higher wins over lower-priority rules.")
            .defineInRange("bruteForce.priority", 100, 0, 10_000);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BRUTE_RULES = BUILDER
            .comment(
                    "One strategy per line. Two formats are accepted:",
                    "  priority|name|when y>=16 cull y<0     (written by the strategy editor)",
                    "  when y>=16 cull y<0                    (legacy: uses bruteForce.priority, no name)",
                    "The action is 'cull' or 'keep'; the target comparison accepts <, <=, =, >= and >.",
                    "Strategies with the same priority are tied and evaluated as a group."
            )
            .defineListAllowEmpty(
                    "bruteForce.rules",
                    List.of(
                            "when y>=16 cull y<0",
                            "when y<-16 cull y>0"
                    ),
                    () -> "",
                    Config::validateRule
            );

    public static final ModConfigSpec.BooleanValue PRELOAD_ENABLED = BUILDER
            .comment("Warm sections progressively before a culling boundary is crossed.")
            .define("preload.enabled", true);

    public static final ModConfigSpec.IntValue PRELOAD_LEAD_DISTANCE_BLOCKS = BUILDER
            .comment("Start warming when the player is this many blocks from a boundary.")
            .defineInRange("preload.leadDistanceBlocks", 64, 0, 512);

    public static final ModConfigSpec.ConfigValue<String> PRELOAD_STRATEGY = BUILDER
            .comment(
                    "How early the preload window opens: AGGRESSIVE, BALANCED, or CONSERVATIVE.",
                    "The strategy scales the window, not the final coverage: every preset",
                    "warms the whole render distance once the player reaches the boundary.",
                    "AGGRESSIVE starts at the full lead distance, BALANCED at 60%, CONSERVATIVE at 30%."
            )
            .define("preload.strategy", PreloadStrategy.BALANCED.name(), Config::validatePreloadStrategy);

    public static final ModConfigSpec.IntValue PRELOAD_MAX_SECTIONS_PER_FRAME = BUILDER
            .comment(
                    "Upper bound for preload work queued in one client frame.",
                    "Sodium still applies its own build budget on top of this."
            )
            .defineInRange("preload.maxSectionsPerFrame", 32, 1, 512);

    public static final ModConfigSpec.BooleanValue FOG_GUARD_ENABLED = BUILDER
            .comment("Keep the outer render-distance ring so vanilla distance fog still has terrain to blend into.")
            .define("fogGuard.enabled", true);

    public static final ModConfigSpec.IntValue FOG_GUARD_BLOCKS = BUILDER
            .comment("Width of the protected outer ring, in blocks. 0 disables the ring.")
            .defineInRange("fogGuard.blocks", 32, 0, 256);

    public static final ModConfigSpec.BooleanValue DEBUG_SHOW_STATS = BUILDER
            .comment(
                    "Count the sections each rule culled per frame and show the totals on the F3 screen.",
                    "Also logs a summary every few seconds; leave it off for normal play."
            )
            .define("debug.showStats", false);

    public static final ModConfigSpec.BooleanValue SHADERS_PAUSE_BRUTE = BUILDER
            .comment(
                    "Pause the vertical strategy rules while a shader pack is active.",
                    "With shaders, Distant Horizons LODs cover the holes in the rendered image, but",
                    "most packs do not render LODs into the shadow map (Iris: dhShadow.enabled),",
                    "so culled terrain would simply stop casting shadows.",
                    "Only the Y-band strategies pause: the baseline sphere keeps running, and DH",
                    "takeover / preload are unaffected. Requires Iris (or a compatible port)."
            )
            .define("shaders.pauseVerticalCulling", true);

    public static final ModConfigSpec.BooleanValue DH_LOD_TAKEOVER_ENABLED = BUILDER
            .comment(
                    "Let Distant Horizons LODs show through the sections this mod culls.",
                    "DH draws LODs before the vanilla chunk layer, so wherever geometry is culled the",
                    "LOD underneath becomes visible - provided it was not clipped away. While culling",
                    "is active this lowers DH's overdraw prevention so LODs render closer.",
                    "Requires Distant Horizons; without it the option does nothing."
            )
            .define("distantHorizons.lodTakeover.enabled", false);

    public static final ModConfigSpec.DoubleValue DH_LOD_TAKEOVER_OVERDRAW = BUILDER
            .comment(
                    "Overdraw prevention to apply while culling is active (DH's own value is restored after).",
                    "Lower means LODs render closer and holes fill sooner, at the cost of more overdraw.",
                    "0.05 is roughly one block of near clip at the default render distance."
            )
            .defineInRange("distantHorizons.lodTakeover.minOverdraw", 0.05, 0.01, 1.0);


    public static final ModConfigSpec.ConfigValue<String> TIE_BREAKER = BUILDER
            .comment("Conflict policy for equal priorities: KEEP_WINS or CULL_WINS.")
            .define("conflictTieBreaker", "KEEP_WINS");

    public static final ModConfigSpec SPEC = BUILDER.build();

    private static volatile CullingEngine engine = CullingEngine.disabled();
    private static volatile SphereMode sphereMode = SphereMode.NEAREST_POINT;
    /**
     * Cached copies of the two values the Sodium hook reads for every candidate section.
     * Reading {@link ModConfigSpec.ConfigValue#get()} in that loop would show up in profiles.
     */
    private static volatile boolean enabled;
    private static volatile double sphereVerticalScale = 0.75;

    /** Cached preload settings; the preload pass runs once per frame, not once per section. */
    private static volatile boolean preloadEnabled;
    private static volatile int preloadLeadDistanceBlocks = 64;
    private static volatile int preloadMaxSectionsPerFrame = 32;
    private static volatile PreloadStrategy preloadStrategy = PreloadStrategy.BALANCED;

    /** Cached so the F3 screen can say "vertical rules are off" without a config read per frame. */
    private static volatile boolean bruteForceEnabled;

    private static volatile boolean lodTakeoverEnabled;
    private static volatile double lodTakeoverMinOverdraw = 0.05;

    /** Whether the user opted in to pausing the Y-band strategies while shaders are active. */
    private static volatile boolean shadersPauseBrute = true;
    /**
     * Runtime state of that pause. Held here rather than in the engine so the DH takeover and the
     * preloader can see it too — a paused strategy is not culling and needs no LOD takeover.
     */
    private static volatile boolean verticalBandsSuspended;

    /** Parsed strategies in display order; also what the editor writes back. */
    private static volatile StrategyList strategies = StrategyList.empty();
    private static volatile int spherePriority = 0;

    /**
     * Signature of the last logged configuration.
     *
     * <p>NeoForge fires {@link ModConfigEvent} more than once for a single edit (and the file
     * watcher fires again after a save), which used to print the same summary several times in
     * a row. Logging only when something actually changed keeps one line per real change.</p>
     */
    private static volatile String loggedSignature;

    private Config() {
    }

    public static CullingEngine engine() {
        return engine;
    }

    public static SphereMode sphereMode() {
        return sphereMode;
    }

    public static double sphereVerticalScale() {
        return sphereVerticalScale;
    }

    public static void setSphereMode(SphereMode mode) {
        sphereMode = mode == null ? SphereMode.NEAREST_POINT : mode;
        try {
            if (SPEC.isLoaded()) {
                SPHERE_MODE.set(sphereMode.name());
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not write the sphere mode to the config", exception);
        }
        reload();
    }

    public static void saveSphereMode() {
        try {
            if (SPEC.isLoaded()) {
                SPEC.save();
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not save the sphere mode config", exception);
        }
    }

    /** Storage handler for the Sodium option page's brute-force toggle. */
    public static void saveBruteForceSwitch() {
        try {
            if (SPEC.isLoaded()) {
                SPEC.save();
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not save the brute-force switch", exception);
        }
    }

    public static int preloadLeadDistanceBlocks() {
        return preloadLeadDistanceBlocks;
    }

    public static int preloadMaxSectionsPerFrame() {
        return preloadMaxSectionsPerFrame;
    }

    public static PreloadStrategy preloadStrategy() {
        return preloadStrategy;
    }

    public static boolean preloadEnabled() {
        return preloadEnabled;
    }

    public static boolean bruteForceEnabled() {
        return bruteForceEnabled;
    }

    public static boolean lodTakeoverEnabled() {
        return lodTakeoverEnabled;
    }

    public static double lodTakeoverMinOverdraw() {
        return lodTakeoverMinOverdraw;
    }

    /** Whether the user wants vertical strategies paused while a shader pack is active. */
    public static boolean shadersPauseBrute() {
        return shadersPauseBrute;
    }

    /** True while the vertical strategies are paused because of the shader guard. */
    public static boolean verticalBandsSuspended() {
        return verticalBandsSuspended;
    }

    /**
     * Applies the shader guard. Called once per frame; only a state change does any work.
     *
     * <p>Pausing touches exactly one thing: the Y-band strategy rules. The baseline sphere, the DH
     * LOD takeover and the preloader keep their own behaviour — the preloader simply finds no
     * culling band to warm for while the guard is up, which is why it stops by itself.</p>
     */
    public static void setVerticalBandsSuspended(boolean suspended) {
        if (verticalBandsSuspended == suspended) {
            return;
        }
        verticalBandsSuspended = suspended;
        engine.setVerticalBandsSuspended(suspended);
        VerticalRenderingCulling.LOGGER.info(
                suspended
                        ? "Shader pack active: vertical strategy rules paused (baseline sphere still on)"
                        : "Shader pack inactive: vertical strategy rules resumed"
        );
    }




    /**
     * Whether any strategy is culling right now, i.e. whether a hole could appear.
     *
     * <p>Only culling strategies count: a {@code keep} band protects geometry, so it creates no
     * hole and needs no LOD takeover.</p>
     */
    public static boolean anyVerticalCullActive(double cameraY) {
        if (!enabled || !bruteForceEnabled || verticalBandsSuspended) {
            return false;
        }
        return ActiveCulling.anyCullActive(verticalBands(), cameraY);
    }

    public static boolean enabled() {
        return enabled;
    }

    /** The parsed strategy list in display order (highest priority first). */
    public static StrategyList strategies() {
        return strategies;
    }

    public static int spherePriority() {
        return spherePriority;
    }

    /** Writes the strategy list back to the config and rebuilds the engine. */
    public static void saveStrategies(StrategyList list) {
        saveLayout(list, spherePriority);
    }

    /**
     * Persists the list and the sphere rank in one go. The editor moves the sphere around in the
     * same list, so writing them separately would reload the engine twice and could briefly
     * expose a half-applied layout.
     */
    public static void saveLayout(StrategyList list, int newSpherePriority) {
        int clamped = Math.max(0, Math.min(10_000, newSpherePriority));
        try {
            if (SPEC.isLoaded()) {
                BRUTE_RULES.set(list.serialize());
                SPHERE_PRIORITY.set(clamped);
                SPEC.save();
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not save the strategy layout", exception);
        }
        reload();
    }

    /** The Sodium option page toggle; kept here so the GUI and the config file agree. */
    public static void setBruteForceEnabled(boolean value) {
        try {
            if (SPEC.isLoaded()) {
                BRUTE_ENABLED.set(value);
                SPEC.save();
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not save the brute-force switch", exception);
        }
        reload();
    }

    /** Adjusts the baseline sphere's rank from the strategy list. */
    public static void setSpherePriority(int value) {
        int clamped = Math.max(0, Math.min(10_000, value));
        try {
            if (SPEC.isLoaded()) {
                SPHERE_PRIORITY.set(clamped);
                SPEC.save();
            }
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.warn("Could not save the sphere priority", exception);
        }
        reload();
    }

    public static boolean debugShowStats() {
        try {
            return DEBUG_SHOW_STATS.get();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public static void onConfigEvent(ModConfigEvent event) {
        reload();
    }

    public static synchronized void reload() {
        try {
            enabled = ENABLED.get();
            sphereVerticalScale = SPHERE_VERTICAL_SCALE.get();
            CullingStats.setEnabled(DEBUG_SHOW_STATS.get());

            preloadEnabled = PRELOAD_ENABLED.get();
            preloadLeadDistanceBlocks = PRELOAD_LEAD_DISTANCE_BLOCKS.get();
            preloadMaxSectionsPerFrame = PRELOAD_MAX_SECTIONS_PER_FRAME.get();
            preloadStrategy = PreloadStrategy.parse(PRELOAD_STRATEGY.get());
            bruteForceEnabled = BRUTE_ENABLED.get();
            lodTakeoverEnabled = DH_LOD_TAKEOVER_ENABLED.get();
            lodTakeoverMinOverdraw = DH_LOD_TAKEOVER_OVERDRAW.get();
            shadersPauseBrute = SHADERS_PAUSE_BRUTE.get();
            spherePriority = SPHERE_PRIORITY.get();
            strategies = parseStrategies();

            if (!enabled) {
                engine = CullingEngine.disabled();
                engine.setVerticalBandsSuspended(verticalBandsSuspended);
                return;
            }

            List<CullingRule> rules = new ArrayList<>();
            SphereMode mode = sphereMode;
            try {
                mode = SphereMode.parse(SPHERE_MODE.get());
            } catch (RuntimeException exception) {
                VerticalRenderingCulling.LOGGER.warn("Could not read the sphere mode; keeping {}", mode);
            }
            sphereMode = mode;
            if (mode != SphereMode.OFF) {
                SphereCullRule.SectionTest test = mode == SphereMode.CENTER
                        ? SphereCullRule.SectionTest.CENTER
                        : SphereCullRule.SectionTest.NEAREST_POINT;
                rules.add(new SphereCullRule(
                        spherePriority,
                        sphereVerticalScale,
                        test
                ));
            }

            if (bruteForceEnabled) {
                for (StrategySpec spec : strategies.entries()) {
                    rules.add(RuleParser.toRule(spec));
                }
            }

            engine = new CullingEngine(
                    new RuleSet(rules, parseTieBreaker()),
                    FOG_GUARD_ENABLED.get() ? FOG_GUARD_BLOCKS.get() : 0
            );
            // A rebuild must not silently lift the shader guard: carry the runtime state over.
            engine.setVerticalBandsSuspended(verticalBandsSuspended);
            warnAboutIgnoredBruteRules();
            logIfChanged(rules);
        } catch (RuntimeException exception) {
            enabled = false;
            engine = CullingEngine.disabled();
            engine.setVerticalBandsSuspended(verticalBandsSuspended);
            VerticalRenderingCulling.LOGGER.error("Could not load vertical culling config", exception);
        }
    }

    /**
     * Parses the configured lines into the strategy model. A bad line is skipped with a warning
     * rather than failing the whole config, so one typo cannot switch culling off.
     */
    private static StrategyList parseStrategies() {
        List<StrategySpec> parsed = new ArrayList<>();
        int defaultPriority = BRUTE_PRIORITY.get();
        for (String line : BRUTE_RULES.get()) {
            try {
                parsed.add(StrategySpec.parse(line, defaultPriority));
            } catch (RuntimeException exception) {
                VerticalRenderingCulling.LOGGER.warn(
                        "Ignoring invalid strategy '{}': {}", line, exception.getMessage()
                );
            }
        }
        return StrategyList.of(parsed);
    }

    /**
     * Brute-force rules default to off, so a config that already lists rules can look like the
     * feature is missing. Say so out loud instead of leaving the user staring at a constant
     * {@code brute 0} on the F3 screen.
     */
    private static void warnAboutIgnoredBruteRules() {
        if (BRUTE_ENABLED.get()) {
            return;
        }
        try {
            List<? extends String> configured = BRUTE_RULES.get();
            if (configured.isEmpty()) {
                return;
            }
            VerticalRenderingCulling.LOGGER.warn(
                    "bruteForce.enabled is false: {} Y-band rule(s) are configured but ignored, "
                            + "so no vertical culling and no preloading will happen. "
                            + "Set bruteForce.enabled=true to activate them.",
                    configured.size()
            );
        } catch (RuntimeException exception) {
            VerticalRenderingCulling.LOGGER.debug("Could not inspect the brute-force rules", exception);
        }
    }

    private static void logIfChanged(List<CullingRule> rules) {
        StringBuilder ids = new StringBuilder();
        for (CullingRule rule : rules) {
            if (ids.length() > 0) {
                ids.append(", ");
            }
            ids.append(rule.id());
        }
        String signature = String.join("|",
                Boolean.toString(enabled),
                ids.toString(),
                sphereMode.name(),
                Double.toString(sphereVerticalScale),
                Boolean.toString(preloadEnabled),
                preloadStrategy.name(),
                Integer.toString(preloadLeadDistanceBlocks),
                Integer.toString(preloadMaxSectionsPerFrame)
        );
        if (signature.equals(loggedSignature)) {
            return;
        }
        loggedSignature = signature;
        VerticalRenderingCulling.LOGGER.info(
                "Vertical culling config loaded: {} active rule(s) [{}], preload {} (lead {} blocks, {} sections/frame)",
                rules.size(),
                ids.length() == 0 ? "none" : ids,
                preloadEnabled ? preloadStrategy.name() : "OFF",
                preloadLeadDistanceBlocks,
                preloadMaxSectionsPerFrame
        );
    }

    private static RuleSet.TieBreaker parseTieBreaker() {        String raw = String.valueOf(TIE_BREAKER.get()).trim().toUpperCase(Locale.ROOT);
        try {
            return RuleSet.TieBreaker.valueOf(raw);
        } catch (IllegalArgumentException exception) {
            VerticalRenderingCulling.LOGGER.warn(
                    "Unknown conflictTieBreaker '{}', using KEEP_WINS",
                    raw
            );
            return RuleSet.TieBreaker.KEEP_WINS;
        }
    }

    private static boolean validateRule(Object value) {
        return value instanceof String text && RuleParser.isValid(text);
    }

    private static boolean validateSphereMode(Object value) {
        return value instanceof String text && SphereMode.isValid(text);
    }

    private static boolean validatePreloadStrategy(Object value) {
        return value instanceof String text && PreloadStrategy.isValid(text);
    }

    /**
     * The Y-band rules the preload pass walks. Kept here so the Sodium adapter does not have
     * to reach through the engine facade on its own.
     */
    public static List<VerticalBandCullRule> verticalBands() {
        return engine.rules().verticalBands();
    }
}
