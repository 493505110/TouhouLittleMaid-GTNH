package com.github.tartaricacid.touhoulittlemaid.entity.data.inner;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.DefaultMonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.MonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream AttackListData — use 1.7.10 entity registry names and NBT. */
public final class AttackListData {

    public static final String NBT_KEY = "MaidAttackList";
    public static final int MAX_ID_LENGTH = 256;

    private final Map<String, MonsterType> entries = new LinkedHashMap<>();
    private final Map<String, MonsterType> view = Collections.unmodifiableMap(this.entries);

    public Map<String, MonsterType> entries() {
        return this.view;
    }

    /** PORT: upstream IAttackTask#canAttack — 1.7.10 registry names are used for overrides. */
    public boolean canAttack(EntityMaid maid, EntityLivingBase target) {
        if (target == null || target == maid || !target.isEntityAlive() || target instanceof EntityPlayer) {
            return false;
        }
        if ((target instanceof IEntityOwnable ownable && hasOwner(ownable.func_152113_b()))
            || (target instanceof EntityHorse horse && hasOwner(horse.func_152119_ch()))
            || (target instanceof EntityLiving mob && mob.getCustomNameTag()
                .startsWith(IAttackTask.MAID_NO_ATTACK_TAG))
            || GeneralConfig.ignoresMaidTarget(target)) {
            return false;
        }
        String id = EntityList.getEntityString(target);
        if (id == null) {
            return false;
        }
        MonsterType type = this.entries.get(id);
        return DefaultMonsterType.canAttack(maid, target, type == null ? DefaultMonsterType.classify(target) : type);
    }

    private static boolean hasOwner(String owner) {
        return owner != null && !owner.isEmpty();
    }

    public void add(String id) {
        if (isSelectableType(id)) {
            this.entries.put(id, MonsterType.NEUTRAL);
        }
    }

    public void cycle(String id, int direction) {
        this.entries.computeIfPresent(id, (key, type) -> type.cycle(direction));
    }

    public void remove(String id) {
        this.entries.remove(id);
    }

    public static boolean isSelectableType(String id) {
        if (id.isEmpty() || id.length() > MAX_ID_LENGTH) {
            return false;
        }
        Class<?> type = EntityList.stringToClassMapping.get(id);
        return type != null && EntityLivingBase.class.isAssignableFrom(type)
            && !EntityPlayer.class.isAssignableFrom(type);
    }

    public void writeToNBT(NBTTagCompound root) {
        NBTTagCompound tag = new NBTTagCompound();
        this.entries.forEach((id, type) -> tag.setString(id, type.id()));
        root.setTag(NBT_KEY, tag);
    }

    public void readFromNBT(NBTTagCompound root) {
        this.entries.clear();
        NBTTagCompound tag = root.getCompoundTag(NBT_KEY);
        for (Object key : tag.func_150296_c()) {
            String id = (String) key;
            MonsterType type = MonsterType.fromId(tag.getString(id));
            // Keep mappings for temporarily absent mods.
            if (!id.isEmpty() && id.length() <= MAX_ID_LENGTH && type != null) {
                this.entries.put(id, type);
            }
        }
    }
}
