package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskNormalFarm} (uid {@code farm}). Ports the normal
 * crop branch only; grass, melon, sugar cane and cocoa tasks are separate
 * upstream classes and are still pending.
 */
public class TaskNormalFarm implements IMaidTask {

    public static final String ID = "touhou_little_maid:farm";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.iron_hoe);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.farm", 0.5F);
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFarm(maid);
    }
}
