package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;

/**
 * PORT: upstream {@code inventory/container/other/ChairContainer}. The chair
 * GUI only shows the player inventory; slots follow the vanilla 3-row chest
 * layout.
 */
public class ChairContainer extends Container {

    private final EntityChair chair;

    public ChairContainer(InventoryPlayer playerInventory, EntityChair chair) {
        this.chair = chair;
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; ++col) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.chair != null && this.chair.isEntityAlive() && player.getDistanceSqToEntity(this.chair) <= 64.0D;
    }
}
