package com.youyimc.verticalrenderingculling.client.gui;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyList;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategySpec;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Right-click target: rename the strategy, or delete it outright.
 *
 * <p>Kept as a separate screen instead of a context menu because the rename needs a text field
 * anyway, and this keeps the list itself free of popup state.</p>
 */
public final class RenameStrategyScreen extends Screen {
    private final StrategyListScreen parent;
    private final StrategyList list;
    private final StrategySpec spec;
    private EditBox nameBox;

    RenameStrategyScreen(StrategyListScreen parent, StrategyList list, StrategySpec spec) {
        super(Component.translatable("verticalrenderingculling.strategy.rename"));
        this.parent = parent;
        this.list = list;
        this.spec = spec;
    }

    @Override
    protected void init() {
        this.nameBox = new EditBox(this.font, this.width / 2 - 100, 60, 200, 20,
                Component.translatable("verticalrenderingculling.strategy.name"));
        this.nameBox.setMaxLength(32);
        this.nameBox.setValue(this.spec.name());
        this.addRenderableWidget(this.nameBox);

        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.save())
                .bounds(this.width / 2 - 102, this.height - 46, 100, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("verticalrenderingculling.strategy.delete"),
                        button -> this.delete())
                .bounds(this.width / 2 + 2, this.height - 46, 100, 20)
                .build());

        this.setInitialFocus(this.nameBox);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 24, 0xFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.literal(this.spec.ruleText()), this.width / 2, 92, 0xAAAAAA);
    }

    private void save() {
        int index = indexOf(this.spec);
        StrategyList next = this.list.withRenamed(index, this.nameBox.getValue());
        Config.saveLayout(next, Config.spherePriority());
        this.minecraft.setScreen(this.parent);
    }

    private void delete() {
        int index = indexOf(this.spec);
        StrategyList next = this.list.withRemoved(index);
        Config.saveLayout(next, Config.spherePriority());
        this.minecraft.setScreen(this.parent);
    }

    private int indexOf(StrategySpec target) {
        for (int i = 0; i < this.list.size(); i++) {
            if (this.list.get(i) == target) {
                return i;
            }
        }
        return Math.max(0, this.list.entries().indexOf(target));
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
