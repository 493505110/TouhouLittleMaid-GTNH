package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.EntityLiving;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.util.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidLandPathSafety;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidNavigate;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: GroundPathNavigation hazard-aware smoothing, scoped to the maid's legacy land navigation.
@Mixin(PathNavigate.class)
public abstract class PathNavigateMixin {

    @Shadow
    private EntityLiving theEntity;

    @Unique
    private MaidLandPathSafety touhou_little_maid$landSafety;

    @Inject(method = "isDirectPathBetweenPoints", at = @At("HEAD"))
    private void touhou_little_maid$beginLandShortcut(Vec3 start, Vec3 end, int width, int height, int depth,
        CallbackInfoReturnable<Boolean> callback) {
        this.touhou_little_maid$landSafety = this.theEntity instanceof EntityMaid maid
            && maid.getNavigator() instanceof MaidNavigate
            && !maid.isInWater() ? new MaidLandPathSafety(maid) : null;
    }

    @Inject(method = "isDirectPathBetweenPoints", at = @At("RETURN"))
    private void touhou_little_maid$endLandShortcut(Vec3 start, Vec3 end, int width, int height, int depth,
        CallbackInfoReturnable<Boolean> callback) {
        this.touhou_little_maid$landSafety = null;
    }

    @Inject(method = "isSafeToStandAt", at = @At("HEAD"), cancellable = true)
    private void touhou_little_maid$checkLandShortcut(int x, int y, int z, int width, int height, int depth,
        Vec3 origin, double directionX, double directionZ, CallbackInfoReturnable<Boolean> callback) {
        if (this.touhou_little_maid$landSafety != null && !this.touhou_little_maid$landSafety
            .isSafeToStandAt(x, y, z, width, height, depth, origin, directionX, directionZ)) {
            callback.setReturnValue(false);
        }
    }
}
