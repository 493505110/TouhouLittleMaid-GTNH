package com.github.tartaricacid.touhoulittlemaid.api.entity;

import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream api/entity/IBroomControl — use vanilla 1.7.10 rider inputs and server-side vehicle movement.
public interface IBroomControl {

    static boolean keyJump(EntityPlayer player) {
        return player.isJumping;
    }

    /** Larger values are checked first. Equal priorities keep registration order. The default uses zero. */
    int getPriority();

    /** Checked on the server before each callback when both rider seats are occupied. */
    boolean inControl(EntityPlayer player, EntityMaid maid);

    /** Updates the broom's motion before the server moves it and resolves collisions. */
    void travel(EntityPlayer player, EntityMaid maid);

    /** Updates the broom's rotation before travel. */
    void tickRot(EntityPlayer player, EntityMaid maid);

    @FunctionalInterface
    interface Factory {

        IBroomControl create(EntityBroom broom);
    }
}
