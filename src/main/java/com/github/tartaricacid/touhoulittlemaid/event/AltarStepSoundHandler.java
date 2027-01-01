package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Uses each altar cell's stored block for the footstep sound resource. */
public final class AltarStepSoundHandler {

    @SubscribeEvent
    public void onPlaySound(PlaySoundAtEntityEvent event) {
        if (event.name == null || !event.name.startsWith("step.")) {
            return;
        }
        Entity entity = event.entity;
        int x = MathHelper.floor_double(entity.posX);
        int y = MathHelper.floor_double(entity.boundingBox.minY - 0.2D);
        int z = MathHelper.floor_double(entity.posZ);
        if (entity.worldObj.getBlock(x, y, z) != ModBlocks.ALTAR) {
            return;
        }
        TileEntity tile = entity.worldObj.getTileEntity(x, y, z);
        if (tile instanceof TileEntityAltar altar) {
            Block originalBlock = altar.getStorageBlock();
            if (originalBlock != Blocks.air && originalBlock.stepSound != null) {
                event.name = originalBlock.stepSound.getStepResourcePath();
            }
        }
    }
}
