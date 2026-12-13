package com.youyimc.verticalrenderingculling.client.gui;

import com.youyimc.verticalrenderingculling.config.Config;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyLayout;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyList;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategySpec;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The strategy manager: a priority-ordered list where the baseline sphere also appears.
 *
 * <p>Rows are drawn per priority group, so strategies that share a priority sit side by side in
 * one row and the arrows move the whole group. Left click edits, right click renames or
 * deletes. The sphere row has no editor; it only exists so its rank can be moved.</p>
 *
 * <p>Editing is deliberately allowed while vertical culling is switched off: the list is a
 * configuration, switching it off only stops it from being applied.</p>
 */
public final class StrategyListScreen extends Screen {
    private static final int ROW_HEIGHT = 46;
    private static final int ARROW_COLUMN = 22;

    private final Screen parent;
    private StrategyList list;
    private int spherePriority;
    private GroupList groupList;

    public StrategyListScreen(Screen parent) {
        super(Component.translatable("verticalrenderingculling.strategy.title"));
        this.parent = parent;
        this.list = Config.strategies();
        this.spherePriority = Config.spherePriority();
    }

    @Override
    protected void init() {
        // Re-read on every open: returning from an editor runs init() again, and the saved list
        // is the authoritative one by then.
        this.list = Config.strategies();
        this.spherePriority = Config.spherePriority();

        this.groupList = new GroupList();
        this.addRenderableWidget(this.groupList);

        this.addRenderableWidget(Button.builder(
                        Component.translatable("verticalrenderingculling.strategy.new"),
                        button -> this.minecraft.setScreen(new StrategyEditScreen(this, this.list, null))
                )
                .bounds(10, this.height - 28, 110, 20)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.done"),
                        button -> this.onClose()
                )
                .bounds(this.width - 110, this.height - 28, 100, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);

        Component hint = Config.bruteForceEnabled()
                ? Component.translatable("verticalrenderingculling.strategy.hint")
                : Component.translatable("verticalrenderingculling.strategy.hint.disabled");
        graphics.drawCenteredString(this.font, hint, this.width / 2, this.height - 42, 0xAAAAAA);
    }

    /** Applies a change to both the list and the sphere rank, persisting and reloading once. */
    private void apply(StrategyList newList, int newSpherePriority) {
        this.list = newList;
        this.spherePriority = newSpherePriority;
        Config.saveLayout(newList, newSpherePriority);
        this.groupList.rebuild();
    }

    private void openRename(StrategySpec spec) {
        this.minecraft.setScreen(new RenameStrategyScreen(this, this.list, spec));
    }

