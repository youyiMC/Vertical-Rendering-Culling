package com.youyimc.verticalrenderingculling.compat.dh;

import com.seibel.distanthorizons.api.methods.events.DhApiEventRegister;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiAfterDhInitEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;

/**
 * The only class that subscribes to DH's event bus.
 *
 * <p>Kept apart from {@link DhCompat} so the probe stays free of DH types, and apart from
 * {@link DhLodTakeover} so a failed subscription cannot take the takeover logic with it.</p>
 *
 * <p>{@code DhApiAfterDhInitEvent} is a one-time event, and DH's injector fires it immediately
 * when it is registered after it already happened, so the hook works regardless of whether this
 * mod initialises before or after Distant Horizons.</p>
 *
 * <p>Deliberately does <em>not</em> install an {@code IDhApiCullingFrustum}. That override was
 * implemented once and had to be removed: {@code intersects} receives no Y for the column, so the
 * only sound box is the whole column extent, and narrowing it made DH drop entire columns as the
 * camera turned. See {@code DH-ANALYSIS.md}.</p>
 */
final class DhTakeoverHook {
    private DhTakeoverHook() {
    }

    static void register() {
        DhApiEventRegister.on(DhApiAfterDhInitEvent.class, new DhApiAfterDhInitEvent() {
            @Override
            public void afterDistantHorizonsInit(DhApiEventParam<Void> eventParam) {
                DhLodTakeover.onDhInit();
            }
        });
    }
}
