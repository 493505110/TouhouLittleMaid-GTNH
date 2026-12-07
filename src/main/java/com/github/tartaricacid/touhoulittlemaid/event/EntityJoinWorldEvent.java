package com.github.tartaricacid.touhoulittlemaid.event;

import java.util.List;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIAvoidEntity;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.EntityAITempt;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityAnimal;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.goal.MaidTemptGoal;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.mixin.accessor.EntityAITemptAccessor;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// MIT. PORT: upstream event/EntityJoinWorldEvent — attach native goals when entities enter a server world.
public final class EntityJoinWorldEvent {

    @SubscribeEvent
    public void onEntityJoin(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (event.world.isRemote) {
            return;
        }
        if (event.entity instanceof EntityCreeper creeper && creeper.tasks.taskEntries.stream()
            .noneMatch(entry -> entry.action instanceof MaidAvoidGoal)) {
            creeper.tasks.addTask(1, new MaidAvoidGoal(creeper));
        }
        if (event.entity instanceof EntityAnimal animal) {
            List<EntityAITasks.EntityAITaskEntry> goals = List.copyOf(animal.tasks.taskEntries);
            if (goals.stream()
                .anyMatch(entry -> entry.action instanceof MaidTemptGoal)) {
                return;
            }
            for (EntityAITasks.EntityAITaskEntry entry : goals) {
                if (entry.action instanceof EntityAITempt tempt) {
                    EntityAITemptAccessor parameters = (EntityAITemptAccessor) tempt;
                    animal.tasks.addTask(
                        entry.priority,
                        new MaidTemptGoal(
                            parameters.tlmMob(),
                            parameters.tlmSpeedModifier(),
                            parameters.tlmTemptItem(),
                            parameters.tlmCanScare()));
                    return;
                }
            }
        }
    }

    private static final class MaidAvoidGoal extends EntityAIAvoidEntity {

        private MaidAvoidGoal(EntityCreature creeper) {
            super(creeper, EntityMaid.class, 6.0F, 1.0D, 1.2D);
        }
    }
}
