package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

// PORT: upstream entity/passive/MaidKillRecordManager — use Forge 1.7.10 achievements.
public final class MaidKillRecordManager {

    private static final String KILL_RECORD = "KillRecord";
    private static final String TOTAL_COUNT = "TotalCount";
    private static final String SLIME_COUNT = "Slime";
    private static final String WITHER_COUNT = "Wither";
    private static final String ENDER_DRAGON_COUNT = "EnderDragon";

    private int totalCount;
    private int slimeCount;
    private int witherCount;
    private int enderDragonCount;

    void write(NBTTagCompound tag) {
        NBTTagCompound record = new NBTTagCompound();
        record.setInteger(TOTAL_COUNT, totalCount);
        record.setInteger(SLIME_COUNT, slimeCount);
        record.setInteger(WITHER_COUNT, witherCount);
        record.setInteger(ENDER_DRAGON_COUNT, enderDragonCount);
        tag.setTag(KILL_RECORD, record);
    }

    void read(NBTTagCompound tag) {
        NBTTagCompound record = tag.getCompoundTag(KILL_RECORD);
        // Upstream 1.5.3 writes the total under KillRecord but reads TotalCount.
        totalCount = Math.max(0, record.getInteger(record.hasKey(TOTAL_COUNT, 99) ? TOTAL_COUNT : KILL_RECORD));
        slimeCount = Math.max(0, record.getInteger(SLIME_COUNT));
        witherCount = Math.max(0, record.getInteger(WITHER_COUNT));
        enderDragonCount = Math.max(0, record.getInteger(ENDER_DRAGON_COUNT));
    }

    void onTargetDeath(EntityMaid maid, EntityLivingBase target) {
        EntityLivingBase owner = maid.getOwner();
        totalCount = increment(totalCount);
        MaidAchievements.MAID_KILL_MOB.award(owner);
        if (totalCount >= 100) {
            MaidAchievements.KILL_100.award(owner);
        }
        if (target instanceof EntitySlime) {
            slimeCount = increment(slimeCount);
            if (slimeCount >= 300) {
                MaidAchievements.KILL_SLIME_300.award(owner);
            }
        } else if (target instanceof EntityWither) {
            witherCount = increment(witherCount);
            MaidAchievements.KILL_WITHER.award(owner);
        } else if (target instanceof EntityDragon) {
            enderDragonCount = increment(enderDragonCount);
            MaidAchievements.KILL_DRAGON.award(owner);
        }
    }

    private static int increment(int count) {
        return count == Integer.MAX_VALUE ? count : count + 1;
    }
}
