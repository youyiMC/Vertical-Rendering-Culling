package com.youyimc.verticalrenderingculling.compat.dh;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.api.methods.events.DhApiEventRegister;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;

/**
 * Makes Distant Horizons fill in the terrain this mod culls.
 *
 * <p>No picture composition is involved. DH draws its LODs at the head of
 * {@code LevelRenderer.renderSectionLayer}, i.e. <em>before</em> the vanilla chunk layer, so
 * wherever vanilla geometry is missing the LOD underneath is what the player sees. The only
 * thing that stops that from happening near the camera is DH's near clip plane, derived from
 * {@code overdrawPrevention × vanilla render distance}: LODs closer than that are clipped away
 * entirely. DH's own config comment warns that raising it "may cause holes in the world ... when
 * flying through unloaded terrain" — exactly what culling creates.</p>
 *
 * <p>So the takeover is: while a strategy is actually culling, lower DH's overdraw prevention;
 * when culling stops, restore whatever the user had. The writes go through
 * {@code IDhApiConfigValue#setValue}, which stores an in-memory override and leaves the config
 * file untouched, so {@code clearValue()} returns to the exact previous state (including
 * {@code -1}, DH's "auto" value).</p>
 */
public final class DhLodTakeover {
    private static volatile IDhApiConfigValue<Float> overdraw;

    /** True once we have written an override, so we only clear something we set. */
    private static volatile boolean applied;

    private DhLodTakeover() {
    }

    /** Whether the overdraw override is currently in place. Diagnostics only. */
    public static boolean isApplied() {
        return applied;
    }

    /** Called once, when DH reports that it has finished initialising. */
    static void onDhInit() {
        try {
            IDhApiConfigValue<Float> value = DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
            overdraw = value;
            VerticalRenderingCulling.LOGGER.info(
                    "Distant Horizons LOD takeover ready (overdraw prevention = {}, api override {})",
                    value.getValue(),
                    value.getCanBeOverrodeByApi()
            );
        } catch (Throwable throwable) {
            VerticalRenderingCulling.LOGGER.warn("Could not read the DH overdraw setting", throwable);
            overdraw = null;
        }
    }

    /**
     * Applies or lifts the override depending on whether culling is happening right now.
     *
     * <p>Called every frame; the API call only happens on a state change, so this does not
     * spam DH's config listeners.</p>
     */
    public static void update(boolean cullingActive) {
        IDhApiConfigValue<Float> value = overdraw;
        if (value == null) {
            return;
        }
        try {
            if (cullingActive) {
                apply(value);
            } else {
                release(value);
            }
        } catch (Throwable throwable) {
            VerticalRenderingCulling.LOGGER.warn("DH LOD takeover failed; disabling it", throwable);
            overdraw = null;
            applied = false;
        }
    }

    private static void apply(IDhApiConfigValue<Float> value) {
        if (applied) {
            return;
        }
        float target = (float) com.youyimc.verticalrenderingculling.config.Config.lodTakeoverMinOverdraw();
        Float current = value.getValue();
        if (current != null && current > 0.0F && current <= target) {
            // Already at least as close as we would push it; nothing to do, and nothing to undo.
            return;
        }
        if (!value.getCanBeOverrodeByApi()) {
            return;
        }
        if (value.setValue(target, VerticalRenderingCulling.MODID)) {
            applied = true;
            VerticalRenderingCulling.LOGGER.info(
                    "DH LOD takeover on: overdraw prevention {} -> {} while culling", current, target
            );
        }
    }

    private static void release(IDhApiConfigValue<Float> value) {
        if (!applied) {
            return;
        }
        if (value.clearValue()) {
            applied = false;
            VerticalRenderingCulling.LOGGER.info("DH LOD takeover off: overdraw prevention restored");
        }
    }
}
