package com.youyimc.verticalrenderingculling.compat.sodium;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.config.SphereMode;
import net.caffeinemc.mods.sodium.client.gui.options.OptionFlag;
import net.caffeinemc.mods.sodium.client.gui.options.OptionImpact;
import net.caffeinemc.mods.sodium.client.gui.options.OptionImpl;
import net.caffeinemc.mods.sodium.client.gui.options.control.CyclingControl;
import net.caffeinemc.mods.sodium.client.gui.options.control.TickBoxControl;
import net.caffeinemc.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.network.chat.Component;

/**
 * Builds the Sodium option. Kept separate from the Mixin so the Mixin class stays tiny
 * and this class is only loaded when Sodium is present.
 */
public final class SodiumOptionsIntegration {
    private static final OptionStorage<SphereMode> STORAGE = new OptionStorage<>() {
        @Override
        public SphereMode getData() {
            return Config.sphereMode();
        }

        @Override
        public void save() {
            Config.saveSphereMode();
        }
    };

    private static final OptionStorage<Boolean> SWITCH_STORAGE = new OptionStorage<>() {
        @Override
        public Boolean getData() {
            return Config.bruteForceEnabled();
        }

        @Override
        public void save() {
            Config.saveBruteForceSwitch();
        }
    };

    /**
     * Storage for the button row. Its data must equal the row's value, otherwise Sodium's GUI
     * would flag the row as modified and render the label in italics with a trailing star.
     */
    private static final OptionStorage<Boolean> BUTTON_STORAGE = new OptionStorage<>() {
        @Override
        public Boolean getData() {
            return Boolean.FALSE;
        }

        @Override
        public void save() {
            // Nothing to persist: the row opens a screen.
        }
    };

    private SodiumOptionsIntegration() {
    }

    /** The Y-axis toggle, drawn as Sodium 0.6/0.7's native tick box. */
    public static OptionImpl<Boolean, Boolean> createBruteForceOption() {
        return OptionImpl.createBuilder(Boolean.class, SWITCH_STORAGE)
                .setName(Component.translatable("verticalrenderingculling.option.brute_force"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.brute_force.tooltip"))
                .setControl(option -> new TickBoxControl(option))
                .setBinding(
                        (storage, value) -> Config.setBruteForceEnabled(value),
                        storage -> Config.bruteForceEnabled()
                )
                .setImpact(OptionImpact.HIGH)
                .setFlags(OptionFlag.REQUIRES_RENDERER_UPDATE)
                .build();
    }

    /**
     * The strategy manager's entry point. The legacy GUI cannot express a button, so the value
     * is a dummy boolean and {@link OpenStrategyScreenControl} paints a button over it.
     */
    public static OptionImpl<Boolean, Boolean> createOpenStrategiesOption() {
        return OptionImpl.createBuilder(Boolean.class, BUTTON_STORAGE)
                .setName(Component.translatable("verticalrenderingculling.option.manage"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.manage.tooltip"))
                .setControl(OpenStrategyScreenControl::new)
                .setBinding((storage, value) -> {
                    // Nothing to store: the button opens a screen instead of holding a value.
                }, storage -> Boolean.FALSE)
                .setImpact(OptionImpact.HIGH)
                .build();
    }

    public static OptionImpl<SphereMode, SphereMode> createSphereModeOption() {
        return OptionImpl.createBuilder(SphereMode.class, STORAGE)
                .setName(Component.translatable("verticalrenderingculling.option.sphere_mode"))
                .setTooltip(Component.translatable("verticalrenderingculling.option.sphere_mode.tooltip"))
                .setControl(option -> new CyclingControl<>(
                        option,
                        SphereMode.class,
                        new Component[]{
                                Component.translatable("verticalrenderingculling.option.sphere_mode.off"),
                                Component.translatable("verticalrenderingculling.option.sphere_mode.nearest_point"),
                                Component.translatable("verticalrenderingculling.option.sphere_mode.center")
                        }
                ))
                .setBinding(
                        (storage, value) -> Config.setSphereMode(value),
                        storage -> Config.sphereMode()
                )
                .setImpact(OptionImpact.HIGH)
                .setFlags(OptionFlag.REQUIRES_RENDERER_UPDATE)
                .build();
    }
}
