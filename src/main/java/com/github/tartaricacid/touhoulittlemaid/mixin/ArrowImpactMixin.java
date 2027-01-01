package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.projectile.EntityArrow;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

// MIT. PORT: upstream event/EntityHurtEvent#onArrowImpact — 1.7.10 has no cancelable arrow impact event.
@Mixin(EntityArrow.class)
public abstract class ArrowImpactMixin {

    @Shadow
    public Entity shootingEntity;

    @Redirect(
        method = "onUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;canBeCollidedWith()Z"),
        require = 1)
    private boolean touhou_little_maid$protectArrowTarget(Entity target) {
        if (!target.canBeCollidedWith()) {
            return false;
        }
        if (!(this.shootingEntity instanceof EntityTameable shooter)) {
            return true;
        }
        String owner = shooter.func_152113_b();
        if (target instanceof EntityTameable pet && owner != null
            && !owner.isEmpty()
            && owner.equals(pet.func_152113_b())) {
            return false;
        }
        // Filter before vanilla ignites or hurts the target; rejecting damage alone also makes arrows bounce.
        return !(target instanceof EntityLivingBase living && shooter.isOnSameTeam(living))
            && !GeneralConfig.ignoresMaidRangedHit(target);
    }
}
