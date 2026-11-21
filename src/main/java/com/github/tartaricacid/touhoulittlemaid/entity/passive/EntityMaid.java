package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPanic;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidSit;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ItemOwnerConversionTool;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

/**
 * Minimal maid entity for milestone P1.
 *
 * <p>
 * Upstream {@code EntityMaid} extends {@code TamableAnimal} and drives
 * following through {@code MaidFollowOwnerTask} on a Brain. The 1.7.10 port
 * mirrors that task's thresholds (restrict radius 8, start 6, teleport 10,
 * stop 2) in {@link EntityAIMaidFollowOwner}.
 * </p>
 *
 * <p>
 * PORT: upstream {@code entity/passive/EntityMaid.java}.
 * </p>
 */
public class EntityMaid extends EntityTameable {

    /** Upstream {@code MaidFollowOwnerTask(0.5f, 2)} on a 0.7 base speed. */
    public static final double FOLLOW_SPEED = 1.0D;
    /** Upstream restrict radius default (MaidNonHomeRange = 8). */
    public static final int RESTRICT_RADIUS = 8;
    /** EntityTameable uses 16 (flags) and 17 (owner uuid). */
    private static final int DATA_TASK_ID = 18;
    private static final int DATA_FLAGS = 19;
    private static final int DATA_SKIN = 20;
    private static final int DATA_EXPERIENCE = 21;
    private static final int DATA_FAVORABILITY = 22;
    private static final int DATA_SCHEDULE = 23;
    private static final int DATA_CONFIG = 24;
    private static final int DATA_SOUND_PACK = 25;
    private static final int DATA_BACKPACK = 26;
    private static final byte FLAG_HOME = 1;
    private static final byte FLAG_PICKUP = 2;
    private static final byte FLAG_RIDEABLE = 4;
    private static final String TASK_NBT = "MaidTask";
    private static final String FLAGS_NBT = "MaidFlags";
    private static final String SKIN_NBT = "MaidSkin";
    private static final String INVENTORY_NBT = "MaidInventory";
    private static final String EXPERIENCE_NBT = "MaidExperience";
    private static final String FAVORABILITY_NBT = "MaidFavorability";
    private static final String SCHEDULE_NBT = "MaidScheduleMode";
    private static final String CONFIG_NBT = "MaidSubConfig";
    private static final String SOUND_PACK_NBT = "MaidSoundPack";
    private static final String BACKPACK_NBT = "MaidBackpack";
    private static final String INVULNERABLE_NBT = "MaidInvulnerable";
    private static final String SCHEDULE_POS_NBT = "MaidSchedulePos";
    private static final String SCHEDULE_WORK_NBT = "Work";
    private static final String SCHEDULE_IDLE_NBT = "Idle";
    private static final String SCHEDULE_REST_NBT = "Rest";
    private static final String SCHEDULE_DIMENSION_NBT = "Dimension";
    private static final String SCHEDULE_CONFIGURED_NBT = "Configured";

    /**
     * PORT: upstream {@code SchedulePos}. The full class handles area
     * restriction and routing; until the schedule brain lands only the three
     * recorded points (written by the Kappa Compass) are kept.
     */
    private int[] scheduleWorkPos;
    private int[] scheduleIdlePos;
    private int[] scheduleRestPos;
    private int scheduleDimension = Integer.MIN_VALUE;
    private boolean scheduleConfigured;

    /**
     * PORT: 1.7.10 {@code Entity} has no {@code setEntityInvulnerable}; the
     * substitute jizo sets this flag and {@link #isEntityInvulnerable()} reads
     * it.
     */
    private boolean maidInvulnerable;

    /** Upstream {@code MaidConfigManager} defaults: all toggles on, sound 100%, pickup ALL. */
    public static final int DEFAULT_CONFIG = 0xABF;
    private static final int CONFIG_SHOW_BACKPACK = 1;
    private static final int CONFIG_SHOW_BACK_ITEM = 1 << 1;
    private static final int CONFIG_CHAT_BUBBLE = 1 << 2;
    private static final int CONFIG_OPEN_DOOR = 1 << 3;
    private static final int CONFIG_OPEN_FENCE_GATE = 1 << 4;
    private static final int CONFIG_ACTIVE_CLIMBING = 1 << 5;
    private static final int CONFIG_PICK_TYPE_SHIFT = 6;
    private static final int CONFIG_SOUND_FREQ_SHIFT = 8;

    /** 1.7.10 {@code EntityLookHelper} / 1.20 {@code LookControl} per-tick head turn. */
    private static final float HEAD_LOOK_SPEED = 10.0F;

    /** Upstream {@code FavorabilityManager} level thresholds. */
    private static final int FAVORABILITY_LEVEL_1 = 64;
    private static final int FAVORABILITY_LEVEL_2 = 192;
    private static final int FAVORABILITY_LEVEL_3 = 384;

