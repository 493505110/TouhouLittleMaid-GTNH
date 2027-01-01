package com.github.tartaricacid.touhoulittlemaid.entity.item.control;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IBroomControl;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/item/control/PlayerBroomControl — vanilla sneak dismounts in 1.7.10.
public final class PlayerBroomControl implements IBroomControl {

    private static final float INPUT_EPSILON = 1e-4F;
    private final EntityBroom broom;

    public PlayerBroomControl(EntityBroom broom) {
        this.broom = broom;
    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public boolean inControl(EntityPlayer player, EntityMaid maid) {
        return true;
    }

    @Override
    public void travel(EntityPlayer player, EntityMaid maid) {
        float forwardInput = player.moveForward;
        float strafeInput = player.moveStrafing;
        boolean jump = IBroomControl.keyJump(player);
        boolean hasInput = Math.abs(forwardInput) > INPUT_EPSILON || Math.abs(strafeInput) > INPUT_EPSILON || jump;

        if (hasInput) {
            float strafe = strafeInput * 0.2F;
            float vertical = 0.0F;
            if (jump) {
                vertical = 0.25F;
            } else if (forwardInput > INPUT_EPSILON) {
                vertical = -(player.rotationPitch - 10.0F) / 360.0F;
            }
            float forward = forwardInput > INPUT_EPSILON ? forwardInput * 0.375F : forwardInput * 0.2F;

            double playerSpeed = playerSpeed(player);
            double speed = Math.max(playerSpeed - 0.1D, 0.0D) * 2.5D + 0.1D;
            float yawRad = (float) (-broom.rotationYaw * Math.PI / 180.0D);
            double cos = MathHelper.cos(yawRad);
            double sin = MathHelper.sin(yawRad);
            double targetX = (strafe * cos + forward * sin) * speed * 20.0D;
            double targetY = vertical * speed * 20.0D;
            double targetZ = (-strafe * sin + forward * cos) * speed * 20.0D;

            broom.motionX += (targetX - broom.motionX) * 0.25D;
            broom.motionY += (targetY - broom.motionY) * 0.25D;
            broom.motionZ += (targetZ - broom.motionZ) * 0.25D;
        } else {
            broom.motionX *= 0.75D;
            broom.motionY *= 0.75D;
            broom.motionZ *= 0.75D;
        }
    }

    @Override
    public void tickRot(EntityPlayer player, EntityMaid maid) {
        broom.setRotation(player.rotationYaw, player.rotationPitch);
    }

    private static double playerSpeed(EntityPlayer player) {
        IAttributeInstance attribute = player.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        return attribute == null ? 0.1D : attribute.getAttributeValue();
    }
}
