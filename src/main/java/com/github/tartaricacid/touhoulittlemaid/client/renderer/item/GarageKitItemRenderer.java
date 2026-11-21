package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.GarageKitRenderHelper;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;

/**
 * PORT: upstream renders the garage kit item through
 * {@code TileEntityItemStackGarageKitRenderer} (a {@code BlockEntityWithoutLevelRenderer}).
 * 1.7.10 has no such hook, so this {@link IItemRenderer} draws the same bedrock
 * base and maid model the block TESR draws.
 *
 * <p>
 * Only the GUI icon declares a Forge helper (the standard isometric block
 * transform); held and dropped rendering keep Forge's default handling.
 * </p>
 */
public class GarageKitItemRenderer implements IItemRenderer {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return item != null;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.INVENTORY_BLOCK;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        if (item == null) {
            return;
        }
        NBTTagCompound maidData = ItemGarageKit.getMaidData(item);
        GL11.glPushMatrix();
        try {
            GarageKitRenderHelper.begin();
            GarageKitRenderHelper.renderBase();
            GarageKitRenderHelper.renderMaid(maidData, 0);
            GarageKitRenderHelper.end();
        } finally {
            GL11.glPopMatrix();
        }
    }
}