    private final MaidInventory maidInventory = new MaidInventory(this);
    private final MaidBrain brain = new MaidBrain(this);
    private MaidAnimatable animatable;
    private EntityAIBase taskAI;
    /** Remaining ticks of the PANIC activity; see {@link MaidBrain}. */
    private int panicTicks;
    private Entity panicSource;
    /** Set only while {@link #attackEntityFrom} runs, so {@code getHurtSound} can see it. */
    private DamageSource lastDamageSource;
    private int playerHurtSoundCooldown;
    /** Client-side mirror of the equipment slots, pushed by MaidEquipmentMessage. */
    private ItemStack[] lastSyncedEquipment;

    /**
     * PORT: upstream renders {@code yHeadRot}, which the 1.20 client keeps
     * updating through its own look control. 1.7.10 ships the head yaw with
     * {@code S19PacketEntityHeadLook}, but the tracker only sends a packet
     * once the server value moved by 4/256 of a turn (~5.6 degrees), and the
     * packet is applied as an immediate step. Easing toward that value at the
     * 10-degrees-per-tick look speed keeps the head turning smoothly, the way
     * the upstream client does.
     */
    private float clientHeadYawTarget;
    /** Whether a head-look value has been recorded for the client. */
    private boolean clientHeadYawTargetSet;

