package com.youyimc.verticalrenderingculling.mixin.sodium;

import com.google.common.collect.ImmutableList;
import com.youyimc.verticalrenderingculling.compat.sodium.SodiumOptionsIntegration;
import net.caffeinemc.mods.sodium.client.gui.options.OptionGroup;
import net.caffeinemc.mods.sodium.client.gui.options.OptionPage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Appends our options to Sodium 0.6/0.7's Performance page.
 *
 * <p>Three rows are added: the sphere mode cycle button, the Y-axis toggle and the strategy
 * manager button, mirroring what {@code Sodium08ConfigEntryPoint} registers through the 0.8
 * Config API. The strategy manager itself is generation-independent, so the old menu opens the
 * same screen.</p>
 *
 * <p>Sodium 0.8 removed this class and replaced the options GUI with its Config API; that
 * generation is handled by
 * {@link com.youyimc.verticalrenderingculling.compat.sodium.Sodium08ConfigEntryPoint}.
 * {@code @Pseudo} keeps Mixin quiet when this target is absent.</p>
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.SodiumGameOptionPages", remap = false)
public abstract class SodiumGameOptionPagesMixin {
    @Inject(method = "performance", at = @At("RETURN"), cancellable = true)
    private static void vrc$addOptions(CallbackInfoReturnable<OptionPage> cir) {
        OptionPage original = cir.getReturnValue();
        if (original == null) {
            return;
        }

        OptionGroup group = OptionGroup.createBuilder()
                .add(SodiumOptionsIntegration.createSphereModeOption())
                .add(SodiumOptionsIntegration.createBruteForceOption())
                .add(SodiumOptionsIntegration.createOpenStrategiesOption())
                .build();

        ImmutableList<OptionGroup> groups = ImmutableList.<OptionGroup>builder()
                .addAll(original.getGroups())
                .add(group)
                .build();

        cir.setReturnValue(new OptionPage(original.getName(), groups));
    }
}
