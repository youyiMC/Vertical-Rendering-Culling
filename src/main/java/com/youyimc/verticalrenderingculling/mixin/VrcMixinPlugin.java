package com.youyimc.verticalrenderingculling.mixin;

import com.youyimc.verticalrenderingculling.compat.sodium.SodiumCompat;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Selects the adapter that matches the installed Sodium.
 *
 * <p>0.6/0.7: old {@code SodiumGameOptionPages} menu + shared visibility hook.</p>
 * <p>0.8+: {@code ConfigEntryPoint} annotation + shared visibility hook.</p>
 *
 * <p>The chunk-manager adapters are additionally gated on the Sodium class they reference,
 * because the manager was rewritten between generations: 0.6/0.7 schedule builds through
 * {@code ChunkUpdateType}, 0.8+ through {@code TaskQueueType}/{@code ChunkUpdateTypes}.
 * Applying the wrong adapter does not merely fail to inject — it throws at attach time and
 * aborts the world load, so the class check is the real safety net.</p>
 */
public final class VrcMixinPlugin implements IMixinConfigPlugin {
    private static final String LEGACY_UPDATE_TYPE =
            "net/caffeinemc/mods/sodium/client/render/chunk/ChunkUpdateType";
    private static final String MODERN_QUEUE_TYPE =
            "net/caffeinemc/mods/sodium/client/render/chunk/TaskQueueType";

    private SodiumCompat.Flavor flavor = SodiumCompat.Flavor.NONE;

    /** Mixin classes whose decision has already been logged. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    @Override
    public void onLoad(String mixinPackage) {
        // Resource lookup is safe this early; ModList may not be populated yet.
        flavor = SodiumCompat.flavor();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("SodiumGameOptionPagesMixin")) {
            return report(mixinClassName, flavor == SodiumCompat.Flavor.LEGACY_06_07);
        }
        if (mixinClassName.endsWith("SodiumOcclusionCullerMixin")) {
            return report(mixinClassName, flavor != SodiumCompat.Flavor.NONE);
        }
        if (mixinClassName.endsWith("Sodium08RenderSectionManagerMixin")) {
            return report(mixinClassName, modernAdapter());
        }
        if (mixinClassName.endsWith("SodiumRenderSectionManagerMixin")) {
            return report(mixinClassName, legacyAdapter());
        }
        return false;
    }

    /**
     * Logs the decision once per mixin so a user can tell from the log which adapter set is
     * actually live. {@code shouldApplyMixin} runs for every target class, hence the guard.
     */
    private boolean report(String mixinClassName, boolean apply) {
        if (reported.add(mixinClassName)) {
            // SLF4J directly: the mod's own logger would pull the @Mod class in during the
            // earliest mixin phase, which is both unnecessary and harder to reason about.
            LoggerFactory.getLogger("verticalrenderingculling").info(
                    "Sodium {}: {} {}",
                    SodiumCompat.describe(),
                    apply ? "installing" : "skipping",
                    mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1)
            );
        }
        return apply;
    }

    /**
     * The preload adapters reference different Sodium classes with the same names, so exactly
     * one of them may be installed. The generation decides which; the class check only
     * corroborates it, so a Sodium line that ships without either vocabulary leaves preloading
     * off instead of aborting the world load at mixin attach time.
     */
    private boolean legacyAdapter() {
        return SodiumCompat.useLegacyChunkAdapter(
                SodiumCompat.hasClass(LEGACY_UPDATE_TYPE),
                SodiumCompat.hasClass(MODERN_QUEUE_TYPE)
        );
    }

    private boolean modernAdapter() {
        return SodiumCompat.useModernChunkAdapter(
                SodiumCompat.hasClass(LEGACY_UPDATE_TYPE),
                SodiumCompat.hasClass(MODERN_QUEUE_TYPE)
        );
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
