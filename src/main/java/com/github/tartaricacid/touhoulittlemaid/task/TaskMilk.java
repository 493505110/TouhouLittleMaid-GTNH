package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidMilk;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

/**
 * PORT: upstream {@code TaskMilk}.
 */
public class TaskMilk implements IMaidTask {

    public static final String ID = "touhou_little_maid:milk";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.milk_bucket);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.milk", 0.5F);
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(
            new Condition(
                "has_bucket",
                maid.getMaidInventory()
                    .findItem(stack -> stack.getItem() == Items.bucket) >= 0));
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidMilk(maid);
    }
}
