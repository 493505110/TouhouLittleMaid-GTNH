package com.github.tartaricacid.touhoulittlemaid.mixin.accessor;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAITempt;
import net.minecraft.item.Item;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// MIT. PORT: upstream event/EntityJoinWorldEvent accesses the existing TemptGoal parameters.
@Mixin(EntityAITempt.class)
public interface EntityAITemptAccessor {

    @Accessor("temptedEntity")
    EntityCreature tlmMob();

    @Accessor("field_75282_b")
    double tlmSpeedModifier();

    @Accessor("field_151484_k")
    Item tlmTemptItem();

    @Accessor("scaredByPlayerMovement")
    boolean tlmCanScare();
}
