package com.github.tartaricacid.touhoulittlemaid.api.bauble;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/bauble/IMaidBauble. */
public interface IMaidBauble {

    /** Invoked on the server for an equipped stack before the active ranged task fires. */
    default void onRangedAttack(EntityMaid maid, ItemStack baubleItem, IRangedAttackTask task) {}
}
