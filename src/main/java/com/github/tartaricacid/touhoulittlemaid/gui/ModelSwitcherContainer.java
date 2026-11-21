package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

public class ModelSwitcherContainer extends Container {

    public final TileEntityModelSwitcher switcher;

    public ModelSwitcherContainer(TileEntityModelSwitcher switcher) {
        this.switcher = switcher;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !switcher.isInvalid() && player.worldObj == switcher.getWorldObj()
            && player.worldObj.getTileEntity(switcher.xCoord, switcher.yCoord, switcher.zCoord) == switcher
            && player.getDistanceSq(switcher.xCoord + 0.5D, switcher.yCoord + 0.5D, switcher.zCoord + 0.5D) <= 64
            && switcher.canEdit(player);
    }
}
