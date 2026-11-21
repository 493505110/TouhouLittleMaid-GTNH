package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskFeedOwner}.
 */
public class TaskFeedOwner implements IMaidTask {

    public static final String ID = "touhou_little_maid:feed_owner";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.cooked_beef);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.feed", 0.3F);
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFeedOwner(maid);
    }
}
