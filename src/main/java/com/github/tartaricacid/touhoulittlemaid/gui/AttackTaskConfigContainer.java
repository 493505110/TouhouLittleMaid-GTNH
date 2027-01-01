package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ICrafting;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.MonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.MaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/** PORT: upstream AttackTaskConfigContainer — synchronize changes through the open window. */
public final class AttackTaskConfigContainer extends MaidTaskConfigContainer {

    private Map<String, MonsterType> lastSent;

    public AttackTaskConfigContainer(InventoryPlayer playerInventory, EntityMaid maid) {
        super(playerInventory, maid);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return super.canInteractWith(player) && player.worldObj == this.maid.worldObj
            && this.maid.getTask() instanceof IAttackTask;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (this.maid.worldObj.isRemote) {
            return;
        }
        Map<String, MonsterType> current = this.maid.getAttackList()
            .entries();
        if (current.equals(this.lastSent)) {
            return;
        }
        for (ICrafting listener : this.crafters) {
            if (listener instanceof EntityPlayerMP player && player.openContainer == this && canInteractWith(player)) {
                this.lastSent = Map.copyOf(current);
                CommonProxy.NETWORK
                    .sendTo(new MaidAttackListMessage(this.windowId, this.maid.getEntityId(), this.lastSent), player);
            }
        }
    }
}
