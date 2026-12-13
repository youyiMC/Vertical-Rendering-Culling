package com.youyimc.verticalrenderingculling.compat.sodium;

import com.youyimc.verticalrenderingculling.client.gui.StrategyListScreen;
import net.caffeinemc.mods.sodium.client.gui.options.Option;
import net.caffeinemc.mods.sodium.client.gui.options.control.Control;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.caffeinemc.mods.sodium.client.util.Dim2i;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A button-shaped {@link Control} for Sodium 0.6/0.7.
 *
 * <p>The legacy options GUI has no external-button control: every row is a control with a value.
 * This one carries a dummy boolean (never read, never written) and paints a button in the row's
 * value area instead, so the strategy manager can be opened from the old menu exactly like the
 * {@code createExternalButtonOption} path does on 0.8.</p>
 */
public final class OpenStrategyScreenControl implements Control<Boolean> {
    /** Width the row reserves for the button; also the control's declared max width. */
    public static final int BUTTON_MAX_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 18;

    private final Option<Boolean> option;

    public OpenStrategyScreenControl(Option<Boolean> option) {
        this.option = option;
    }

    @Override
    public Option<Boolean> getOption() {
        return this.option;
    }

    @Override
    public ControlElement<Boolean> createElement(Dim2i dim) {
        return new Element(this.option, dim);
    }

    @Override
    public int getMaxWidth() {
        return BUTTON_MAX_WIDTH;
    }

    private static final class Element extends ControlElement<Boolean> {
        private static final int BACKGROUND = 0xFF303038;
        private static final int BACKGROUND_HOVERED = 0xFF50505A;
        private static final int BORDER = 0xFFA0A0A0;

        Element(Option<Boolean> option, Dim2i dim) {
            super(option, dim);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            super.render(graphics, mouseX, mouseY, delta);

            int x = this.dim.getLimitX() - BUTTON_MAX_WIDTH;
            int limitX = this.dim.getLimitX() - 2;
            int y = this.dim.getCenterY() - BUTTON_HEIGHT / 2;
            int limitY = y + BUTTON_HEIGHT;
            boolean inside = this.dim.containsCursor(mouseX, mouseY);

            this.drawRect(graphics, x, y, limitX, limitY, inside ? BACKGROUND_HOVERED : BACKGROUND);
            this.drawBorder(graphics, x, y, limitX, limitY, BORDER);

            Component label = this.option.getName();
            int labelX = (x + limitX - this.font.width(label)) / 2;
            this.drawString(graphics, label, labelX, y + (BUTTON_HEIGHT - 8) / 2, 0xFFFFFFFF);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double mouseX = event.x();
            double mouseY = event.y();
            int button = event.button();
            if (button == 0 && this.dim.containsCursor(mouseX, mouseY)) {
                this.playClickSound();
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new StrategyListScreen(minecraft.screen));
                return true;
            }
            return false;
        }
    }
}
