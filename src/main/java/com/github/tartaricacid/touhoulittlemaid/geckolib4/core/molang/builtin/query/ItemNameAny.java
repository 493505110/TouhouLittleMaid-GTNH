package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.Function.ArgumentCollection;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

public final class ItemNameAny extends ContextFunction<EntityLivingBase> {

    @Override
    protected Object eval(ExecutionContext<IContext<EntityLivingBase>> context, ArgumentCollection arguments) {
        ItemStack stack = getStack(context.entity().entity(), arguments.getAsString(context, 0));
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        GameRegistry.UniqueIdentifier identifier = GameRegistry.findUniqueIdentifierFor(stack.getItem());
        if (identifier == null) {
            return false;
        }
        String actual = identifier.modId + ":" + identifier.name;
        for (int index = 1; index < arguments.size(); index++) {
            String expected = arguments.getAsString(context, index);
            if (expected.indexOf(':') < 0) {
                expected = "minecraft:" + expected;
            }
            if (actual.equals(expected)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size >= 2;
    }

    private static ItemStack getStack(EntityLivingBase entity, String slot) {
        if (entity instanceof EntityMaid maid) {
            MaidInventory inventory = maid.getMaidInventory();
            switch (slot.toLowerCase(java.util.Locale.ROOT)) {
                case "mainhand":
                case "main_hand":
                    return inventory.getStackInSlot(MaidInventory.MAIN_HAND);
                case "offhand":
                case "off_hand":
                    return inventory.getStackInSlot(MaidInventory.OFF_HAND);
                case "head":
                    return inventory.getStackInSlot(MaidInventory.HEAD);
                case "chest":
                    return inventory.getStackInSlot(MaidInventory.CHEST);
                case "legs":
                    return inventory.getStackInSlot(MaidInventory.LEGS);
                case "feet":
                    return inventory.getStackInSlot(MaidInventory.FEET);
                default:
                    return null;
            }
        }
        if ("mainhand".equalsIgnoreCase(slot) || "main_hand".equalsIgnoreCase(slot)) {
            return entity.getHeldItem();
        }
        return null;
    }
}
