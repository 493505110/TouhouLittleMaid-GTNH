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

import java.util.List;
import java.util.Optional;

import net.minecraft.util.IChatComponent;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public abstract class AbstractConfigListEntry<T> {

    private final IChatComponent fieldName;
    private List<IChatComponent> tooltip;
    private boolean restart;
    private boolean editable = true;

    protected AbstractConfigListEntry(IChatComponent fieldName) {
        this.fieldName = fieldName;
    }

    public final IChatComponent getFieldName() {
        return fieldName;
    }

    public abstract T getValue();

    public abstract boolean isEdited();

    public Optional<IChatComponent> getError() {
        return Optional.empty();
    }

    public final List<IChatComponent> getTooltip() {
        return tooltip == null ? getDefaultTooltip() : tooltip;
    }

    public final void setTooltip(List<IChatComponent> tooltip) {
        this.tooltip = List.copyOf(tooltip);
    }

    protected List<IChatComponent> getDefaultTooltip() {
        return List.of();
    }

    public final boolean isEditable() {
        return editable;
    }

    public final void setEditable(boolean editable) {
        this.editable = editable;
    }

    public final void setRequiresRestart(boolean restart) {
        this.restart = restart;
    }

    public boolean requiresRestart() {
        return restart && isEdited();
    }

    public abstract void save();

    /**
     * Restores backing values after a failed save while retaining the draft.
     * Custom entries that apply values in save() should override this method.
     */
    public void rollbackSave() {}

    public static void rollbackSaves(List<? extends AbstractConfigListEntry<?>> entries, RuntimeException failure) {
        for (int index = entries.size() - 1; index >= 0; index--) {
            try {
                entries.get(index)
                    .rollbackSave();
            } catch (RuntimeException rollbackFailure) {
                if (rollbackFailure != failure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
        }
    }
}
