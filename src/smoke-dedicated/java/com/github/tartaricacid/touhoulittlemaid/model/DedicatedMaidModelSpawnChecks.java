package com.github.tartaricacid.touhoulittlemaid.model;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** Checks model selection against the metadata that the production dedicated server loaded. */
public final class DedicatedMaidModelSpawnChecks {

    private DedicatedMaidModelSpawnChecks() {}

    public static int check(WorldServer world) {
        var available = MaidModelSpawnCatalog.modelIds();
        EntityMaid smartSlabProbe = new EntityMaid(world);
        int followRangeModifiers = smartSlabProbe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .func_111122_c()
            .size();
        smartSlabProbe.initializeSpawnModel();
        require(
            smartSlabProbe.getEntityAttribute(SharedMonsterAttributes.followRange)
                .func_111122_c()
                .size() == followRangeModifiers,
            "Smart Slab model selection does not run extra EntityLiving spawn modifiers");
        if (available.isEmpty()) {
            require(MaidSkins.DEFAULT.equals(smartSlabProbe.getSkinId()), "empty catalog retains the default skin");
        } else {
            require(
                available.contains(smartSlabProbe.getSkinId()),
                "selected skin exists in the loaded server model catalog");
        }
        smartSlabProbe.setDead();

        EntityMaid spawnEggProbe = new EntityMaid(world);
        spawnEggProbe.onSpawnWithEgg(null);
        if (!available.isEmpty()) {
            require(
                available.contains(spawnEggProbe.getSkinId()),
                "native spawn egg initialization selects a catalog model");
        }
        String selected = spawnEggProbe.getSkinId();
        NBTTagCompound snapshot = new NBTTagCompound();
        spawnEggProbe.writeToNBT(snapshot);
        EntityMaid restored = new EntityMaid(world);
        restored.readFromNBT(snapshot);
        require(selected.equals(restored.getSkinId()), "DATA_SKIN persists without rerolling on NBT load");
        spawnEggProbe.setDead();
        restored.setDead();
        return 4;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("dedicated maid model spawn: " + message);
    }
}
