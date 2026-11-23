package com.github.tartaricacid.touhoulittlemaid.entity.misc;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.INpc;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream DefaultMonsterType — use the MCP revenge and last-hit targets. */
public final class DefaultMonsterType {

    private DefaultMonsterType() {}

    public static MonsterType classify(EntityLivingBase target) {
        if (target instanceof IMob || target instanceof EntityDragon) {
            return MonsterType.HOSTILE;
        }
        return target instanceof EntityTameable || target instanceof INpc ? MonsterType.FRIENDLY : MonsterType.NEUTRAL;
    }

    public static boolean canAttack(EntityMaid maid, EntityLivingBase target, MonsterType type) {
        return switch (type) {
            case FRIENDLY -> false;
            case NEUTRAL -> maid.getAITarget() == target || ownerFoughtTarget(maid, target);
            case HOSTILE -> true;
        };
    }

    private static boolean ownerFoughtTarget(EntityMaid maid, EntityLivingBase target) {
        return maid.getOwner() instanceof EntityPlayer owner
            && (owner.getAITarget() == target || owner.getLastAttacker() == target);
    }
}
