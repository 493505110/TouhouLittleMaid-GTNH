package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

// MIT. PORT: upstream BlockMaidBed#updateEntityAfterFallOn — 1.7.10 has no block landing-velocity callback.
@Mixin(Entity.class)
public abstract class MaidBedLandingMixin {

    @Redirect(
        method = "moveEntity",
        slice = @Slice(
            from = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;updateFallState(DZ)V"),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;canTriggerWalking()Z")),
        at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;motionY:D", opcode = Opcodes.PUTFIELD),
        require = 1)
    private void touhou_little_maid$reboundOnMaidBed(Entity entity, double stoppedVelocity) {
        if (entity.onGround && entity.motionY < 0.0D && !entity.isSneaking()) {
            int x = MathHelper.floor_double(entity.posX);
            int y = MathHelper.floor_double(entity.posY - 0.20000000298023224D - entity.yOffset);
            int z = MathHelper.floor_double(entity.posZ);
            if (entity.worldObj.getBlock(x, y, z) == ModBlocks.MAID_BED) {
                double modulus = entity instanceof EntityLivingBase ? 1.0D : 0.8D;
                entity.motionY = -entity.motionY * (double) 0.66F * modulus;
                return;
            }
        }
        entity.motionY = stoppedVelocity;
    }
}
