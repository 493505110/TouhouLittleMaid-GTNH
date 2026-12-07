package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.MathHelper;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

// MIT. PORT: vanilla 1.20 ItemEntity only reflects downward ground velocity; 1.7.10 also reverses bed rebounds.
@Mixin(EntityItem.class)
public abstract class MaidBedItemBounceMixin {

    @Redirect(
        method = "onUpdate",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/entity/item/EntityItem;onGround:Z",
            opcode = Opcodes.GETFIELD,
            ordinal = 1),
        require = 1)
    private boolean touhou_little_maid$keepUpwardMaidBedBounce(EntityItem item) {
        if (!item.onGround || item.motionY <= 0.0D) {
            return item.onGround;
        }
        int x = MathHelper.floor_double(item.posX);
        int y = MathHelper.floor_double(item.posY - 0.20000000298023224D - item.yOffset);
        int z = MathHelper.floor_double(item.posZ);
        return item.worldObj.getBlock(x, y, z) != ModBlocks.MAID_BED;
    }
}
