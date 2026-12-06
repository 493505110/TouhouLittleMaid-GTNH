package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidTaskConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class MaidTaskMessageHandler implements IMessageHandler<MaidTaskMessage, IMessage> {

    @Override
    public IMessage onMessage(MaidTaskMessage message, MessageContext context) {
        EntityPlayerMP player = context.getServerHandler().playerEntity;
        if (player != null) {
            ServerTasks.submit(() -> apply(message, player));
        }
        return null;
    }

    private void apply(MaidTaskMessage message, EntityPlayerMP player) {
        Entity entity = player.worldObj.getEntityByID(message.entityId);
        if (!(entity instanceof EntityMaid)) {
            return;
        }
        EntityMaid maid = (EntityMaid) entity;
        if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || player.getDistanceSqToEntity(maid) > 64.0D) {
            return;
        }
        IMaidTask task = MaidTaskManager.get(message.taskId);
        if (task != null && task.isAvailable()
            && MaidTaskManager.evaluateEnable(task, maid)
                .enabled()
            && maid.setTask(message.taskId)) {
            if (!TaskIdle.ID.equals(task.getId())) {
                MaidAchievements.SWITCH_TASK.award(player);
            }
            // PORT: upstream MaidTaskMessage — only rebuild an already open task config page.
            if (player.openContainer instanceof MaidTaskConfigContainer) {
                player.openGui(
                    TouhouLittleMaid.INSTANCE,
                    MaidGuiHandler.taskConfigId(maid),
                    player.worldObj,
                    maid.getEntityId(),
                    0,
                    0);
            }
        }
    }
}
