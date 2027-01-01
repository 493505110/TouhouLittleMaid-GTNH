package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * Legacy port-only task ID. Upstream pickup is a CORE behaviour, not a work mode.
 */
public class TaskPickupItem implements IMaidTask {

    public static final String ID = "touhou_little_maid:pickup";

    @Override
    public boolean isHidden(EntityMaid maid) {
        return true;
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Item.getItemFromBlock(Blocks.hopper));
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.idle", 0.5F);
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        // Pickup is a CORE behaviour, also used by idle and other work tasks.
        return null;
    }
}
