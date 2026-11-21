package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code ConditionArmor}. 1.7.10 has no {@code EquipmentSlot}
 * enum, so the animation name carries the slot name and the caller passes the
 * matching {@link MaidInventory} slot. Item tags are approximated with
 * OreDictionary names.
 */
public class ConditionArmor {

    private static final String EMPTY = "";

    private final Map<String, List<String>> idTest = new HashMap<>();
    private final Map<String, List<String>> tagTest = new HashMap<>();

    public void addTest(String name) {
        int separator = indexOfSeparator(name);
        if (separator <= 0) {
            return;
        }
        String slotName = name.substring(0, separator);
        if (!isSlotName(slotName)) {
            return;
        }
        String id = name.substring(separator + 1);
        if (id.isEmpty()) {
            return;
        }
        char type = name.charAt(separator);
        if (type == '$') {
            this.idTest.computeIfAbsent(slotName, k -> new ArrayList<>())
                .add(id);
        } else if (type == '#') {
            this.tagTest.computeIfAbsent(slotName, k -> new ArrayList<>())
                .add(id);
        }
    }

    public String doTest(EntityMaid maid, int slot, String slotName) {
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(slot);
        if (stack == null) {
            return EMPTY;
        }
        String result = doIdTest(stack, slotName);
        if (!result.isEmpty()) {
            return result;
        }
        return doTagTest(stack, slotName);
    }

    private String doIdTest(ItemStack stack, String slotName) {
        List<String> ids = this.idTest.get(slotName);
        if (ids == null || ids.isEmpty()) {
            return EMPTY;
        }
        String id = ConditionalItem.itemId(stack);
        if (id != null && ids.contains(id)) {
            return slotName + "$" + id;
        }
        return EMPTY;
    }

    private String doTagTest(ItemStack stack, String slotName) {
        List<String> tags = this.tagTest.get(slotName);
        if (tags == null || tags.isEmpty()) {
            return EMPTY;
        }
        int[] ids = OreDictionary.getOreIDs(stack);
        for (int i = 0; i < ids.length; i++) {
            String oreName = OreDictionary.getOreName(ids[i]);
            if (tags.contains(oreName)) {
                return slotName + "#" + oreName;
            }
        }
        return EMPTY;
    }

    private static int indexOfSeparator(String name) {
        int dollar = name.indexOf('$');
        int hash = name.indexOf('#');
        if (dollar < 0) {
            return hash;
        }
        if (hash < 0) {
            return dollar;
        }
        return Math.min(dollar, hash);
    }

    private static boolean isSlotName(String name) {
        return "head".equals(name) || "chest".equals(name) || "legs".equals(name) || "feet".equals(name);
    }
}
