package com.youyimc.verticalrenderingculling.compat.sodium;

import com.youyimc.verticalrenderingculling.VerticalRenderingCulling;
import com.youyimc.verticalrenderingculling.client.gui.StrategyListScreen;
import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.config.SphereMode;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge;
import net.caffeinemc.mods.sodium.api.config.option.OptionFlag;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ModOptionsBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Sodium 0.8+ config entry point.
 *
 * <p>This class is only loaded by Sodium 0.8's annotation scanner. On 0.6/0.7 the API
 * types do not exist, so the class is never touched; the legacy Mixin handles the menu
 * instead.</p>
 */
@ConfigEntryPointForge(VerticalRenderingCulling.MODID)
public final class Sodium08ConfigEntryPoint implements ConfigEntryPoint {
    private static final ResourceLocation SPHERE_MODE_ID =
            ResourceLocation.parse(VerticalRenderingCulling.MODID + ":sphere_mode");
    private static final ResourceLocation BRUTE_ENABLED_ID =
            ResourceLocation.parse(VerticalRenderingCulling.MODID + ":brute_force_enabled");
    private static final ResourceLocation MANAGE_STRATEGIES_ID =
            ResourceLocation.parse(VerticalRenderingCulling.MODID + ":manage_strategies");

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        ModOptionsBuilder mod = builder.registerOwnModOptions()
                .setName("Vertical Rendering Culling");

        OptionPageBuilder page = builder.createOptionPage()
                .setName(Component.translatable("verticalrenderingculling.option.page"));

        OptionGroupBuilder group = builder.createOptionGroup()
                .setName(Component.translatable("verticalrenderingculling.option.group"));

        group.addOption(builder.createEnumOption(SPHERE_MODE_ID, SphereMode.class)
                .setName(Component.translatable("verticalrenderingculling.option.sphere_mode"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.sphere_mode.tooltip"))
                .setDefaultValue(SphereMode.NEAREST_POINT)
                .setElementNameProvider(Sodium08ConfigEntryPoint::modeName)
                .setBinding(Config::setSphereMode, Config::sphereMode)
                .setStorageHandler(Config::saveSphereMode)
                .setImpact(OptionImpact.HIGH)
                .setFlags(OptionFlag.REQUIRES_RENDERER_UPDATE));

        group.addOption(builder.createBooleanOption(BRUTE_ENABLED_ID)
                .setName(Component.translatable("verticalrenderingculling.option.brute_force"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.brute_force.tooltip"))
                .setDefaultValue(false)
                .setBinding(Config::setBruteForceEnabled, Config::bruteForceEnabled)
                .setStorageHandler(Config::saveBruteForceSwitch)
                .setImpact(OptionImpact.HIGH)
                .setFlags(OptionFlag.REQUIRES_RENDERER_UPDATE));

        // The strategy editor needs its own screen; Sodium only needs to know how to open it.
        group.addOption(builder.createExternalButtonOption(MANAGE_STRATEGIES_ID)
                .setName(Component.translatable("verticalrenderingculling.option.manage"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.manage.tooltip"))
                .setScreenConsumer(screen -> Minecraft.getInstance().setScreen(new StrategyListScreen(screen))));

        page.addOptionGroup(group);
        mod.addPage(page);
    }

    private static Component modeName(SphereMode mode) {
        return switch (mode) {
            case OFF -> Component.translatable("verticalrenderingculling.option.sphere_mode.off");
            case NEAREST_POINT ->
                    Component.translatable("verticalrenderingculling.option.sphere_mode.nearest_point");
            case CENTER -> Component.translatable("verticalrenderingculling.option.sphere_mode.center");
        };
    }
}
