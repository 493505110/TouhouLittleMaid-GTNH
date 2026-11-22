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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.widget;

import net.minecraft.client.Minecraft;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;

import cpw.mods.fml.client.config.GuiSlider;

// PORT: upstream clothconfig2/gui/entries/IntegerSliderEntry.java — use the Forge 1.7.10 slider.
// The delegate only moves a 0..1 thumb. ValueEntry retains exact integer or long bounds.
public final class ConfigSlider extends GuiSlider {

    public static final int ID = -1;

    private final ValueEntry<?> entry;
    private final Runnable onChange;

    public ConfigSlider(int x, int y, int width, ValueEntry<?> entry, Runnable onChange) {
        super(ID, x, y, width, 20, "", "", 0, 1, Math.max(0, Math.min(1, entry.getSliderPosition())), true, false);
        this.entry = entry;
        this.onChange = onChange;
        displayString = "Value: " + entry.getText();
        drawString = false;
    }

    @Override
    public void drawButton(Minecraft minecraft, int mouseX, int mouseY) {
        super.drawButton(minecraft, mouseX, mouseY);
        displayString = "Value: " + entry.getText();
    }

    @Override
    public void updateSlider() {
        super.updateSlider();
        if (entry != null) {
            entry.setSliderPosition(Math.max(0, Math.min(1, sliderValue)));
            displayString = "Value: " + entry.getText();
            onChange.run();
        }
    }
}
