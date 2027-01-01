package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBoardGame;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/task/TaskBoardGames — loaded board tile entities replace POI lookups.
public class TaskBoardGames implements IMaidTask {

    public static final String ID = "touhou_little_maid:board_games";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(ModBlocks.GOMOKU);
    }

    @Override
    public boolean canSitInJoy(EntityMaid maid, String joyType) {
        return EntitySit.BOARD_GAME.equals(joyType);
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidBoardGame(maid);
    }
}
