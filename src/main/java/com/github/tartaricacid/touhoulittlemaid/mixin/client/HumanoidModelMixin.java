package com.github.tartaricacid.touhoulittlemaid.mixin.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream mixin/client/HumanoidModelMixin — ModelBiped and the single 1.7.10 passenger.
@Mixin(ModelBiped.class)
public abstract class HumanoidModelMixin {

    @Shadow
    public ModelRenderer bipedLeftArm;
    @Shadow
    public ModelRenderer bipedRightArm;

    @Inject(method = "setRotationAngles", at = @At("TAIL"))
    private void touhou_little_maid$carryPose(float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale, Entity entity, CallbackInfo callback) {
        if (entity instanceof EntityPlayer && entity.riddenByEntity instanceof EntityMaid) {
            this.bipedLeftArm.rotateAngleX = (float) Math.toRadians(-65);
            this.bipedLeftArm.rotateAngleY = (float) Math.toRadians(10);
            this.bipedRightArm.rotateAngleX = (float) Math.toRadians(-65);
            this.bipedRightArm.rotateAngleY = (float) Math.toRadians(-10);
        }
    }
}