    /**
     * PORT: {@code EntityLiving.isAIEnabled()} returns false by default and
     * {@code EntityCreature} does not override it, so a custom creature gets
     * no {@code EntityAIBase} ticking at all. Vanilla mobs (wolf, zombie,
     * ...) override this; the maid must too.
     */
    @Override
    protected boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TASK_ID, TaskIdle.ID);
        // Upstream defaults: pickup and riding enabled, home mode off.
        this.dataWatcher.addObject(DATA_FLAGS, (byte) (FLAG_PICKUP | FLAG_RIDEABLE));
        this.dataWatcher.addObject(DATA_SKIN, MaidSkins.DEFAULT);
        this.dataWatcher.addObject(DATA_EXPERIENCE, 0);
        this.dataWatcher.addObject(DATA_FAVORABILITY, 0);
        this.dataWatcher.addObject(DATA_SCHEDULE, (byte) MaidSchedule.DAY.ordinal());
        this.dataWatcher.addObject(DATA_CONFIG, DEFAULT_CONFIG);
        this.dataWatcher.addObject(DATA_SOUND_PACK, MaidSoundPacks.randomInitial(this.rand));
        this.dataWatcher.addObject(DATA_BACKPACK, "");
    }

    /** Upstream {@code DATA_SOUND_PACK_ID}. */
    public String getSoundPackId() {
        return this.dataWatcher.getWatchableObjectString(DATA_SOUND_PACK);
    }

    public void setSoundPackId(String id) {
        if (MaidSoundPacks.exists(id)) {
            this.dataWatcher.updateObject(DATA_SOUND_PACK, id);
        }
    }

    public String getSkinId() {
        return this.dataWatcher.getWatchableObjectString(DATA_SKIN);
    }

    public void setSkinId(String id) {
        if (id != null && !id.isEmpty()) {
            this.dataWatcher.updateObject(DATA_SKIN, id);
        }
    }

    public int getExperience() {
        return this.dataWatcher.getWatchableObjectInt(DATA_EXPERIENCE);
    }

    public void setExperience(int experience) {
        this.dataWatcher.updateObject(DATA_EXPERIENCE, Math.max(0, experience));
    }

    public int getFavorability() {
        return this.dataWatcher.getWatchableObjectInt(DATA_FAVORABILITY);
    }

    public void setFavorability(int favorability) {
        this.dataWatcher.updateObject(DATA_FAVORABILITY, Math.max(0, favorability));
    }

    /** PORT: upstream {@code FavorabilityManager#getLevel}. */
    public int getFavorabilityLevel() {
        int favorability = getFavorability();
        if (favorability < FAVORABILITY_LEVEL_1) {
            return 0;
        }
        if (favorability < FAVORABILITY_LEVEL_2) {
            return 1;
        }
        return favorability < FAVORABILITY_LEVEL_3 ? 2 : 3;
    }

    /** PORT: upstream {@code FavorabilityManager#getLevelPercent}. */
    public double getFavorabilityLevelPercent() {
        int favorability = getFavorability();
        if (favorability < FAVORABILITY_LEVEL_1) {
            return favorability / (double) FAVORABILITY_LEVEL_1;
        }
        if (favorability < FAVORABILITY_LEVEL_2) {
            return (favorability - FAVORABILITY_LEVEL_1) / (double) (FAVORABILITY_LEVEL_2 - FAVORABILITY_LEVEL_1);
        }
        if (favorability < FAVORABILITY_LEVEL_3) {
            return (favorability - FAVORABILITY_LEVEL_2) / (double) (FAVORABILITY_LEVEL_3 - FAVORABILITY_LEVEL_2);
        }
        return 0.0D;
    }

    public MaidSchedule getSchedule() {
        return MaidSchedule.byOrdinal(this.dataWatcher.getWatchableObjectByte(DATA_SCHEDULE));
    }

    public void setSchedule(MaidSchedule schedule) {
        this.dataWatcher.updateObject(DATA_SCHEDULE, (byte) schedule.ordinal());
    }

    public int getSubConfig() {
        return this.dataWatcher.getWatchableObjectInt(DATA_CONFIG);
    }

    public void setSubConfig(int config) {
        this.dataWatcher.updateObject(DATA_CONFIG, config);
    }

    private boolean getConfigBit(int bit) {
        return (getSubConfig() & bit) != 0;
    }

    private void setConfigBit(int bit, boolean value) {
        int config = getSubConfig();
        setSubConfig(value ? config | bit : config & ~bit);
    }

    public boolean isShowBackpack() {
        return getConfigBit(CONFIG_SHOW_BACKPACK);
    }

    public void setShowBackpack(boolean value) {
        setConfigBit(CONFIG_SHOW_BACKPACK, value);
    }

    public boolean isShowBackItem() {
        return getConfigBit(CONFIG_SHOW_BACK_ITEM);
    }

    public void setShowBackItem(boolean value) {
        setConfigBit(CONFIG_SHOW_BACK_ITEM, value);
    }

    public boolean isChatBubbleShow() {
        return getConfigBit(CONFIG_CHAT_BUBBLE);
    }

    public void setChatBubbleShow(boolean value) {
        setConfigBit(CONFIG_CHAT_BUBBLE, value);
    }

    public boolean isOpenDoor() {
        return getConfigBit(CONFIG_OPEN_DOOR);
    }

    public void setOpenDoor(boolean value) {
        setConfigBit(CONFIG_OPEN_DOOR, value);
    }

    public boolean isOpenFenceGate() {
        return getConfigBit(CONFIG_OPEN_FENCE_GATE);
    }

    public void setOpenFenceGate(boolean value) {
        setConfigBit(CONFIG_OPEN_FENCE_GATE, value);
    }

    public boolean isActiveClimbing() {
        return getConfigBit(CONFIG_ACTIVE_CLIMBING);
    }

    public void setActiveClimbing(boolean value) {
        setConfigBit(CONFIG_ACTIVE_CLIMBING, value);
    }

    public float getSoundFreq() {
        return ((getSubConfig() >> CONFIG_SOUND_FREQ_SHIFT) & 0xF) / 10.0F;
    }

    /** Stores the value in tenths so the config int stays the single sync source. */
    public void setSoundFreq(float value) {
        float clamped = Math.max(0.0F, Math.min(1.0F, value));
        int tenths = Math.round(clamped * 10.0F);
        int config = getSubConfig() & ~(0xF << CONFIG_SOUND_FREQ_SHIFT);
        setSubConfig(config | (tenths << CONFIG_SOUND_FREQ_SHIFT));
    }

    public PickType getPickupType() {
        return PickType.byOrdinal((getSubConfig() >> CONFIG_PICK_TYPE_SHIFT) & 0x3);
    }

    public void setPickupType(PickType type) {
        int config = getSubConfig() & ~(0x3 << CONFIG_PICK_TYPE_SHIFT);
        setSubConfig(config | (type.ordinal() << CONFIG_PICK_TYPE_SHIFT));
    }

    private boolean hasFlag(byte flag) {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & flag) != 0;
    }

    private void setFlag(byte flag, boolean value) {
        byte flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        flags = (byte) (value ? flags | flag : flags & ~flag);
        this.dataWatcher.updateObject(DATA_FLAGS, flags);
    }

    public byte getFlags() {
        return this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
    }

    public void setFlags(byte flags) {
        this.dataWatcher.updateObject(DATA_FLAGS, flags);
    }

    /** Upstream home mode: the maid stops following and stays around home. */
    public boolean isHomeMode() {
        return hasFlag(FLAG_HOME);
    }

    public void setHomeMode(boolean value) {
        setFlag(FLAG_HOME, value);
    }

    public boolean isPickupEnabled() {
        return hasFlag(FLAG_PICKUP);
    }

    public void setPickupEnabled(boolean value) {
        setFlag(FLAG_PICKUP, value);
    }

    public boolean isRideable() {
        return hasFlag(FLAG_RIDEABLE);
    }

    public void setRideable(boolean value) {
        setFlag(FLAG_RIDEABLE, value);
    }

    /** PORT: upstream {@code isOwnedBy}; 1.7.10 exposes the mapped owner check. */
    public boolean isOwnedBy(net.minecraft.entity.EntityLivingBase player) {
        return func_152114_e(player);
    }

    public MaidInventory getMaidInventory() {
        return this.maidInventory;
    }

    /** Client-side animation wrapper; only touched by the renderer. */
    public MaidAnimatable getAnimatable() {
        if (this.animatable == null) {
            this.animatable = new MaidAnimatable(this);
        }
        return this.animatable;
    }

    /** PORT: upstream {@code EntityMaid#getMaidBackpackType}. */
    public IMaidBackpack getMaidBackpackType() {
        IMaidBackpack backpack = BackpackManager.find(getMaidBackpackId());
        if (backpack == null) {
            backpack = BackpackManager.getEmptyBackpack();
        }
        return backpack;
    }

    public boolean isMaidInvulnerable() {
        return this.maidInvulnerable;
    }

    public void setMaidInvulnerable(boolean invulnerable) {
        this.maidInvulnerable = invulnerable;
    }

    @Override
    public boolean isEntityInvulnerable() {
        return this.maidInvulnerable || super.isEntityInvulnerable();
    }

    public String getMaidBackpackId() {
        return this.dataWatcher.getWatchableObjectString(DATA_BACKPACK);
    }

    public void setMaidBackpackId(String id) {
        this.dataWatcher.updateObject(DATA_BACKPACK, id == null ? "" : id);
    }

    /**
     * First inventory index that cannot be used with the current backpack;
     * mirrors upstream {@code getAvailableMaxContainerIndex}.
     */
    public int getAvailableBackpackIndex() {
        IMaidBackpack backpack = getMaidBackpackType();
        int max = backpack == null ? MaidInventory.EQUIPMENT_SLOTS : backpack.getAvailableMaxContainerIndex();
        return Math.max(MaidInventory.EQUIPMENT_SLOTS, Math.min(max, MaidInventory.SIZE));
    }

    /**
     * PORT: upstream {@code SchedulePos#setWorkPos / setIdlePos / setSleepPos}.
     * Accepts the {@code work} / {@code idle} / {@code rest} keys used by the
     * Kappa Compass item.
     */
    public void setSchedulePoint(String type, int x, int y, int z) {
        int[] pos = new int[] { x, y, z };
        if ("work".equals(type)) {
            this.scheduleWorkPos = pos;
        } else if ("idle".equals(type)) {
            this.scheduleIdlePos = pos;
        } else if ("rest".equals(type)) {
            this.scheduleRestPos = pos;
        }
    }

    public int[] getSchedulePoint(String type) {
        if ("work".equals(type)) {
            return this.scheduleWorkPos;
        }
        if ("idle".equals(type)) {
            return this.scheduleIdlePos;
        }
        if ("rest".equals(type)) {
            return this.scheduleRestPos;
        }
        return null;
    }

    public void clearSchedulePoints() {
        this.scheduleWorkPos = null;
        this.scheduleIdlePos = null;
        this.scheduleRestPos = null;
        this.scheduleDimension = Integer.MIN_VALUE;
        this.scheduleConfigured = false;
    }

    public void setScheduleDimension(int dimension) {
        this.scheduleDimension = dimension;
    }

    public int getScheduleDimension() {
        return this.scheduleDimension;
    }

    public void setScheduleConfigured(boolean configured) {
        this.scheduleConfigured = configured;
    }

    public boolean isScheduleConfigured() {
        return this.scheduleConfigured;
    }

    @Override
    public ItemStack getHeldItem() {
        return this.maidInventory.getStackInSlot(MaidInventory.MAIN_HAND);
    }

    /**
     * PORT: {@code EntityLivingBase.attackEntityAsMob} is an empty stub on
     * 1.7.10 (it only records the last attacker and returns false); the real
     * implementation lives in {@code EntityMob}. The maid is not a mob, so the
     * damage application has to be reimplemented here.
     */
    @Override
    public boolean attackEntityAsMob(net.minecraft.entity.Entity target) {
        setLastAttacker(target);
        // PORT: EntityMob does this for mobs; the maid is not a mob, so the
        // arm swing (and therefore the swing animation state) needs it here.
        swingItem();
        float damage = (float) getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
        return target.attackEntityFrom(DamageSource.causeMobDamage(this), damage);
    }

    public String getTaskId() {
        return this.dataWatcher.getWatchableObjectString(DATA_TASK_ID);
    }

    /**
     * Switches the active maid task. Returns false for unknown ids so the
     * command layer can report it without changing state. The id lives in the
     * DataWatcher so clients see the change without a custom packet.
     */
    public boolean setTask(String id) {
        if (MaidTaskManager.get(id) == null) {
            return false;
        }
        this.dataWatcher.updateObject(DATA_TASK_ID, id);
        setupTaskAI();
        return true;
    }

    private void setupTaskAI() {
        if (this.taskAI != null) {
            this.tasks.removeTask(this.taskAI);
            this.taskAI = null;
        }
        IMaidTask task = getTask();
        if (task != null) {
            this.taskAI = task.createTask(this);
        }
        // PORT: upstream only runs task behaviours inside Activity.WORK, so the
        // work AI is attached only while the brain is in that activity.
        if (this.taskAI != null && this.brain.getActivity() == MaidActivity.WORK) {
            this.tasks.addTask(4, this.taskAI);
        }
    }

    /** PORT: upstream {@code EntityMaid#getBrain()}. */
    public MaidBrain getBrain() {
        return this.brain;
    }

    /** PORT: upstream {@code EntityMaid#getTask()}, falling back to idle. */
    public IMaidTask getTask() {
        IMaidTask task = MaidTaskManager.get(getTaskId());
        return task == null ? MaidTaskManager.get(TaskIdle.ID) : task;
    }

    /**
     * Called by {@link MaidBrain} when the scheduled activity changes. The
     * work AI (priority 4) is the only activity-scoped AI so far; CORE
     * follow/sit/swim/wander stay permanently registered.
     */
    public void onActivityChanged(MaidActivity activity) {
        if (this.taskAI == null) {
            return;
        }
        if (activity == MaidActivity.WORK) {
            // Priority 4: the always-on follow AI (priority 3, upstream
            // Activity.CORE) takes precedence while it has a target.
            this.tasks.addTask(4, this.taskAI);
        } else {
            this.tasks.removeTask(this.taskAI);
        }
    }

    public boolean isPanicActive() {
        return this.panicTicks > 0;
    }

    public int getPanicTicks() {
        return this.panicTicks;
    }

    public void setPanicTicks(int ticks) {
        this.panicTicks = ticks;
    }

    public Entity getPanicSource() {
        return this.panicSource;
    }

    public void setPanicSource(Entity source) {
        this.panicSource = source;
    }

    private static void writeSchedulePoint(NBTTagCompound tag, String key, int[] pos) {
        if (pos != null) {
            tag.setIntArray(key, pos);
        }
    }

    private static int[] readSchedulePoint(NBTTagCompound tag, String key) {
        if (!tag.hasKey(key)) {
            return null;
        }
        int[] pos = tag.getIntArray(key);
        return pos != null && pos.length == 3 ? pos : null;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString(TASK_NBT, getTaskId());
        tag.setByte(FLAGS_NBT, this.dataWatcher.getWatchableObjectByte(DATA_FLAGS));
        tag.setString(SKIN_NBT, getSkinId());
        tag.setString(SOUND_PACK_NBT, getSoundPackId());
        tag.setString(BACKPACK_NBT, getMaidBackpackId());
        tag.setBoolean(INVULNERABLE_NBT, this.maidInvulnerable);
        tag.setInteger(EXPERIENCE_NBT, getExperience());
        tag.setInteger(FAVORABILITY_NBT, getFavorability());
        tag.setString(SCHEDULE_NBT, getSchedule().name());
        tag.setInteger(CONFIG_NBT, getSubConfig());
        NBTTagCompound schedulePos = new NBTTagCompound();
        writeSchedulePoint(schedulePos, SCHEDULE_WORK_NBT, this.scheduleWorkPos);
        writeSchedulePoint(schedulePos, SCHEDULE_IDLE_NBT, this.scheduleIdlePos);
        writeSchedulePoint(schedulePos, SCHEDULE_REST_NBT, this.scheduleRestPos);
        if (this.scheduleDimension != Integer.MIN_VALUE) {
            schedulePos.setInteger(SCHEDULE_DIMENSION_NBT, this.scheduleDimension);
        }
        schedulePos.setBoolean(SCHEDULE_CONFIGURED_NBT, this.scheduleConfigured);
        tag.setTag(SCHEDULE_POS_NBT, schedulePos);
        NBTTagList items = new NBTTagList();
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maidInventory.getStackInSlot(slot);
            if (stack != null) {
                NBTTagCompound item = new NBTTagCompound();
                item.setByte("Slot", (byte) slot);
                stack.writeToNBT(item);
                items.appendTag(item);
            }
        }
        tag.setTag(INVENTORY_NBT, items);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        String saved = tag.getString(TASK_NBT);
        if (!saved.isEmpty() && MaidTaskManager.get(saved) != null) {
            this.dataWatcher.updateObject(DATA_TASK_ID, saved);
        }
        this.dataWatcher.updateObject(DATA_FLAGS, tag.getByte(FLAGS_NBT));
        String skin = tag.getString(SKIN_NBT);
        if (!skin.isEmpty()) {
            this.dataWatcher.updateObject(DATA_SKIN, skin);
        }
        String soundPack = tag.getString(SOUND_PACK_NBT);
        if (MaidSoundPacks.exists(soundPack)) {
            this.dataWatcher.updateObject(DATA_SOUND_PACK, soundPack);
        }
        String backpack = tag.getString(BACKPACK_NBT);
        if (BackpackManager.find(backpack) != null) {
            this.dataWatcher.updateObject(DATA_BACKPACK, backpack);
        }
        this.maidInvulnerable = tag.getBoolean(INVULNERABLE_NBT);
        this.dataWatcher.updateObject(DATA_EXPERIENCE, Math.max(0, tag.getInteger(EXPERIENCE_NBT)));
        this.dataWatcher.updateObject(DATA_FAVORABILITY, Math.max(0, tag.getInteger(FAVORABILITY_NBT)));
        String schedule = tag.getString(SCHEDULE_NBT);
        if (!schedule.isEmpty()) {
            try {
                this.dataWatcher.updateObject(
                    DATA_SCHEDULE,
                    (byte) MaidSchedule.valueOf(schedule)
                        .ordinal());
            } catch (IllegalArgumentException ignored) {
                // Unknown schedule name in an edited save: keep DAY.
            }
        }
        if (tag.hasKey(SCHEDULE_POS_NBT)) {
            NBTTagCompound schedulePos = tag.getCompoundTag(SCHEDULE_POS_NBT);
            this.scheduleWorkPos = readSchedulePoint(schedulePos, SCHEDULE_WORK_NBT);
            this.scheduleIdlePos = readSchedulePoint(schedulePos, SCHEDULE_IDLE_NBT);
            this.scheduleRestPos = readSchedulePoint(schedulePos, SCHEDULE_REST_NBT);
            this.scheduleDimension = schedulePos.hasKey(SCHEDULE_DIMENSION_NBT)
                ? schedulePos.getInteger(SCHEDULE_DIMENSION_NBT)
                : Integer.MIN_VALUE;
            this.scheduleConfigured = schedulePos.getBoolean(SCHEDULE_CONFIGURED_NBT);
        }
        if (tag.hasKey(CONFIG_NBT)) {
            this.dataWatcher.updateObject(DATA_CONFIG, tag.getInteger(CONFIG_NBT));
        }
        NBTTagList items = tag.getTagList(INVENTORY_NBT, 10);
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound item = items.getCompoundTagAt(i);
            int slot = item.getByte("Slot") & 255;
            if (slot < MaidInventory.SIZE) {
                this.maidInventory.setInventorySlotContents(slot, ItemStack.loadItemStackFromNBT(item));
            }
        }
        // The constructor installed the default task; rebuild for the saved id.
        setupTaskAI();
    }

    @Override
    public void onDeath(DamageSource source) {
        if (!this.worldObj.isRemote) {
            EntityLivingBase owner = getOwner();
            if (owner instanceof EntityPlayer) {
                // PORT: upstream collects the maid inventory, backpack and film
                // in an EntityTombstone. Pet-bed and MaidWorldData bookkeeping
                // are not ported.
                EntityTombstone tombstone = new EntityTombstone(
                    this.worldObj,
                    ((EntityPlayer) owner).getUniqueID()
                        .toString(),
                    this.posX,
                    this.posY,
                    this.posZ);
                tombstone.setMaidName(getCommandSenderName());
                for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                    ItemStack stack = this.maidInventory.getStackInSlot(slot);
                    if (stack != null) {
                        tombstone.insertItem(stack);
                        this.maidInventory.setInventorySlotContents(slot, null);
                    }
                }
                tombstone.insertItem(ItemFilm.maidToFilm(this));
                this.worldObj.spawnEntityInWorld(tombstone);
            } else {
                for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                    ItemStack stack = this.maidInventory.getStackInSlot(slot);
                    if (stack != null) {
                        entityDropItem(stack, 0.0F);
                    }
                }
                entityDropItem(ItemFilm.maidToFilm(this), 0.0F);
            }
        }
        super.onDeath(source);
    }

    /**
     * PORT: upstream plays maid voices as custom OpenAL buffers selected by the
     * synced sound-pack id. 1.7.10 resolves sound names through sounds.json, so
     * each voice pack has its own name prefix ({@code maid.<pack>.<category>.<event>})
     * generated by {@code scripts/gen-sounds-json.py}.
     */
    private String maidSound(String category, String event) {
        return MaidSoundPacks.soundName(getSoundPackId(), category, event);
    }

    /** Resolves a task voice path such as {@code "environment.rain"}. */
    private String maidSound(String eventPath) {
        int dot = eventPath.indexOf('.');
        if (dot < 0) {
            return maidSound("mode", eventPath);
        }
        return maidSound(eventPath.substring(0, dot), eventPath.substring(dot + 1));
    }

    /**
     * PORT: upstream {@code MaidSoundFreqEvent} rolls the per-maid
     * {@code soundFrequency} times the global percentage on the client and
     * drops the sound. 1.7.10 has no client-side sound event to hook, so the
     * roll happens once on the server before the sound packet is broadcast.
     */
    @Override
    public void playSound(String name, float volume, float pitch) {
        if (name != null && name.startsWith(TouhouLittleMaid.MOD_ID + ":maid.")
            && !this.worldObj.isRemote
            && (MaidBaubleHelper.isMuted(this) || !isSoundAllowed())) {
            return;
        }
        super.playSound(name, volume, pitch);
    }

    private boolean isSoundAllowed() {
        float frequency = getSoundFreq() * GeneralConfig.globalMaidSoundFrequency / 100.0F;
        return frequency >= 1.0F || this.rand.nextFloat() < frequency;
    }

    /** PORT: upstream {@code getAmbientSound()} delegates to the current task. */
    @Override
    protected String getLivingSound() {
        IMaidTask task = MaidTaskManager.get(getTaskId());
        String ambient = task == null ? null : task.getAmbientSound(this);
        return ambient == null ? maidSound("mode", "idle") : maidSound(ambient);
    }

    /**
     * PORT: upstream {@code getHurtSound(DamageSource)} returns the matching
     * variant. 1.7.10 calls {@code getHurtSound()} without the source, so the
     * source is stashed for the duration of {@link #attackEntityFrom}.
     */
    @Override
    protected String getHurtSound() {
        DamageSource source = this.lastDamageSource;
        if (source != null) {
            if (source.isFireDamage()) {
                return maidSound("ai", "hurt_fire");
            }
            if (source.getEntity() instanceof EntityPlayer && this.playerHurtSoundCooldown <= 0) {
                this.playerHurtSoundCooldown = 120;
                return maidSound("ai", "hurt_player");
            }
        }
        return maidSound("ai", "hurt");
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote && MaidBaubleHelper.onInjured(this, source, amount)) {
            return false;
        }
        this.lastDamageSource = source;
        boolean hurt;
        try {
            hurt = super.attackEntityFrom(source, amount);
        } finally {
            this.lastDamageSource = null;
        }
        if (hurt && !this.worldObj.isRemote) {
            Entity attacker = source.getEntity() != null ? source.getEntity() : source.getSourceOfDamage();
            this.brain.startPanic(attacker);
        }
        return hurt;
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (this.playerHurtSoundCooldown > 0) {
            --this.playerHurtSoundCooldown;
        }
        if (!this.worldObj.isRemote) {
            this.brain.tick();
            syncEquipment();
            WirelessIOHelper.tick(this);
            MaidBaubleHelper.tick(this);
        } else if (this.clientHeadYawTargetSet) {
            this.rotationYawHead = approachRotation(this.rotationYawHead, this.clientHeadYawTarget, HEAD_LOOK_SPEED);
        }
    }

    /**
     * PORT: the 1.20 client runs the look control itself and turns the head by
     * 10 degrees per tick. 1.7.10 sends the head yaw only every ~5.6 degrees
     * and applies it as a step, so remember the synced value as a target and
     * let the local tick ease toward it instead of snapping.
     */
    @Override
    public void setRotationYawHead(float rotation) {
        if (this.worldObj != null && this.worldObj.isRemote) {
            this.clientHeadYawTarget = rotation;
            this.clientHeadYawTargetSet = true;
            return;
        }
        super.setRotationYawHead(rotation);
    }

    private static float approachRotation(float current, float target, float maxStep) {
        float delta = MathHelper.wrapAngleTo180_float(target - current);
        if (delta > maxStep) {
            delta = maxStep;
        } else if (delta < -maxStep) {
            delta = -maxStep;
        }
        return current + delta;
    }

    /**
     * 1.7.10 does not sync non-player inventories on its own: the container
     * only pushes slots while the GUI is open. Push the six equipment slots
     * whenever they change so the client-side animation overlays see them.
     */
    private void syncEquipment() {
        boolean changed = this.lastSyncedEquipment == null;
        if (!changed) {
            for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
                if (!ItemStack
                    .areItemStacksEqual(this.lastSyncedEquipment[slot], this.maidInventory.getStackInSlot(slot))) {
                    changed = true;
                    break;
                }
            }
        }
        if (!changed) {
            return;
        }
        this.lastSyncedEquipment = new ItemStack[MaidInventory.EQUIPMENT_SLOTS];
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            ItemStack stack = this.maidInventory.getStackInSlot(slot);
            this.lastSyncedEquipment[slot] = stack == null ? null : stack.copy();
        }
        MaidEquipmentMessage message = MaidEquipmentMessage.of(this);
        for (Object object : this.worldObj.playerEntities) {
            if (!(object instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) object;
            if (player.getDistanceSqToEntity(this) <= 80.0D * 80.0D) {
                CommonProxy.NETWORK.sendTo(message, player);
            }
        }
    }

    @Override
    protected String getDeathSound() {
        return maidSound("ai", "death");
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    public EntityMaid(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        getNavigator().setAvoidsWater(true);

        tasks.addTask(1, new EntityAISwimming(this));
        // PORT: vanilla EntityAISit cannot be used here. Its private commanded
        // flag is write-only, it blocks follow through EntityAITasks.canUse,
        // and it cannot be toggled back off deterministically.
        tasks.addTask(2, new EntityAIMaidSit(this));
        // PORT: upstream PANIC activity (MaidRunAwayTask); the brain raises the
        // panic window, this AI only does the actual fleeing.
        tasks.addTask(2, new EntityAIMaidPanic(this));
        // PORT: upstream registers MaidFollowOwnerTask in Activity.CORE, where
        // it runs alongside the task activity and is only suppressed by home
        // mode / sitting. Keep it always on instead of modelling follow as a
        // selectable task.
        tasks.addTask(3, new EntityAIMaidFollowOwner(this));
        setupTaskAI();
        tasks.addTask(6, new EntityAIWander(this, 1.0D));
        tasks.addTask(7, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        // 1.20 base 0.7 * follow speedModifier 0.5.
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
        // PORT: EntityCreature does not register attack damage; register it
        // before touching it or getEntityAttribute returns null.
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    /**
     * Temporary interaction until the maid GUI lands: first click tames,
     * owner click toggles sitting.
     */
    @Override
    public boolean interact(EntityPlayer player) {
        if (worldObj.isRemote) {
            return super.interact(player);
        }
        EntityLivingBase owner = getOwner();
        if (owner == null) {
            setMaidOwner(player);
            worldObj.playSoundAtEntity(player, maidSound("ai", "tamed"), 1.0F, 1.0F);
            player.addChatMessage(new net.minecraft.util.ChatComponentText("Maid tamed"));
            return true;
        }
        if (owner == player) {
            if (handleBackpackInteraction(player)) {
                return true;
            }
            // Upstream opens the maid GUI on interaction; there is no
            // sneak-click sit toggle.
            player.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.MAIN, worldObj, getEntityId(), 0, 0);
            return true;
        }
        // PORT: upstream {@code tameMaid} NTR branch: a non-owner holding the
        // owner conversion tool transfers ownership instead of failing.
        if (player.getHeldItem() != null && player.getHeldItem()
            .getItem() instanceof ItemOwnerConversionTool) {
            setMaidOwner(player);
            if (!player.capabilities.isCreativeMode) {
                --player.getHeldItem().stackSize;
            }
            worldObj.playSoundAtEntity(player, maidSound("ai", "tamed"), 1.0F, 1.0F);
            player.addChatMessage(
                new ChatComponentTranslation("message.touhou_little_maid.owner_conversion_tool.success"));
            return true;
        }
        player.addChatMessage(
            new net.minecraft.util.ChatComponentText("Maid is owned by " + owner.getCommandSenderName() + ", not you"));
        return super.interact(player);
    }

    /**
     * PORT: upstream {@code HandleBackpackEvent}. Shears take the backpack off
     * (dropping items past the empty capacity), a backpack item puts one on,
     * and a swapped backpack is returned to the player. Upstream also applies a
     * 20-tick cooldown and fires an advancement trigger; neither is needed yet.
     */
    private boolean handleBackpackInteraction(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held == null) {
            return false;
        }
        IMaidBackpack empty = BackpackManager.getEmptyBackpack();
        IMaidBackpack current = getMaidBackpackType();
        if (held.getItem() instanceof ItemShears) {
            if (current == null || current == empty) {
                return false;
            }
            dropInventoryFrom(empty == null ? MaidInventory.EQUIPMENT_SLOTS : empty.getAvailableMaxContainerIndex());
            if (current.getItem() != null) {
                giveToPlayer(player, new ItemStack(current.getItem()));
            }
            setMaidBackpackId(empty == null ? "" : empty.getId());
            held.damageItem(1, player);
            worldObj.playSoundAtEntity(this, "mob.horse.saddle", 0.5F, 1.0F);
            return true;
        }
        IMaidBackpack backpack = BackpackManager.find(held);
        if (backpack == null || backpack == empty || backpack == current) {
            return false;
        }
        if (current != null && current != empty && current.getItem() != null) {
            giveToPlayer(player, new ItemStack(current.getItem()));
        }
        dropInventoryFrom(backpack.getAvailableMaxContainerIndex());
        setMaidBackpackId(backpack.getId());
        if (!player.capabilities.isCreativeMode) {
            if (--held.stackSize <= 0) {
                player.destroyCurrentEquippedItem();
            }
        }
        worldObj.playSoundAtEntity(this, "mob.horse.saddle", 0.5F, 1.0F);
        return true;
    }

    /** Drops every backpack slot at or past {@code startIndex}. */
    private void dropInventoryFrom(int startIndex) {
        for (int slot = Math.max(MaidInventory.EQUIPMENT_SLOTS, startIndex); slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maidInventory.getStackInSlot(slot);
            if (stack != null) {
                entityDropItem(stack, 0.0F);
                this.maidInventory.setInventorySlotContents(slot, null);
            }
        }
    }

    private static void giveToPlayer(EntityPlayer player, ItemStack stack) {
        if (stack == null) {
            return;
        }
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.entityDropItem(stack, 0.5F);
        }
    }

    /**
     * 1.7.10's {@code EntityTameable} stores the owner as a UUID string in
     * DataWatcher 17 and resolves it back to an entity in {@code getOwner()}.
     * Passing a player name here silently yields a null owner.
     */
    public void setMaidOwner(EntityPlayer player) {
        func_152115_b(
            player.getUniqueID()
                .toString());
        setTamed(true);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable ageable) {
        return new EntityMaid(worldObj);
    }

    /**
     * PORT: upstream {@code EntityMaid#teleportToOwner} — ten random attempts
     * in a 7x3x7 box around the owner, rejecting positions closer than two
     * blocks horizontally and positions that cannot be stood on.
     */
    public boolean teleportToOwner(EntityLivingBase owner) {
        int ownerX = MathHelper.floor_double(owner.posX);
        int ownerY = MathHelper.floor_double(owner.posY);
        int ownerZ = MathHelper.floor_double(owner.posZ);
        for (int i = 0; i < 10; i++) {
            int x = ownerX + this.rand.nextInt(7) - 3;
            int y = ownerY + this.rand.nextInt(3) - 1;
            int z = ownerZ + this.rand.nextInt(7) - 3;
            if (maybeTeleportTo(owner, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private boolean maybeTeleportTo(EntityLivingBase owner, int x, int y, int z) {
        if (Math.abs(x - owner.posX) < 2.0D && Math.abs(z - owner.posZ) < 2.0D) {
            return false;
        }
        if (!canTeleportTo(x, y, z)) {
            return false;
        }
        setLocationAndAngles(x + 0.5D, (double) y, z + 0.5D, this.rotationYaw, this.rotationPitch);
        getNavigator().clearPathEntity();
        return true;
    }

    private boolean canTeleportTo(int x, int y, int z) {
        Block below = worldObj.getBlock(x, y - 1, z);
        if (below == Blocks.lava || below == Blocks.flowing_lava || below == Blocks.fire || below == Blocks.cactus) {
            return false;
        }
        if (!World.doesBlockHaveSolidTopSurface(worldObj, x, y - 1, z)) {
            return false;
        }
        return isFree(worldObj, x, y, z) && isFree(worldObj, x, y + 1, z);
    }

    private static boolean isFree(World world, int x, int y, int z) {
        return world.isAirBlock(x, y, z) || world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z);
    }
}
