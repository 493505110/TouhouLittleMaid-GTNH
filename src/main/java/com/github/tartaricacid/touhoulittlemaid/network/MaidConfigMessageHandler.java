package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidConfigMessageHandler implements IMessageHandler<MaidConfigMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidConfigMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player == null) {
            return null;
        }
        ServerTasks.submit(() -> apply(message, player));
        return null;
    }

    private void apply(MaidConfigMessage message, EntityPlayerMP player) {
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid)) {
            return;
        }
        EntityMaid maid = (EntityMaid) entity;
        if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || player.getDistanceSqToEntity(maid) > 64.0D) {
            return;
        }
        if (message.setFlags) {
            boolean wasRideable = maid.isRideable();
            if ((message.flags & 1) != 0 && !maid.isHomeMode()) {
                String error = maid.getHomeModeError();
                if (error != null) {
                    CommonProxy.NETWORK.sendTo(new HomeModeWarningMessage(error), player);
                }
            }
            maid.setFlags(message.flags);
            Entity vehicle = maid.ridingEntity;
            if (wasRideable && !maid.isRideable() && vehicle != null && !isStopRideBlocklist(vehicle)) {
                maid.dismountByOwner();
            }
        }
        if (message.setSchedule) {
            MaidSchedule schedule = MaidSchedule.byOrdinal(message.schedule);
            if (schedule != maid.getSchedule()) {
                maid.setSchedule(schedule);
                MaidAchievements.SWITCH_SCHEDULE.award(player);
            }
        }
        if (message.setSubConfig) {
            maid.setSubConfig(message.subConfig);
        }
    }

    // PORT: upstream MaidConfigMessage#isStopRideBlocklist — the second broom passenger uses a separate mount.
    private static boolean isStopRideBlocklist(Entity vehicle) {
        if (vehicle instanceof EntitySit) {
            return true;
        }
        EntityBroom broom = vehicle instanceof EntityBroom direct ? direct
            : vehicle instanceof EntityBroomSeat seat ? seat.getBroom() : null;
        return broom != null && !broom.onGround;
    }
}
