package com.youyimc.verticalrenderingculling;

import com.mojang.logging.LogUtils;
import com.youyimc.verticalrenderingculling.client.ClientEvents;
import com.youyimc.verticalrenderingculling.compat.dh.DhCompat;
import com.youyimc.verticalrenderingculling.compat.sodium.SodiumCompat;
import com.youyimc.verticalrenderingculling.compat.shaders.ShadersCompat;
import com.youyimc.verticalrenderingculling.config.Config;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Client-only entry point.
 *
 * <p>All culling work happens on the client. The mod deliberately has no server-side
 * behaviour, so a dedicated server never needs to install it.</p>
 */
@Mod(value = VerticalRenderingCulling.MODID, dist = Dist.CLIENT)
public final class VerticalRenderingCulling {
    public static final String MODID = "verticalrenderingculling";
    public static final Logger LOGGER = LogUtils.getLogger();

    public VerticalRenderingCulling(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(Config::onConfigEvent);
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Game-bus listeners: per-frame counter rotation, the F3 readout, and the DH takeover.
        NeoForge.EVENT_BUS.addListener(ClientEvents::onFrame);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onDebugText);
        // The shader guard must run before the takeover so it sees this frame's state.
        NeoForge.EVENT_BUS.addListener(ClientEvents::onFrameShaderGuard);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onFrameTakeover);

        // Distant Horizons is optional; this only loads its classes when the API is present.
        DhCompat.registerTakeover();

        LOGGER.info(
                "Sodium compatibility: {} (version {})",
                SodiumCompat.describe(),
                SodiumCompat.version()
        );
        LOGGER.info(
                "Iris: {}; shader guard {}",
                ShadersCompat.describe(),
                Config.shadersPauseBrute() ? "enabled" : "disabled"
        );
    }
}
