package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream WitherSkull#onHitEntity — 1.7.10 loses the projectile and applies Wither even after a rejected hit.
@Mixin(EntityWitherSkull.class)
public abstract class WitherSkullImpactMixin {

    @Unique
    private boolean touhou_little_maid$rejectedMaidHit;

    @Redirect(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"),
        require = 2)
    private boolean touhou_little_maid$hit(Entity target, DamageSource source, float damage) {
        if (!(target instanceof EntityMaid)) {
            return target.attackEntityFrom(source, damage);
        }
        if (source.getEntity() instanceof EntityLivingBase shooter) {
            source = new EntityDamageSourceIndirect("witherSkull", (EntityWitherSkull) (Object) this, shooter)
                .setProjectile();
        }
        boolean accepted = target.attackEntityFrom(source, damage);
        touhou_little_maid$rejectedMaidHit = !accepted;
        return accepted;
    }

    @Redirect(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"),
        require = 1)
    private void touhou_little_maid$applyWither(EntityLivingBase target, PotionEffect effect) {
        if (!(target instanceof EntityMaid) || !touhou_little_maid$rejectedMaidHit) {
            target.addPotionEffect(effect);
        }
    }
}
