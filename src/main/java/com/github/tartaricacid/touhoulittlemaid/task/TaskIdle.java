package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskIdle}. The 1.7.10 version contributes no AI; the
 * default wander/look tasks already cover idle behaviour.
 */
public class TaskIdle implements IMaidTask {

    public static final String ID = "touhou_little_maid:idle";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.feather);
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
        return null;
    }
}
