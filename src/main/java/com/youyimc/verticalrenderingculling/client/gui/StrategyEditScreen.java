package com.youyimc.verticalrenderingculling.client.gui;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyList;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategySpec;
import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Editor for one strategy: trigger condition, action, target band, plus a display name.
 *
 * <p>The trigger and the target each have a comparison cycle button and a numeric field. The
 * numbers are validated on save and clamped to the range the spec exposes, so a typo cannot
 * produce a strategy that culls everything.</p>
 */
public final class StrategyEditScreen extends Screen {
    private static final YTrigger.Comparison[] COMPARISONS = {
            YTrigger.Comparison.LT,
            YTrigger.Comparison.LE,
            YTrigger.Comparison.EQ,
            YTrigger.Comparison.GE,
            YTrigger.Comparison.GT
    };

    private final StrategyListScreen parent;
    private final StrategyList list;
    private final StrategySpec existing;

    private YTrigger.Comparison triggerComparison;
    private StrategyAction action;
    private YTrigger.Comparison targetComparison;

    private EditBox nameBox;
    private EditBox triggerValueBox;
    private EditBox targetValueBox;

    StrategyEditScreen(StrategyListScreen parent, StrategyList list, StrategySpec existing) {
        super(Component.translatable(existing == null
                ? "verticalrenderingculling.strategy.edit.create"
                : "verticalrenderingculling.strategy.edit"));
        this.parent = parent;
        this.list = list;
        this.existing = existing;
        this.triggerComparison = existing == null ? YTrigger.Comparison.GE : existing.triggerComparison();
        this.action = existing == null ? StrategyAction.CULL : existing.action();
        this.targetComparison = existing == null ? YTrigger.Comparison.LT : existing.targetComparison();
    }

    @Override
    protected void init() {
        int labelX = this.width / 2 - 155;
        int fieldX = this.width / 2 - 40;

        this.nameBox = new EditBox(this.font, fieldX, 48, 120, 18,
                Component.translatable("verticalrenderingculling.strategy.name"));
        this.nameBox.setMaxLength(32);
        this.nameBox.setValue(this.existing == null ? "" : this.existing.name());
        this.addRenderableWidget(this.nameBox);

        this.addRenderableWidget(Button.builder(
                        Component.literal(StrategySpec.token(this.triggerComparison)),
                        button -> {
                            this.triggerComparison = nextComparison(this.triggerComparison);
                            button.setMessage(Component.literal(StrategySpec.token(this.triggerComparison)));
                        })
                .bounds(fieldX, 74, 40, 18)
                .build());

        this.triggerValueBox = new EditBox(this.font, fieldX + 44, 74, 76, 18,
                Component.translatable("verticalrenderingculling.strategy.trigger"));
        this.triggerValueBox.setMaxLength(8);
        this.triggerValueBox.setValue(formatY(this.existing == null ? 16 : this.existing.triggerValue()));
        this.addRenderableWidget(this.triggerValueBox);

        this.addRenderableWidget(Button.builder(actionName(this.action), button -> {
                    this.action = this.action == StrategyAction.CULL ? StrategyAction.KEEP : StrategyAction.CULL;
                    button.setMessage(actionName(this.action));
                })
                .bounds(fieldX, 100, 120, 18)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.literal(StrategySpec.token(this.targetComparison)),
                        button -> {
                            this.targetComparison = nextComparison(this.targetComparison);
                            button.setMessage(Component.literal(StrategySpec.token(this.targetComparison)));
                        })
                .bounds(fieldX, 126, 40, 18)
                .build());

        this.targetValueBox = new EditBox(this.font, fieldX + 44, 126, 76, 18,
                Component.translatable("verticalrenderingculling.strategy.target"));
        this.targetValueBox.setMaxLength(8);
        this.targetValueBox.setValue(formatY(this.existing == null ? 0 : this.existing.targetValue()));
        this.addRenderableWidget(this.targetValueBox);

        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.save())
                .bounds(this.width / 2 - 102, this.height - 46, 100, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> this.onClose())
                .bounds(this.width / 2 + 2, this.height - 46, 100, 20)
                .build());

        this.setInitialFocus(this.nameBox);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);

        int labelX = this.width / 2 - 155;
        graphics.drawString(this.font, Component.translatable("verticalrenderingculling.strategy.name"),
                labelX, 53, 0xAAAAAA);
        graphics.drawString(this.font, Component.translatable("verticalrenderingculling.strategy.trigger"),
                labelX, 79, 0xAAAAAA);
        graphics.drawString(this.font, Component.translatable("verticalrenderingculling.strategy.action"),
                labelX, 105, 0xAAAAAA);
        graphics.drawString(this.font, Component.translatable("verticalrenderingculling.strategy.target"),
                labelX, 131, 0xAAAAAA);
        graphics.drawString(this.font, Component.translatable("verticalrenderingculling.strategy.edit.hint"),
                labelX, 158, 0x808080);
    }

    private void save() {
        double triggerValue = clampY(parse(triggerValueBox.getValue(), 16));
        double targetValue = clampY(parse(targetValueBox.getValue(), 0));
        int priority = existing == null ? list.priorityForNewEntry() : existing.priority();

        StrategySpec spec = StrategySpec.of(
                priority,
                nameBox.getValue(),
                triggerComparison,
                triggerValue,
                action,
                targetComparison,
                targetValue
        );

        StrategyList next = existing == null ? list.withAdded(spec) : list.withReplaced(indexOf(existing), spec);
        Config.saveLayout(next, Config.spherePriority());
        this.minecraft.setScreen(parent);
    }

    private int indexOf(StrategySpec spec) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == spec) {
                return i;
            }
        }
        return Math.max(0, list.entries().indexOf(spec));
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static YTrigger.Comparison nextComparison(YTrigger.Comparison current) {
        for (int i = 0; i < COMPARISONS.length; i++) {
            if (COMPARISONS[i] == current) {
                return COMPARISONS[(i + 1) % COMPARISONS.length];
            }
        }
        return COMPARISONS[0];
    }

    private static Component actionName(StrategyAction action) {
        return Component.translatable(action.translationKey());
    }

    private static double parse(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static double clampY(double value) {
        return Math.max(StrategySpec.MIN_EDITABLE_Y, Math.min(StrategySpec.MAX_EDITABLE_Y, value));
    }

    private static String formatY(double value) {
        return StrategySpec.format(value);
    }
}
