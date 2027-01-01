package com.github.tartaricacid.touhoulittlemaid.config;

import java.util.Locale;

import net.minecraft.item.ItemFood;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.block.MaidPathRules;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidFoodRules;

import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Resolve optional registry names after all mods have registered their blocks and items. */
final class MaidCompatibilityRules {

    private MaidCompatibilityRules() {}

    static void paths(String[] lines) {
        for (String line : lines) {
            try {
                String[] fields = line.trim()
                    .split("\\s+");
                String[] id = fields[0].split(":", 2);
                if (fields.length != 3 || id.length != 2) {
                    throw new IllegalArgumentException("Expected mod:block metadata risk");
                }
                MaidPathRules.register(
                    GameRegistry.findBlock(id[0], id[1]),
                    metadata(fields[1]),
                    MaidPathRules.Risk.valueOf(fields[2].toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                TouhouLittleMaid.LOGGER.warn("Skipping maidPathRules entry '{}': {}", line, e.getMessage());
            }
        }
    }

    static void foods(String[] lines) {
        for (String line : lines) {
            try {
                String[] fields = line.trim()
                    .split("\\s+");
                String[] id = fields[0].split(":", 2);
                if (fields.length != 6 || id.length != 2
                    || !(GameRegistry.findItem(id[0], id[1]) instanceof ItemFood food)) {
                    throw new IllegalArgumentException("Expected a registered ItemFood and five parameters");
                }
                int meta = metadata(fields[1]);
                int potionId = Integer.parseInt(fields[2]);
                int ticks = Integer.parseInt(fields[3]);
                int amplifier = Integer.parseInt(fields[4]);
                float chance = Float.parseFloat(fields[5]);
                if (potionId <= 0 || potionId >= Potion.potionTypes.length
                    || Potion.potionTypes[potionId] == null
                    || ticks < 0
                    || amplifier < 0
                    || amplifier > 127
                    || !(chance >= 0 && chance <= 1)) {
                    throw new IllegalArgumentException("Invalid potion, duration, amplifier or probability");
                }
                Potion potion = Potion.potionTypes[potionId];
                MaidFoodRules.register(food, (maid, portion) -> {
                    if (meta != -1 && meta != portion.getItemDamage()) return;
                    if (chance == 0 || chance < 1 && maid.getRNG()
                        .nextFloat() >= chance) return;
                    if (ticks == 0) {
                        maid.removePotionEffect(potionId);
                    } else if (potion.isInstant()) {
                        potion.performEffect(maid, amplifier);
                    } else {
                        maid.addPotionEffect(new PotionEffect(potionId, ticks, amplifier));
                    }
                });
            } catch (IllegalArgumentException e) {
                TouhouLittleMaid.LOGGER.warn("Skipping maidFoodEffects entry '{}': {}", line, e.getMessage());
            }
        }
    }

    private static int metadata(String field) {
        if ("*".equals(field)) return -1;
        int value = Integer.parseInt(field);
        if (value < 0) throw new IllegalArgumentException("Negative metadata");
        return value;
    }
}
