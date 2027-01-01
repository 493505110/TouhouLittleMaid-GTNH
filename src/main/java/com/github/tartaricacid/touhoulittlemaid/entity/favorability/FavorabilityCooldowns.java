package com.github.tartaricacid.touhoulittlemaid.entity.favorability;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;

// PORT: entity/favorability/FavorabilityManager — cooldowns count loaded maid ticks.
public final class FavorabilityCooldowns {

    private static final String COUNTERS_NBT = "FavorabilityManagerCounter";
    private static final String LEGACY_EXPIRY_NBT = "MaidJoyCooldowns";
    private static final String LEGACY_DEATH_NBT = "MaidDeathFavorabilityCooldown";
    public static final String DEATH = "Death";

    private final Map<String, Integer> counters = new HashMap<>();

    public boolean isReady(String type, int duration) {
        // A saved countdown may outlast the current duration after a configuration change.
        return counters.getOrDefault(type, 0) <= 0;
    }

    public void start(String type, int duration) {
        counters.put(type, duration);
    }

    public void tick() {
        Iterator<Map.Entry<String, Integer>> iterator = counters.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Integer> entry = iterator.next();
            if (entry.getValue() <= 1) {
                iterator.remove();
            } else {
                entry.setValue(entry.getValue() - 1);
            }
        }
    }

    public void write(NBTTagCompound tag) {
        NBTTagCompound saved = new NBTTagCompound();
        counters.forEach(saved::setInteger);
        tag.setTag(COUNTERS_NBT, saved);
    }

    public void read(NBTTagCompound tag, long worldTime) {
        counters.clear();
        if (tag.hasKey(COUNTERS_NBT, 10)) {
            NBTTagCompound saved = tag.getCompoundTag(COUNTERS_NBT);
            for (String type : saved.func_150296_c()) {
                int remaining = saved.getInteger(type);
                if (remaining > 0) {
                    counters.put(type, remaining);
                }
            }
        } else {
            NBTTagCompound legacy = tag.getCompoundTag("ForgeData")
                .getCompoundTag(LEGACY_EXPIRY_NBT);
            for (String type : legacy.func_150296_c()) {
                long until = legacy.getLong(type);
                if (until > worldTime && until - worldTime <= Integer.MAX_VALUE) {
                    counters.put(type, (int) (until - worldTime));
                }
            }
            int death = Math.min(12000, tag.getInteger(LEGACY_DEATH_NBT));
            if (death > 0) {
                counters.put(DEATH, death);
            }
        }
    }
}
