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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;

// PORT: upstream clothconfig2/api/Modifier — use the 1.7.10 keyboard and platform Ctrl convention.
public record Modifier(short value) {

    private static final int ALT = 1;
    private static final int CONTROL = 2;
    private static final int SHIFT = 4;

    public static Modifier none() {
        return new Modifier((short) 0);
    }

    public static Modifier of(boolean alt, boolean control, boolean shift) {
        return new Modifier((short) ((alt ? ALT : 0) | (control ? CONTROL : 0) | (shift ? SHIFT : 0)));
    }

    public static Modifier current() {
        return of(
            Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU),
            GuiScreen.isCtrlKeyDown(),
            GuiScreen.isShiftKeyDown());
    }

    public boolean hasAlt() {
        return (value & ALT) != 0;
    }

    public boolean hasControl() {
        return (value & CONTROL) != 0;
    }

    public boolean hasShift() {
        return (value & SHIFT) != 0;
    }

    public static boolean isModifierKey(int code) {
        return flagForKey(code) != 0;
    }

    Modifier withoutKey(int code) {
        return new Modifier((short) (value & ~flagForKey(code)));
    }

    private static int flagForKey(int code) {
        return switch (code) {
            case Keyboard.KEY_LMENU, Keyboard.KEY_RMENU -> ALT;
            case Keyboard.KEY_LSHIFT, Keyboard.KEY_RSHIFT -> SHIFT;
            case Keyboard.KEY_LCONTROL, Keyboard.KEY_RCONTROL -> Minecraft.isRunningOnMac ? 0 : CONTROL;
            case Keyboard.KEY_LMETA, Keyboard.KEY_RMETA -> Minecraft.isRunningOnMac ? CONTROL : 0;
            default -> 0;
        };
    }
}
