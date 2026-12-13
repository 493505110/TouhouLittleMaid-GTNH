package com.github.tartaricacid.touhoulittlemaid.entity.monster;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.BiomeGenBase.SpawnListEntry;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.common.registry.EntityRegistry;

// PORT: upstream init/registry/MobSpawnInfoRegistry — register on zombie biomes in Forge 1.7.10.
public final class FairySpawnHandler {

    private FairySpawnHandler() {}

    public static void register() {
        int weight = GeneralConfig.fairySpawnWeight;
        if (weight <= 0) {
            return;
        }
        for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
            if (biome == null) {
                continue;
            }
            // WeightedRandom sums weights into a signed int. Leave room for the other entries.
            long remaining = Integer.MAX_VALUE;
            boolean hasZombie = false;
            for (Object entry : biome.getSpawnableList(EnumCreatureType.monster)) {
                SpawnListEntry spawn = (SpawnListEntry) entry;
                hasZombie |= spawn.entityClass == EntityZombie.class;
                if (spawn.entityClass != EntityFairy.class) {
                    remaining -= Math.max(0, spawn.itemWeight);
                }
            }
            if (hasZombie && remaining > 0) {
                EntityRegistry.addSpawn(
                    EntityFairy.class,
                    (int) Math.min(weight, remaining),
                    2,
                    4,
                    EnumCreatureType.monster,
                    biome);
            }
        }
    }
}
