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

import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;

// PORT: upstream clothconfig2/gui/entries/DropdownBoxEntry.java — render suggestions in the 1.7.10 list clip.
final class DropdownMenu<T> extends Gui {

    private static final int OPTION_HEIGHT = 14;
    private static final int MAX_OPTIONS = 6;

    private final ValueEntry<T> entry;
    private final GuiTextField field;
    private final String initialText;
    private int offset;

    DropdownMenu(ValueEntry<T> entry, GuiTextField field) {
        this.entry = entry;
        this.field = field;
        this.initialText = field.getText();
    }

    boolean isFor(ValueEntry<?> value) {
        return entry == value;
    }

    boolean isOnControl(int x, int y) {
        return x >= field.xPosition && x < field.xPosition + field.width + 16
            && y >= field.yPosition
            && y < field.yPosition + field.height;
    }

    void blur() {
        field.setFocused(false);
    }

    private List<T> matches() {
        String input = field.getText();
        String filter = input.equals(initialText) ? ""
            : input.toLowerCase(Locale.ROOT)
                .trim();
        return entry.getChoices()
            .stream()
            .filter(
                option -> EnumChatFormatting.getTextWithoutFormattingCodes(entry.format(option))
                    .toLowerCase(Locale.ROOT)
                    .contains(filter))
            .toList();
    }

    private Bounds layout(int listTop, int listBottom, int options) {
        int fieldBottom = field.yPosition + field.height;
        int below = (listBottom - fieldBottom - 2) / OPTION_HEIGHT;
        int above = (field.yPosition - listTop - 2) / OPTION_HEIGHT;
        boolean openUp = below < Math.min(2, options) && above > below;
        int limit = Math.min(MAX_OPTIONS, Math.max(1, openUp ? above : below));
        int count = Math.min(limit, Math.max(1, options));
        int y = openUp ? field.yPosition - count * OPTION_HEIGHT - 2 : fieldBottom;
        return new Bounds(field.xPosition - 1, y, field.width + 16, count);
    }

    boolean contains(int x, int y, int listTop, int listBottom) {
        Bounds bounds = layout(listTop, listBottom, matches().size());
        return x >= bounds.x() && x < bounds.x() + bounds.width() && y >= bounds.y() && y < bounds.bottom();
    }

    void move(int amount, int listTop, int listBottom) {
        int count = matches().size();
        offset = clampOffset(offset + amount, count, layout(listTop, listBottom, count));
    }

    void draw(FontRenderer font, int mouseX, int mouseY, int listTop, int listBottom) {
        List<T> options = matches();
        Bounds bounds = layout(listTop, listBottom, options.size());
        int x = bounds.x();
        int y = bounds.y();
        int width = bounds.width();
        offset = clampOffset(offset, options.size(), bounds);
        drawRect(x, y, x + width, bounds.bottom(), 0xFFFFFFFF);
        drawRect(x + 1, y + 1, x + width - 1, bounds.bottom() - 1, 0xFF000000);
        if (options.isEmpty()) {
            String text = StatCollector.translateToLocal("text.cloth-config.dropdown.value.unknown");
            drawString(font, font.trimStringToWidth(text, width - 8), x + 4, y + 4, 0xFFFFFF);
            return;
        }
        boolean overflowing = options.size() > bounds.rows();
        int right = x + width - (overflowing ? 7 : 1);
        for (int index = 0; index < bounds.rows(); index++) {
            int optionY = y + 1 + index * OPTION_HEIGHT;
            boolean hover = mouseX > x && mouseX < right && mouseY >= optionY && mouseY < optionY + OPTION_HEIGHT;
            if (hover) {
                drawRect(x + 1, optionY, right, optionY + OPTION_HEIGHT, 0xFF383838);
            }
            String label = entry.format(options.get(offset + index));
            drawString(
                font,
                font.trimStringToWidth(label, right - x - 6),
                x + 4,
                optionY + 3,
                hover ? 0xFFFFFF : 0xA0A0A0);
        }
        if (overflowing) {
            int track = bounds.bottom() - y - 2;
            int size = Math.max(6, track * bounds.rows() / options.size());
            int thumbY = y + 1 + offset * (track - size) / (options.size() - bounds.rows());
            drawRect(right, thumbY, right + 6, thumbY + size, 0xFF808080);
        }
    }

    boolean click(int x, int y, int listTop, int listBottom) {
        List<T> options = matches();
        Bounds bounds = layout(listTop, listBottom, options.size());
        int row = (y - bounds.y() - 1) / OPTION_HEIGHT;
        if (options.isEmpty() || y <= bounds.y() || row >= bounds.rows()) {
            return false;
        }
        if (options.size() > bounds.rows() && x >= bounds.x() + bounds.width() - 7) {
            move(row < bounds.rows() / 2 ? -1 : 1, listTop, listBottom);
            return false;
        }
        int first = clampOffset(offset, options.size(), bounds);
        select(options.get(first + row));
        return true;
    }

    boolean selectFirst() {
        List<T> options = matches();
        if (options.isEmpty()) {
            return false;
        }
        select(options.get(Math.min(offset, options.size() - 1)));
        return true;
    }

    private void select(T value) {
        entry.setValue(value);
        field.setText(entry.getText());
        blur();
    }

    private static int clampOffset(int offset, int optionCount, Bounds bounds) {
        return Math.max(0, Math.min(optionCount - bounds.rows(), offset));
    }

    private record Bounds(int x, int y, int width, int rows) {

        int bottom() {
            return y + rows * OPTION_HEIGHT + 2;
        }
    }
}
