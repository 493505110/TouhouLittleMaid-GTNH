package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.InventoryPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code MaidContainerGui} (the {@code main} tab). */
@SideOnly(Side.CLIENT)
public class GuiMaid extends AbstractMaidContainerGui {

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new MaidContainer(playerInventory, maid), maid);
    }

    @Override
    protected int getTabIndex() {
        return 0;
    }
}
