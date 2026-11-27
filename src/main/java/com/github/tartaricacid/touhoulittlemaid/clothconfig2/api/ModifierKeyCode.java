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

import java.util.Objects;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

// PORT: upstream clothconfig2/api/ModifierKeyCode — use Minecraft's signed key codes and immutable drafts.
public record ModifierKeyCode(int keyCode, Modifier modifier) {

    public ModifierKeyCode {
        modifier = keyCode == 0 ? Modifier.none()
            : Objects.requireNonNull(modifier)
                .withoutKey(keyCode);
    }

    public static ModifierKeyCode of(int keyCode, Modifier modifier) {
        return new ModifierKeyCode(keyCode, modifier);
    }

    public boolean matches(int code, Modifier activeModifiers) {
        return keyCode != 0 && keyCode == code && modifier.equals(activeModifiers.withoutKey(code));
    }

    public boolean matchesKey(int code) {
        return code > 0 && matches(code, Modifier.current());
    }

    public boolean matchesMouse(int button) {
        return button >= 0 && button < 100 && matches(button - 100, Modifier.current());
    }

    public boolean matchesCurrentKey() {
        return keyCode > 0 && keyCode < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(keyCode) && matchesKey(keyCode);
    }

    public boolean matchesCurrentMouse() {
        return keyCode < 0 && keyCode >= -100 && Mouse.isButtonDown(keyCode + 100) && matchesMouse(keyCode + 100);
    }

    public IChatComponent getLocalizedName() {
        if (keyCode == 0) {
            return new ChatComponentTranslation("text.cloth-config.key.none");
        }
        String key = GameSettings.getKeyDisplayString(keyCode);
        IChatComponent label = new ChatComponentText(key == null ? Integer.toString(keyCode) : key);
        if (modifier.hasShift()) {
            label = new ChatComponentTranslation("modifier.cloth-config.shift", label);
        }
        if (modifier.hasControl()) {
            label = new ChatComponentTranslation("modifier.cloth-config.ctrl", label);
        }
        if (modifier.hasAlt()) {
            label = new ChatComponentTranslation("modifier.cloth-config.alt", label);
        }
        return label;
    }
}
