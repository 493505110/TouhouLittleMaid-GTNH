/*
 * This file is part of Cloth Config.
 * Copyright (C) 2020 - 2021 shedaniel
 * Modified for Minecraft 1.7.10 and GTNH on 2026-11-22.
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigCategory;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.Modifier;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ModifierKeyCode;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.AbstractListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.MultiElementListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.NestedListListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.TextDescriptionEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.widget.ConfigSlider;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream clothconfig2/gui/ClothConfigScreen.java — use the 1.7.10 GUI, Tessellator and GL scissor.
@SideOnly(Side.CLIENT)
public class ClothConfigScreen extends GuiScreen {

    private static final ResourceLocation ATLAS = new ResourceLocation(
        "cloth-config2",
        "textures/gui/cloth_config.png");
    private static final int TAB_START = 20;
    private static final int TABS_TOP = 41;
    private static final int TABS_BOTTOM = 65;
    private static final int OUTLINE_HANDLE_WIDTH = 14;
    private static final int ROW_HEIGHT = 24;
    private static final int CELL_HEIGHT = 20;
    private static final int ERROR_COLOR = 0xFF5555;

    private final GuiScreen parent;
    private final IChatComponent title;
    private final List<ConfigCategory> categories;
    private final ResourceLocation background;
    private final boolean editable;
    private final boolean confirmSave;
    private final boolean showTabs;
    private final boolean globalized;
    private final boolean transparent;
    private final Runnable savingRunnable;
    private final Consumer<GuiScreen> afterInit;
    private final List<GuiButton> tabs = new ArrayList<>();
    private final List<EntryRow> rows = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private final List<Reference> references = new ArrayList<>();
    private boolean outlineExpanded;
    private int paneLeft;
    private int outlineScroll;
    private int category;
    private int listTop;
    private int listBottom;
    private int scrollBarX;
    private int left;
    private int right;
    private int contentBottom;
    private double scroll;
    private int scrollTarget;
    private long lastFrame;
    private int tabOffset;
    private int maxTabOffset;
    private int thumbGrab = -1;
    private GuiButton pressedRowButton;
    private GuiButton previousTab;
    private GuiButton nextTab;
    private GuiButton cancelButton;
    private GuiButton done;
    private GuiTextField search;
    private String query = "";
    private ListCell selectedCell;
    private List<String> errors = List.of();
    private ValueEntry<?> capturingKey;
    private ModifierKeyCode pendingModifier;
    private String saveError;
    private DropdownMenu<?> dropdown;

    public ClothConfigScreen(ConfigBuilder builder) {
        this.parent = builder.getParentScreen();
        this.title = builder.getTitle();
        this.categories = builder.getCategories();
        if (categories.isEmpty()) {
            throw new IllegalStateException("At least one configuration category is required");
        }
        ConfigCategory fallback = builder.getFallbackCategory();
        this.category = fallback == null ? 0 : Math.max(0, categories.indexOf(fallback));
        this.background = builder.getDefaultBackgroundTexture();
        this.editable = builder.isEditable();
        this.confirmSave = builder.doesConfirmSave();
        this.globalized = builder.isGlobalized();
        this.outlineExpanded = builder.isGlobalizedExpanded();
        this.showTabs = !globalized && (categories.size() > 1 || builder.isAlwaysShowTabs());
        this.transparent = builder.hasTransparentBackground();
        this.savingRunnable = builder.getSavingRunnable();
        this.afterInit = builder.getAfterInitConsumer();
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        pressedRowButton = null;
        thumbGrab = -1;

        int buttonWidth = Math.min(200, (width - 62) / 3);
        cancelButton = new ActionButton(width / 2 - buttonWidth - 3, height - 26, buttonWidth, 20, "", this::cancel);
        done = new ActionButton(width / 2 + 3, height - 26, buttonWidth, 20, "", this::done);
        buttonList.add(cancelButton);
        buttonList.add(done);
        setupTabs();
        layoutPane();
        lastFrame = System.nanoTime();
        afterInit.accept(this);
    }

    private void layoutPane() {
        paneLeft = globalized ? OUTLINE_HANDLE_WIDTH + (outlineExpanded ? outlineWidth() : 0) : 0;
        int margin = Math.min(40, (width - paneLeft) / 8);
        left = paneLeft + margin;
        right = width - margin;
        listTop = showTabs ? 70 : 30;
        listBottom = height - 32;
        scrollBarX = right + 4;
        int searchWidth = Math.min(500, right - left - 10);
        if (search != null) {
            search.setFocused(false);
        }
        search = new GuiTextField(fontRendererObj, (paneLeft + width - searchWidth) / 2, listTop + 12, searchWidth, 18);
        search.setMaxStringLength(128);
        search.setText(query);
        int center = (paneLeft + width) / 2;
        int buttonWidth = Math.min(cancelButton.width, (width - paneLeft - 12) / 2);
        cancelButton.xPosition = center - buttonWidth - 3;
        done.xPosition = center + 3;
        cancelButton.width = done.width = buttonWidth;
        rebuildRows();
    }

    private int outlineWidth() {
        int nameWidth = categories.stream()
            .map(ConfigCategory::getCategoryKey)
            .map(IChatComponent::getFormattedText)
            .mapToInt(fontRendererObj::getStringWidth)
            .max()
            .orElse(0);
        return Math.min(width / 4, Math.max(88, nameWidth + 20));
    }

    private void setupTabs() {
        tabs.clear();
        if (!showTabs) {
            return;
        }
        int x = TAB_START + 4;
        for (int index = 0; index < categories.size(); index++) {
            final int target = index;
            String name = categories.get(index)
                .getCategoryKey()
                .getFormattedText();
            int size = Math.min(width - 2 * TAB_START - 8, fontRendererObj.getStringWidth(name) + 8);
            tabs.add(
                new ActionButton(x, 43, size, 20, fit(name, size - 8), () -> selectCategory(target))
                    .activeWhen(() -> category != target));
            x += size + 2;
        }
        maxTabOffset = Math.max(0, x + 2 - (width - TAB_START));
        int selectedX = tabs.get(category).xPosition;
        tabOffset = Math.max(
            selectedX + tabs.get(category).width - (width - TAB_START),
            Math.min(tabOffset, selectedX - TAB_START));
        tabOffset = clamp(tabOffset, maxTabOffset);
        for (GuiButton tab : tabs) {
            tab.xPosition -= tabOffset;
        }
        previousTab = new AtlasButton(4, 44, 12, 18, 12, state -> state * 18, () -> scrollTabs(-tabOffset))
            .activeWhen(() -> tabOffset > 0);
        nextTab = new AtlasButton(
            width - 16,
            44,
            12,
            18,
            0,
            state -> state * 18,
            () -> scrollTabs(maxTabOffset - tabOffset)).activeWhen(() -> tabOffset < maxTabOffset);
    }

    private void selectCategory(int target) {
        category = target;
        selectedCell = null;
        query = "";
        search.setText(query);
        search.setFocused(false);
        scroll = scrollTarget = 0;
        rebuildRows();
    }

    private void scrollTabs(int amount) {
        int next = clamp(tabOffset + amount, maxTabOffset);
        for (GuiButton tab : tabs) {
            tab.xPosition += tabOffset - next;
        }
        tabOffset = next;
    }

    private void rebuildRows() {
        dropdown = null;
        releaseRowFocus();
        rows.clear();
        String filter = query.toLowerCase(Locale.ROOT)
            .trim();
        contentBottom = listTop + 38;
        sections.clear();
        references.clear();
        if (globalized) {
            for (ConfigCategory section : categories) {
                List<AbstractConfigListEntry<?>> entries = section.getEntries();
                if (!filter.isEmpty() && entries.stream()
                    .noneMatch(entry -> matchesTree(entry, filter))) {
                    continue;
                }
                contentBottom += 9;
                IChatComponent name = section.getCategoryKey();
                sections.add(new Section(name, contentBottom));
                references.add(new Reference(name, contentBottom, 0));
                contentBottom += 20;
                for (AbstractConfigListEntry<?> entry : entries) {
                    collect(entry, 0, filter);
                }
            }
            outlineScroll = clamp(outlineScroll, maxOutlineScroll());
        } else {
            for (AbstractConfigListEntry<?> entry : categories.get(category)
                .getEntries()) {
                collect(entry, 0, filter);
            }
        }
        if (selectedCell != null && rows.stream()
            .noneMatch(row -> selectedCell.equals(row.cell()))) {
            selectedCell = null;
        }
        scrollTarget = clamp(scrollTarget, maxScroll());
        scroll = Math.min(scroll, maxScroll());
        refreshFooter();
    }

    private void collect(AbstractConfigListEntry<?> entry, int depth, String filter) {
        collect(entry, depth, filter, null, editable);
    }

    private void collect(AbstractConfigListEntry<?> entry, int depth, String filter, ListCell cell,
        boolean parentEditable) {
        boolean matches = matchesName(entry, filter);
        boolean rowEditable = parentEditable && entry.isEditable();
        if (entry instanceof MultiElementListEntry<?>group) {
            if (matches || matchesTree(entry, filter)) {
                boolean expanded = group.isExpanded() || !matches;
                if (globalized && cell == null) {
                    references.add(new Reference(group.getFieldName(), contentBottom, depth + 1));
                }
                addRow(entry, depth, cell, expanded, rowEditable);
                if (expanded) {
                    for (AbstractConfigListEntry<?> child : group.getEntries()) {
                        collect(child, depth + 1, matches ? "" : filter, cell, rowEditable);
                    }
                }
            }
        } else if (entry instanceof AbstractListEntry<?, ?>list) {
            if (matches || matchesTree(entry, filter)) {
                boolean expanded = list.isExpanded() || !matches;
                addRow(entry, depth, cell, expanded, rowEditable);
                if (expanded) {
                    for (AbstractConfigListEntry<?> child : list.getElements()) {
                        collect(child, depth + 1, matches ? "" : filter, new ListCell(list, child), rowEditable);
                    }
                }
            }
        } else if (matches) {
            addRow(entry, depth, cell, false, rowEditable);
        }
    }

    private boolean matchesTree(AbstractConfigListEntry<?> entry, String filter) {
        if (matchesName(entry, filter)) {
            return true;
        }
        if (entry instanceof MultiElementListEntry<?>group) {
            return group.getEntries()
                .stream()
                .anyMatch(child -> matchesTree(child, filter));
        }
        return entry instanceof NestedListListEntry<?>list && list.getElements()
            .stream()
            .anyMatch(child -> matchesTree(child, filter));
    }

    private boolean matchesName(AbstractConfigListEntry<?> entry, String filter) {
        if (filter.isEmpty() || entry instanceof TextDescriptionEntry) {
            return true;
        }
        String name = entry.getFieldName()
            .getUnformattedText()
            .toLowerCase(Locale.ROOT);
        for (String word : filter.split("\\s+")) {
            if (!name.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void addRow(AbstractConfigListEntry<?> entry, int depth, ListCell cell, boolean expanded,
        boolean rowEditable) {
        int y = contentBottom;
        int x = Math.min(left + (right - left) / 4, left + 14 * depth);
        int labelRight = right;
        List<GuiButton> controls = new ArrayList<>();
        GuiTextField field = null;
        boolean compact = cell != null && cell.owner() instanceof ListEntry<?>;
        if (compact && entry instanceof ValueEntry<?>value) {
            field = createTextField(value, x, y + 1, right - x - 12, 13, rowEditable);
            field.setEnableBackgroundDrawing(false);
        } else if (entry instanceof ValueEntry<?>value) {
            int resetWidth = resetButton(
                controls,
                y,
                value.getResetButtonKey(),
                () -> rowEditable && value.canReset(),
                value::reset);
            int controlX = Math.max(x + 20, right - 150);
            int controlWidth = right - resetWidth - 2 - controlX;
            labelRight = controlX - 5;
            field = createValueControl(controls, value, controlX, y, controlWidth, rowEditable);
        } else if (entry instanceof AbstractListEntry<?, ?>list) {
            int resetWidth = resetButton(
                controls,
                y,
                list.getResetButtonKey(),
                () -> rowEditable && list.canReset(),
                list::reset);
            labelRight = right - resetWidth - 4;
            controls.add(
                new AtlasButton(
                    x - 15,
                    y + 5,
                    9,
                    9,
                    33,
                    state -> (state == 2 ? 18 : 0) + (expanded ? 9 : 0),
                    () -> toggleList(list)));
            controls.add(new AtlasButton(x - 2, y + 5, 9, 9, 42, state -> state == 2 ? 9 : 0, () -> {
                if (!list.isExpanded()) {
                    list.toggleExpanded();
                }
                selectedCell = new ListCell(list, list.insertElement());
                rebuildRows();
            }).activeWhen(() -> rowEditable));
            controls.add(new AtlasButton(x + 11, y + 5, 9, 9, 51, state -> state * 9, () -> {
                list.removeElement(selectedCell.entry());
                selectedCell = null;
                rebuildRows();
            }).activeWhen(() -> rowEditable && expanded && selectedCell != null && selectedCell.owner() == list));
            x += 24;
        } else if (entry instanceof MultiElementListEntry<?>group) {
            controls.add(
                new AtlasButton(
                    x - 15,
                    y + 5,
                    9,
                    9,
                    24,
                    state -> (state == 2 ? 18 : 0) + (expanded ? 9 : 0),
                    () -> toggleGroup(group)));
        }
        int rowHeight = compact ? CELL_HEIGHT : ROW_HEIGHT;
        rows.add(new EntryRow(entry, cell, rowEditable, compact, y, rowHeight, x, labelRight, controls, field));
        contentBottom += rowHeight;
    }

    private int resetButton(List<GuiButton> controls, int y, IChatComponent key, BooleanSupplier available,
        Runnable reset) {
        String label = key.getFormattedText();
        int size = Math.min((right - left) / 4, fontRendererObj.getStringWidth(label) + 6);
        controls.add(new ActionButton(right - size, y, size, 20, fit(label, size - 6), () -> {
            reset.run();
            rebuildRows();
        }).activeWhen(() -> editable && available.getAsBoolean()));
        return size;
    }

    private GuiTextField createValueControl(List<GuiButton> controls, ValueEntry<?> value, int x, int y, int size,
        boolean rowEditable) {
        switch (value.getControl()) {
            case TEXT -> {
                int fieldWidth = value.getChoices()
                    .isEmpty() ? size : size - 12;
                GuiTextField field = createTextField(value, x + 2, y + 1, fieldWidth - 4, 18, rowEditable);
                if (!value.getChoices()
                    .isEmpty()) {
                    controls.add(
                        new AtlasButton(
                            x + fieldWidth + 1,
                            y + 5,
                            9,
                            9,
                            33,
                            state -> (state == 2 ? 18 : 0) + (dropdown != null && dropdown.isFor(value) ? 9 : 0),
                            () -> toggleDropdown(value, field)).activeWhen(() -> rowEditable));
                }
                return field;
            }
            case CHOICE -> controls.add(new ActionButton(x, y, size, 20, fit(value.getText(), size - 6), () -> {
                value.step(isShiftKeyDown() ? -1 : 1);
                rebuildRows();
            }).activeWhen(() -> rowEditable));
            case SLIDER -> {
                ConfigSlider slider = new ConfigSlider(x, y, size, value, this::refreshFooter);
                slider.enabled = rowEditable;
                controls.add(slider);
            }
            case KEY, MODIFIER_KEY -> controls.add(
                new ActionButton(
                    x,
                    y,
                    size,
                    20,
                    fit(capturingKey == value ? tr("text.cloth-config.key.press") : value.getText(), size - 6),
                    () -> captureKey(value)).activeWhen(() -> rowEditable));
        }
        return null;
    }

    private GuiTextField createTextField(ValueEntry<?> value, int x, int y, int size, int height, boolean rowEditable) {
        GuiTextField field = new GuiTextField(fontRendererObj, x, y, Math.max(1, size), height);
        field.setMaxStringLength(
            Math.max(
                256,
                value.getText()
                    .length()));
        field.setText(value.getText());
        field.setEnabled(rowEditable);
        return field;
    }

    private void captureKey(ValueEntry<?> value) {
        capturingKey = value;
        pendingModifier = null;
        rebuildRows();
    }

    private void toggleList(AbstractListEntry<?, ?> list) {
        list.toggleExpanded();
        rebuildRows();
    }

    private void toggleGroup(MultiElementListEntry<?> group) {
        group.toggleExpanded();
        rebuildRows();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.nanoTime();
        double elapsed = Math.min((now - lastFrame) / 1e9, 0.05);
        scroll += (scrollTarget - scroll) * (1 - Math.exp(-elapsed * 21));
        lastFrame = now;
        int drawnScroll = (int) Math.round(scroll);
        ResourceLocation categoryBackground = globalized ? null
            : categories.get(category)
                .getBackground();
        ResourceLocation texture = categoryBackground == null ? background : categoryBackground;
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        if (transparent) {
            drawDefaultBackground();
            drawRect(paneLeft, listTop, width, listBottom, 0x68000000);
        } else {
            drawDirt(texture, 0, 0, width, height, 0x404040, 0);
            drawDirt(texture, paneLeft, listTop, width, listBottom, 0x202020, drawnScroll);
        }

        List<String> tooltip = drawRows(mouseX, mouseY, drawnScroll);
        drawGradientRect(paneLeft, listTop, width, listTop + 4, 0xFF000000, 0);
        drawGradientRect(paneLeft, listBottom - 4, width, listBottom, 0, 0xFF000000);
        drawScrollbar(drawnScroll);

        String heading = title.getFormattedText();
        drawCenteredString(fontRendererObj, heading, (paneLeft + width) / 2, showTabs ? 18 : 12, 0xFFFFFF);
        if (showTabs) {
            List<String> tabTooltip = drawTabs(texture, mouseX, mouseY);
            if (!tabTooltip.isEmpty()) {
                tooltip = tabTooltip;
            }
        }
        refreshFooter();
        List<String> statusTooltip = drawStatus(heading, mouseX, mouseY);
        if (!statusTooltip.isEmpty()) {
            tooltip = statusTooltip;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (globalized) {
            drawOutline(texture, mouseX, mouseY);
        }
        if (!tooltip.isEmpty()) {
            drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
        }
    }

    private List<String> drawRows(int mouseX, int mouseY, int position) {
        boolean inside = inList(mouseY);
        int localY = inside ? mouseY + position : Integer.MIN_VALUE;
        List<String> tooltip = List.of();
        beginClip(paneLeft, listTop, width, listBottom);
        GL11.glPushMatrix();
        GL11.glTranslatef(0, -position, 0);
        try {
            search.drawTextBox();
            if (query.isEmpty()) {
                drawString(
                    fontRendererObj,
                    tr("text.cloth-config.search"),
                    search.xPosition + 4,
                    search.yPosition + 5,
                    0x808080);
            }
            for (Section section : sections) {
                drawCenteredString(
                    fontRendererObj,
                    "§l" + section.name()
                        .getUnformattedText(),
                    (paneLeft + width) / 2,
                    section.y() + 3,
                    0xFFFFFF);
            }
            for (EntryRow row : rows) {
                if (row.y() + row.height() <= listTop + position || row.y() >= listBottom + position) {
                    continue;
                }
                boolean hovered = localY >= row.y() && localY < row.y() + row.height()
                    && mouseX >= left - 16
                    && mouseX < right;
                if (hovered) {
                    drawRect(left, row.y(), right, row.y() + row.height() - 4, 0x24FFFFFF);
                    tooltip = rowTooltip(row, mouseX, localY);
                }
                drawRow(row, mouseX, localY, hovered);
            }
            if (dropdown != null) {
                dropdown.draw(fontRendererObj, mouseX, localY, listTop + position, listBottom + position);
                if (dropdown.contains(mouseX, localY, listTop + position, listBottom + position)) {
                    tooltip = List.of();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        return tooltip;
    }

    private void drawRow(EntryRow row, int mouseX, int mouseY, boolean hovered) {
        AbstractConfigListEntry<?> entry = row.entry();
        int color = entry.getError()
            .isPresent() ? ERROR_COLOR : 0xFFFFFF;
        if (row.field() != null) {
            row.field()
                .setTextColor(color);
            row.field()
                .drawTextBox();
        }
        boolean selected = row.cell() != null && row.cell()
            .equals(selectedCell) && row.editable();
        if (row.compact()) {
            if (selected && row.field() != null) {
                drawRect(row.x(), row.y() + 13, row.x() + row.field().width, row.y() + 14, color | 0xFF000000);
            }
        } else {
            boolean labelHovered = hovered && mouseX >= row.x()
                && mouseX < row.labelRight()
                && (entry instanceof AbstractListEntry<?, ?> || entry instanceof MultiElementListEntry<?>);
            String label = entry.getFieldName()
                .getFormattedText();
            drawString(
                fontRendererObj,
                fit(label, row.labelRight() - row.x()),
                row.x(),
                row.y() + 6,
                labelHovered || (selected && row.cell()
                    .entry() == entry) ? 0xE6FE16 : color);
        }
        for (GuiButton control : row.controls()) {
            control.drawButton(mc, mouseX, mouseY);
        }
    }

    private List<String> rowTooltip(EntryRow row, int x, int y) {
        if (row.entry() instanceof AbstractListEntry<?, ?>) {
            for (GuiButton control : row.controls()) {
                if (within(control, x, y) && control instanceof AtlasButton icon) {
                    if (icon.u == 42) {
                        return List.of(tr("text.cloth-config.list.add"));
                    }
                    if (icon.u == 51) {
                        return List.of(tr("text.cloth-config.list.remove"));
                    }
                }
            }
        }
        AbstractConfigListEntry<?> entry = row.entry();
        List<String> tooltip = new ArrayList<>();
        if (entry instanceof NestedListListEntry<?> && row.editable()) {
            tooltip.add(tr("text.cloth-config.list.reorder"));
        }
        entry.getError()
            .ifPresent(error -> tooltip.add(error.getFormattedText()));
        tooltip.addAll(tooltipLines(entry.getTooltip()));
        if (!row.compact() && fontRendererObj.getStringWidth(
            entry.getFieldName()
                .getFormattedText())
            > row.labelRight() - row.x()) {
            tooltip.addAll(0, tooltipLines(List.of(entry.getFieldName())));
        }
        return tooltip;
    }

    private List<String> drawTabs(ResourceLocation texture, int mouseX, int mouseY) {
        boolean inside = inTabs(mouseY) && mouseX >= TAB_START && mouseX < width - TAB_START;
        if (transparent) {
            drawRect(TAB_START, TABS_TOP, width - TAB_START, TABS_BOTTOM, 0x68000000);
        } else {
            drawDirt(texture, TAB_START, TABS_TOP, width - TAB_START, TABS_BOTTOM, 0x202020, 0);
        }
        List<String> tooltip = List.of();
        beginClip(TAB_START, TABS_TOP, width - TAB_START, TABS_BOTTOM);
        try {
            for (int index = 0; index < tabs.size(); index++) {
                GuiButton tab = tabs.get(index);
                tab.drawButton(mc, inside ? mouseX : -1, mouseY);
                if (inside && within(tab, mouseX, mouseY)) {
                    tooltip = tooltipLines(
                        categories.get(index)
                            .getDescription());
                }
            }
            int shade = transparent ? 0x78000000 : 0xFF000000;
            drawGradientRect(TAB_START, TABS_TOP, width - TAB_START, TABS_TOP + 4, shade, 0);
            drawGradientRect(TAB_START, TABS_BOTTOM - 4, width - TAB_START, TABS_BOTTOM, 0, shade);
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        previousTab.drawButton(mc, mouseX, mouseY);
        nextTab.drawButton(mc, mouseX, mouseY);
        return tooltip;
    }

    private List<String> tooltipLines(List<IChatComponent> text) {
        List<String> tooltip = new ArrayList<>();
        for (IChatComponent line : text) {
            if (!line.getUnformattedText()
                .isEmpty()) {
                tooltip.addAll(fontRendererObj.listFormattedStringToWidth(line.getFormattedText(), width - 40));
            }
        }
        return tooltip;
    }

    private List<String> drawStatus(String heading, int mouseX, int mouseY) {
        String message = saveError;
        if (message == null) {
            if (!editable) {
                message = tr("text.cloth-config.not_editable");
            } else if (!errors.isEmpty()) {
                message = errors.size() == 1 ? errors.get(0) : tr("text.cloth-config.multi_error");
            }
        }
        if (message == null) {
            return List.of();
        }
        int available = (width - paneLeft - fontRendererObj.getStringWidth(heading)) / 2 - 24;
        icon(paneLeft + 10, 10, 0, 54, 3, 11);
        String visible = available > 12 ? fit(message, available) : "";
        drawString(fontRendererObj, visible, paneLeft + 18, 12, ERROR_COLOR);
        int statusRight = paneLeft + 18 + fontRendererObj.getStringWidth(visible);
        if (mouseX >= paneLeft + 9 && mouseX < statusRight && mouseY >= 9 && mouseY < 24) {
            return saveError == null && !errors.isEmpty() ? errors : List.of(message);
        }
        return List.of();
    }

    private void drawDirt(ResourceLocation texture, int x1, int y1, int x2, int y2, int color, int position) {
        mc.getTextureManager()
            .bindTexture(texture);
        GL11.glColor4f(1, 1, 1, 1);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(color);
        tessellator.addVertexWithUV(x1, y2, 0, x1 / 32.0, (y2 + position) / 32.0);
        tessellator.addVertexWithUV(x2, y2, 0, x2 / 32.0, (y2 + position) / 32.0);
        tessellator.addVertexWithUV(x2, y1, 0, x2 / 32.0, (y1 + position) / 32.0);
        tessellator.addVertexWithUV(x1, y1, 0, x1 / 32.0, (y1 + position) / 32.0);
        tessellator.draw();
    }

    private void beginClip(int x1, int y1, int x2, int y2) {
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
            x1 * scale,
            Math.max(0, mc.displayHeight - y2 * scale),
            Math.max(0, (x2 - x1) * scale),
            Math.max(0, (y2 - y1) * scale));
    }

    private void drawScrollbar(int position) {
        int maximum = maxScroll();
        if (maximum == 0) {
            return;
        }
        int size = thumbHeight();
        int y = thumbY(position, size);
        drawRect(scrollBarX, listTop, scrollBarX + 6, listBottom, 0xFF000000);
        drawRect(scrollBarX, y, scrollBarX + 6, y + size, 0xFF808080);
        drawRect(scrollBarX, y, scrollBarX + 5, y + size - 1, 0xFFC0C0C0);
    }

    private int maxScroll() {
        return Math.max(0, contentBottom - listBottom + 4);
    }

    private int thumbHeight() {
        int height = listBottom - listTop;
        return Math.min(height - 8, Math.max(32, height * height / (height + maxScroll())));
    }

    private int thumbY(int position, int size) {
        return listTop + position * (listBottom - listTop - size) / maxScroll();
    }

    private void dragScrollbar(int y) {
        int range = listBottom - listTop - thumbHeight();
        scrollTarget = clamp((int) Math.round((y - listTop - thumbGrab) * (double) maxScroll() / range), maxScroll());
        scroll = scrollTarget;
    }

    private void icon(int x, int y, int u, int v, int sizeX, int sizeY) {
        mc.getTextureManager()
            .bindTexture(ATLAS);
        GL11.glColor4f(1, 1, 1, 1);
        drawTexturedModalRect(x, y, u, v, sizeX, sizeY);
    }

    private String fit(String label, int maxWidth) {
        if (fontRendererObj.getStringWidth(label) <= maxWidth) {
            return label;
        }
        return fontRendererObj.trimStringToWidth(label, Math.max(0, maxWidth - fontRendererObj.getStringWidth("…")))
            + "…";
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (mc.currentScreen != this) {
            return;
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int position = (int) Math.round(scroll);
        if (dropdown != null && inList(y)
            && dropdown.contains(x, y + position, listTop + position, listBottom + position)) {
            dropdown.move(wheel > 0 ? -1 : 1, listTop + position, listBottom + position);
            return;
        }
        if (globalized && x < paneLeft - OUTLINE_HANDLE_WIDTH) {
            outlineScroll = clamp(outlineScroll + (wheel > 0 ? -24 : 24), maxOutlineScroll());
        } else if (inTabs(y)) {
            scrollTabs(wheel > 0 ? -16 : 16);
        } else if (inList(y)) {
            scrollTarget = clamp(scrollTarget + (wheel > 0 ? -48 : 48), maxScroll());
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (capturingKey != null) {
            saveKey(ModifierKeyCode.of(button - 100, captureModifiers()));
            return;
        }
        int position = (int) Math.round(scroll);
        int localY = inList(y) ? y + position : Integer.MIN_VALUE;
        if (dropdown != null) {
            if (button == 0 && dropdown.contains(x, localY, listTop + position, listBottom + position)) {
                if (dropdown.click(x, localY, listTop + position, listBottom + position)) {
                    dropdown = null;
                    refreshFooter();
                }
                return;
            }
            if (!dropdown.isOnControl(x, localY)) {
                dropdown = null;
            }
        }
        search.mouseClicked(x, localY, button);
        for (EntryRow row : rows) {
            if (row.field() != null && row.editable()) {
                row.field()
                    .mouseClicked(x, localY, button);
            }
        }
        if (globalized && x < paneLeft) {
            if (button == 0) {
                clickOutline(x, y);
            }
            return;
        }
        if (button == 0 && inTabs(y) && clickTabs(x, y)) {
            return;
        }
        if (button == 0 && inList(y)) {
            if (x >= scrollBarX && x < scrollBarX + 6 && maxScroll() > 0) {
                int size = thumbHeight();
                int start = thumbY(position, size);
                thumbGrab = y >= start && y < start + size ? y - start : size / 2;
                dragScrollbar(y);
                return;
            }
            clickRow(x, localY);
            return;
        }
        super.mouseClicked(x, y, button);
    }

    // PORT: upstream clothconfig2/gui/GlobalizedClothConfigScreen.java — the outline jumps within one scrollable list.
    private void drawOutline(ResourceLocation texture, int mouseX, int mouseY) {
        int divider = paneLeft - OUTLINE_HANDLE_WIDTH;
        if (transparent) {
            drawRect(0, 0, divider, height, 0x68000000);
            drawRect(divider, 0, paneLeft, height, 0x90000000);
        } else {
            drawDirt(texture, 0, 0, divider, height, 0x202020, outlineScroll);
            drawDirt(texture, divider, 0, paneLeft, height, 0x444444, 0);
        }
        drawRect(paneLeft - 1, 0, paneLeft, height, 0x50000000);
        if (outlineExpanded) {
            beginClip(0, 0, divider, height);
            try {
                int y = 4 - outlineScroll;
                for (Reference reference : references) {
                    int x = 4 + 8 * reference.depth();
                    if (y + outlineRowHeight() > 0 && y < height) {
                        boolean hover = mouseX >= x && mouseX < divider
                            && mouseY >= y
                            && mouseY < y + outlineRowHeight();
                        String label = "- " + reference.name()
                            .getFormattedText();
                        drawString(fontRendererObj, fit(label, divider - x - 3), x, y, hover ? 0xFFE208 : 0xFFFFFF);
                    }
                    y += outlineRowHeight();
                }
            } finally {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
        }
        drawCenteredString(
            fontRendererObj,
            outlineExpanded ? "<" : ">",
            divider + OUTLINE_HANDLE_WIDTH / 2,
            height / 2,
            mouseX >= divider && mouseX < paneLeft ? 0xFFFFA0 : 0xFFFFFF);
    }

    private void clickOutline(int x, int y) {
        int divider = paneLeft - OUTLINE_HANDLE_WIDTH;
        if (x >= divider) {
            outlineExpanded = !outlineExpanded;
            layoutPane();
        } else {
            int relativeY = y - 4 + outlineScroll;
            int index = relativeY / outlineRowHeight();
            if (relativeY < 0 || index >= references.size()) {
                return;
            }
            scrollTarget = clamp(
                references.get(index)
                    .y() - listTop
                    - 4,
                maxScroll());
        }
        done.func_146113_a(mc.getSoundHandler());
    }

    private int maxOutlineScroll() {
        return Math.max(0, references.size() * outlineRowHeight() + 8 - height);
    }

    private int outlineRowHeight() {
        return fontRendererObj.FONT_HEIGHT + 3;
    }

    private boolean clickTabs(int x, int y) {
        if (x < TAB_START) {
            return click(previousTab, x, y);
        }
        if (x >= width - TAB_START) {
            return click(nextTab, x, y);
        }
        for (GuiButton tab : tabs) {
            if (click(tab, x, y)) {
                return true;
            }
        }
        return false;
    }

    private void clickRow(int x, int y) {
        for (EntryRow row : rows) {
            if (y < row.y() || y >= row.y() + row.height()) {
                continue;
            }
            for (GuiButton control : row.controls()) {
                if (click(control, x, y)) {
                    return;
                }
            }
            if (row.cell() != null && row.editable() && x >= row.x() && x < right) {
                selectedCell = row.cell();
            }
            if (x >= row.x() - 15 && x < row.labelRight() && y < row.y() + 20) {
                if (row.entry() instanceof AbstractListEntry<?, ?>list) {
                    toggleList(list);
                } else if (row.entry() instanceof MultiElementListEntry<?>group) {
                    toggleGroup(group);
                }
            }
            return;
        }
    }

    private boolean click(GuiButton button, int x, int y) {
        if (button instanceof ActionButton action) {
            return action.press(x, y);
        }
        if (!button.mousePressed(mc, x, y)) {
            return false;
        }
        button.func_146113_a(mc.getSoundHandler());
        pressedRowButton = button;
        return true;
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long timeSinceClick) {
        if (button == 0 && thumbGrab >= 0) {
            dragScrollbar(y);
        }
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0) {
            thumbGrab = -1;
            if (pressedRowButton != null) {
                pressedRowButton.mouseReleased(x, y + (int) Math.round(scroll));
                pressedRowButton = null;
            }
        }
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button instanceof ActionButton action) {
            action.run();
        } else {
            super.actionPerformed(button);
        }
    }

    @Override
    public void handleKeyboardInput() {
        if (capturingKey != null && !Keyboard.getEventKeyState()) {
            releaseModifier(Keyboard.getEventKey());
        }
        super.handleKeyboardInput();
    }

    @Override
    protected void keyTyped(char character, int code) {
        if (capturingKey != null) {
            captureKeyboard(code, captureModifiers());
            return;
        }
        if (dropdown != null) {
            if (code == Keyboard.KEY_ESCAPE) {
                dropdown.blur();
                dropdown = null;
                return;
            }
            if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
                if (dropdown.selectFirst()) {
                    dropdown = null;
                    refreshFooter();
                }
                return;
            }
        }
        if (code == Keyboard.KEY_ESCAPE) {
            cancel();
            return;
        }
        if ((code == Keyboard.KEY_UP || code == Keyboard.KEY_DOWN) && Modifier.current()
            .hasAlt()
            && selectedCell != null
            && selectedCell.owner() instanceof NestedListListEntry<?>list
            && rows.stream()
                .anyMatch(row -> row.editable() && selectedCell.equals(row.cell()))) {
            if (list.moveElement(selectedCell.entry(), code == Keyboard.KEY_UP ? -1 : 1)) {
                rebuildRows();
            }
            return;
        }
        if (search.textboxKeyTyped(character, code)) {
            String text = search.getText();
            if (!query.equals(text)) {
                query = text;
                scroll = scrollTarget = 0;
                rebuildRows();
            }
            return;
        }
        for (EntryRow row : rows) {
            if (row.field() != null && row.field()
                .textboxKeyTyped(character, code) && row.entry() instanceof ValueEntry<?>value) {
                value.setText(
                    row.field()
                        .getText());
                refreshFooter();
                return;
            }
        }
        if (code == Keyboard.KEY_NEXT || code == Keyboard.KEY_PRIOR) {
            int page = listBottom - listTop - ROW_HEIGHT;
            scrollTarget = clamp(scrollTarget + (code == Keyboard.KEY_NEXT ? page : -page), maxScroll());
        }
    }

    private Modifier captureModifiers() {
        return capturingKey.getControl() == ValueEntry.Control.MODIFIER_KEY ? Modifier.current() : Modifier.none();
    }

    private void captureKeyboard(int code, Modifier modifiers) {
        ModifierKeyCode input = ModifierKeyCode.of(code == Keyboard.KEY_ESCAPE ? 0 : code, modifiers);
        if (capturingKey.getControl() == ValueEntry.Control.MODIFIER_KEY && Modifier.isModifierKey(code)) {
            pendingModifier = input;
        } else {
            saveKey(input);
        }
    }

    private void releaseModifier(int code) {
        if (pendingModifier != null && pendingModifier.keyCode() == code) {
            saveKey(pendingModifier);
        }
    }

    private void saveKey(ModifierKeyCode input) {
        capturingKey.captureKey(input);
        capturingKey = null;
        pendingModifier = null;
        rebuildRows();
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
        for (EntryRow row : rows) {
            if (row.field() != null) {
                row.field()
                    .updateCursorCounter();
            }
        }
    }

    @Override
    public void onGuiClosed() {
        capturingKey = null;
        pendingModifier = null;
        if (search != null) {
            search.setFocused(false);
        }
        releaseRowFocus();
        Keyboard.enableRepeatEvents(false);
    }

    private void releaseRowFocus() {
        for (EntryRow row : rows) {
            if (row.field() != null) {
                row.field()
                    .setFocused(false);
            }
        }
    }

    private boolean inList(int y) {
        return y >= listTop && y < listBottom;
    }

    private boolean inTabs(int y) {
        return showTabs && y >= TABS_TOP && y < TABS_BOTTOM;
    }

    private static boolean within(GuiButton button, int x, int y) {
        return x >= button.xPosition && x < button.xPosition + button.width
            && y >= button.yPosition
            && y < button.yPosition + button.height;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    private List<AbstractConfigListEntry<?>> allEntries() {
        return categories.stream()
            .flatMap(
                tab -> tab.getEntries()
                    .stream())
            .toList();
    }

    private void refreshFooter() {
        List<AbstractConfigListEntry<?>> entries = allEntries();
        errors = entries.stream()
            .flatMap(
                entry -> entry.getError()
                    .stream())
            .map(IChatComponent::getUnformattedText)
            .toList();
        boolean edited = editable && entries.stream()
            .anyMatch(AbstractConfigListEntry::isEdited);
        cancelButton.displayString = fit(
            tr(edited ? "text.cloth-config.cancel_discard" : "gui.cancel"),
            cancelButton.width - 6);
        done.enabled = !editable || (edited && errors.isEmpty());
        done.displayString = fit(
            tr(
                !editable ? "gui.done"
                    : errors.isEmpty() ? "text.cloth-config.save_and_done" : "text.cloth-config.error_cannot_save"),
            done.width - 6);
    }

    private record Section(IChatComponent name, int y) {}

    private record Reference(IChatComponent name, int y, int depth) {}

    private record ListCell(AbstractListEntry<?, ?> owner, AbstractConfigListEntry<?> entry) {}

    private record EntryRow(AbstractConfigListEntry<?> entry, ListCell cell, boolean editable, boolean compact, int y,
        int height, int x, int labelRight, List<GuiButton> controls, GuiTextField field) {}

    private class ActionButton extends GuiButton {

        private final Runnable action;
        private BooleanSupplier available = () -> true;

        ActionButton(int x, int y, int width, int height, String label, Runnable action) {
            super(-1, x, y, width, height, label);
            this.action = action;
        }

        ActionButton activeWhen(BooleanSupplier available) {
            this.available = available;
            return this;
        }

        void run() {
            action.run();
        }

        boolean press(int x, int y) {
            if (!mousePressed(mc, x, y)) {
                return false;
            }
            func_146113_a(mc.getSoundHandler());
            run();
            return true;
        }

        @Override
        public boolean mousePressed(Minecraft minecraft, int x, int y) {
            return available.getAsBoolean() && super.mousePressed(minecraft, x, y);
        }

        @Override
        public void drawButton(Minecraft minecraft, int x, int y) {
            boolean active = enabled;
            enabled = active && available.getAsBoolean();
            super.drawButton(minecraft, x, y);
            enabled = active;
        }

        boolean isAvailable() {
            return enabled && available.getAsBoolean();
        }
    }

    private final class AtlasButton extends ActionButton {

        private final int u;
        private final IntUnaryOperator getV;

        AtlasButton(int x, int y, int width, int height, int u, IntUnaryOperator getV, Runnable action) {
            super(x, y, width, height, "", action);
            this.u = u;
            this.getV = getV;
        }

        @Override
        public void drawButton(Minecraft minecraft, int x, int y) {
            int state = !isAvailable() ? 0 : within(this, x, y) ? 2 : 1;
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            icon(xPosition, yPosition, u, getV.applyAsInt(state), width, height);
            GL11.glDisable(GL11.GL_BLEND);
        }
    }

    private void toggleDropdown(ValueEntry<?> entry, GuiTextField field) {
        if (dropdown != null && dropdown.isFor(entry)) {
            dropdown = null;
            return;
        }
        dropdown = new DropdownMenu<>(entry, field);
        field.setFocused(true);
        field.setCursorPositionEnd();
        field.setSelectionPos(0);
    }

    private void done() {
        List<AbstractConfigListEntry<?>> entries = allEntries();
        if (!editable || entries.stream()
            .noneMatch(AbstractConfigListEntry::isEdited)) {
            close();
        } else if (entries.stream()
            .noneMatch(
                entry -> entry.getError()
                    .isPresent())) {
                        if (entries.stream()
                            .anyMatch(AbstractConfigListEntry::requiresRestart)) {
                            prompt(
                                "text.cloth-config.restart_required",
                                "text.cloth-config.restart_required_sub",
                                "text.cloth-config.save_and_done",
                                () -> save(entries));
                        } else {
                            save(entries);
                        }
                    }
    }

    private void cancel() {
        if (editable && confirmSave
            && allEntries().stream()
                .anyMatch(AbstractConfigListEntry::isEdited)) {
            prompt(
                "text.cloth-config.quit_config",
                "text.cloth-config.quit_config_sure",
                "text.cloth-config.cancel_discard",
                this::close);
        } else {
            close();
        }
    }

    private void prompt(String titleKey, String messageKey, String acceptKey, Runnable accept) {
        mc.displayGuiScreen(new GuiYesNo((answer, id) -> {
            if (answer) {
                accept.run();
            } else {
                mc.displayGuiScreen(this);
            }
        }, tr(titleKey), tr(messageKey), tr(acceptKey), tr("gui.cancel"), 0) {

            @Override
            protected void keyTyped(char character, int code) {
                if (code == Keyboard.KEY_ESCAPE) {
                    mc.displayGuiScreen(ClothConfigScreen.this);
                }
            }
        });
    }

    private void save(List<AbstractConfigListEntry<?>> entries) {
        try {
            entries.forEach(AbstractConfigListEntry::save);
            if (savingRunnable != null) {
                savingRunnable.run();
            }
        } catch (RuntimeException e) {
            AbstractConfigListEntry.rollbackSaves(entries, e);
            TouhouLittleMaid.LOGGER.error("Failed to save Cloth Config settings", e);
            saveError = tr("text.cloth-config.error_cannot_save");
            if (mc.currentScreen != this) {
                mc.displayGuiScreen(this);
            }
            return;
        }
        close();
    }

    private void close() {
        mc.displayGuiScreen(parent);
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }
}
