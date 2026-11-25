package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;

/**
 * PORT: the 1.7.10 model browser keeps the server-opened window without inventory slots.
 */
public class ChairContainer extends Container {

    private final EntityChair chair;

    public ChairContainer(EntityChair chair) {
        this.chair = chair;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.chair != null && this.chair.isEntityAlive() && player.getDistanceSqToEntity(this.chair) <= 64.0D;
    }
}
