package com.github.tartaricacid.touhoulittlemaid.api;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockManager;
import com.github.tartaricacid.touhoulittlemaid.client.overlay.MaidTipsOverlay;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.ExtraMaidBrainManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.control.BroomControlManager;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream api/ILittleMaid — callbacks use this port's native registries.
 * Annotate a public implementation with {@link LittleMaidExtension} and provide a public no-argument constructor.
 * Common callbacks run once during postInit, after the built-in registrations and all mods' init handlers.
 * Existing direct static registration APIs remain supported.
 */
public interface ILittleMaid {

    default void addExtraMaidBrain(ExtraMaidBrainManager manager) {}

    default void addMaidTask(MaidTaskManager manager) {}

    default void addMaidBackpack(BackpackManager manager) {}

    default void bindMaidBauble(BaubleManager manager) {}

    default void addMultiBlock(MultiBlockManager manager) {}

    default void addMaidMeal(MaidMealManager manager) {}

    default void registerBroomControl(BroomControlManager manager) {}

    default void registerSpecialCropHandler(SpecialCropManager manager) {}

    default void registerMaidEdibleBlock(MaidEdibleBlockManager manager) {}

    /** Runs only on the physical client, after common registration and native overlay construction. */
    @SideOnly(Side.CLIENT)
    default void addMaidTips(MaidTipsOverlay overlay) {}
}