    private void openEditor(StrategySpec spec) {
        this.minecraft.setScreen(new StrategyEditScreen(this, this.list, spec));
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private final class GroupList extends ObjectSelectionList<GroupEntry> {
        GroupList() {
            super(StrategyListScreen.this.minecraft, StrategyListScreen.this.width,
                    StrategyListScreen.this.height - 60, 30, ROW_HEIGHT);
            this.rebuild();
        }

        void rebuild() {
            this.clearEntries();
            List<StrategyLayout.Row> rows = StrategyLayout.rows(StrategyListScreen.this.list,
                    StrategyListScreen.this.spherePriority);
            int index = 0;
            while (index < rows.size()) {
                int groupIndex = rows.get(index).groupIndex();
                int end = index;
                while (end < rows.size() && rows.get(end).groupIndex() == groupIndex) {
                    end++;
                }
                this.addEntry(new GroupEntry(groupIndex, new ArrayList<>(rows.subList(index, end))));
                index = end;
            }
        }

        @Override
        public int getRowWidth() {
            return StrategyListScreen.this.width - 40;
        }
    }

    /** One priority group: cells side by side plus the shared arrow column. */
    private final class GroupEntry extends ObjectSelectionList.Entry<GroupEntry> {
        private final int groupIndex;
        private final List<StrategyLayout.Row> cells;

        private int lastTop;
        private int lastLeft;
        private int lastWidth;
        private int lastHeight;

        GroupEntry(int groupIndex, List<StrategyLayout.Row> cells) {
            this.groupIndex = groupIndex;
            this.cells = cells;
        }

        @Override
        public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            int top = this.getContentY();
            int left = this.getContentX();
            int width = this.getContentWidth();
            int height = this.getContentHeight();
            this.lastTop = top;
            this.lastLeft = left;
            this.lastWidth = width;
            this.lastHeight = height;

            int cellArea = width - ARROW_COLUMN;
            int cellWidth = Math.max(40, cellArea / this.cells.size());

            for (int i = 0; i < this.cells.size(); i++) {
                StrategyLayout.Row row = this.cells.get(i);
                int cellLeft = left + i * cellWidth;
                boolean hovered = inside(mouseX, mouseY, cellLeft, top, cellWidth, height - 2);
                graphics.fill(cellLeft, top, cellLeft + cellWidth - 2, top + height - 2,
                        hovered ? 0x60FFFFFF : 0x40000000);

                String name = row.sphere()
                        ? Component.translatable("verticalrenderingculling.strategy.sphere").getString()
                        : displayName(row.spec());
                String detail = row.sphere()
                        ? "priority " + StrategyListScreen.this.spherePriority
                        : row.spec().ruleText();

                int textCenter = cellLeft + (cellWidth - 2) / 2;
                graphics.drawCenteredString(StrategyListScreen.this.font, name, textCenter, top + 6,
                        row.sphere() ? 0xFFD080 : 0xFFFFFF);
                graphics.drawCenteredString(StrategyListScreen.this.font,
                        StrategyListScreen.this.font.plainSubstrByWidth(detail, cellWidth - 8),
                        textCenter, top + 22, 0xAAAAAA);
            }

            int arrowLeft = left + cellArea;
            graphics.fill(arrowLeft, top, arrowLeft + ARROW_COLUMN, top + height - 2, 0x30000000);
            graphics.drawCenteredString(StrategyListScreen.this.font, "^", arrowLeft + ARROW_COLUMN / 2,
                    top + 4, canMoveUp() ? 0xFFFFFF : 0x666666);
            graphics.drawCenteredString(StrategyListScreen.this.font, "v", arrowLeft + ARROW_COLUMN / 2,
                    top + height - 16, canMoveDown() ? 0xFFFFFF : 0x666666);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double mouseX = event.x();
            double mouseY = event.y();
            int button = event.button();
            if (!inside(mouseX, mouseY, this.lastLeft, this.lastTop, this.lastWidth, this.lastHeight)) {
                return false;
            }
            int cellArea = this.lastWidth - ARROW_COLUMN;

            if (mouseX >= this.lastLeft + cellArea) {
                boolean upperHalf = mouseY < this.lastTop + this.lastHeight / 2.0;
                StrategyLayout.MoveResult result = upperHalf
                        ? StrategyLayout.moveGroupUp(StrategyListScreen.this.list,
                        StrategyListScreen.this.spherePriority, this.groupIndex)
                        : StrategyLayout.moveGroupDown(StrategyListScreen.this.list,
                        StrategyListScreen.this.spherePriority, this.groupIndex);
                apply(result.list(), result.spherePriority());
                return true;
            }

            int cellWidth = Math.max(40, cellArea / this.cells.size());
            int cellIndex = Math.min(this.cells.size() - 1, (int) ((mouseX - this.lastLeft) / cellWidth));
            StrategyLayout.Row row = this.cells.get(cellIndex);
            if (row.sphere()) {
                return true;
            }
            if (button == 1) {
                openRename(row.spec());
            } else if (button == 0) {
                openEditor(row.spec());
            }
            return true;
        }

        private boolean canMoveUp() {
            return this.groupIndex > 0;
        }

        private boolean canMoveDown() {
            return this.groupIndex < StrategyLayout.groups(StrategyListScreen.this.list,
                    StrategyListScreen.this.spherePriority).size() - 1;
        }

        @Override
        public Component getNarration() {
            StringBuilder builder = new StringBuilder();
            for (StrategyLayout.Row row : this.cells) {
                builder.append(row.sphere() ? "sphere" : displayName(row.spec())).append(' ');
            }
            return Component.literal(builder.toString().trim());
        }

        private String displayName(StrategySpec spec) {
            return spec.name().isEmpty()
                    ? Component.translatable("verticalrenderingculling.strategy.unnamed").getString()
                    : spec.name();
        }

        private boolean inside(double mouseX, double mouseY, int left, int top, int width, int height) {
            return mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height;
        }
    }
}
