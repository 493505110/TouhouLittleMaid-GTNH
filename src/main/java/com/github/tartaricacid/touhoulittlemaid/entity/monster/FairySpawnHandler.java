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
            for (Object entry : biome.getSpawnableList(EnumCreatureType.monster)) {
                if (((SpawnListEntry) entry).entityClass == EntityZombie.class) {
                    EntityRegistry.addSpawn(EntityFairy.class, weight, 2, 4, EnumCreatureType.monster, biome);
                    break;
                }
            }
        }
    }
}
