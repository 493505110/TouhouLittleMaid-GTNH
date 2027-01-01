package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAttackEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDamageEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidFavorabilityLevelChangeEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidHurtTarget;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidMendingEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPlaySoundEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTypeNameEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumMendingCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.tconstruct.TConstructMeleeCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBeg;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwnerVehicle;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPanic;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPickupItems;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidReturnHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidSit;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidShield;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidNavigate;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.chatbubble.ChatBubbleRegister;
import com.github.tartaricacid.touhoulittlemaid.entity.chatbubble.RandomEmoji;
import com.github.tartaricacid.touhoulittlemaid.entity.data.MaidTaskDataMaps;
import com.github.tartaricacid.touhoulittlemaid.entity.data.inner.AttackListData;
import com.github.tartaricacid.touhoulittlemaid.entity.favorability.FavorabilityCooldowns;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChairMount;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.mixin.accessor.ArrowAccessor;
import com.github.tartaricacid.touhoulittlemaid.model.MaidModelSpawnCatalog;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidHealParticleMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskDataMessage;
import com.github.tartaricacid.touhoulittlemaid.network.PlayMaidSoundMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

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
public class EntityMaid extends EntityTameable implements IMaid, IEntityAdditionalSpawnData {

    /** Upstream {@code MaidFollowOwnerTask(0.5f, 2)} on a 0.7 base speed. */
    public static final double FOLLOW_SPEED = 1.0D;
    /** Upstream activity speed 0.6f maps to 1.2 on the port's 0.35 movement attribute. */
    public static final double TASK_SPEED = 1.2D;
    /** Upstream restrict radius default (MaidNonHomeRange = 8). */
    public static final int RESTRICT_RADIUS = 8;
    public static final IAttribute MAID_SHOOT_COOLDOWN = new RangedAttribute(
        "attribute." + TouhouLittleMaid.MOD_ID + ".maid_shoot_cooldown",
        2.0D,
        0.0D,
        Integer.MAX_VALUE).setShouldWatch(true);
    public static final IAttribute MAID_USE_ITEM_SPEED = new RangedAttribute(
        "attribute." + TouhouLittleMaid.MOD_ID + ".maid_use_item_speed",
        1.0D,
        Integer.MIN_VALUE,
        Integer.MAX_VALUE).setShouldWatch(true);
    public static final IAttribute MAID_PICKUP_RANGE = new RangedAttribute(
        "attribute." + TouhouLittleMaid.MOD_ID + ".maid_pickup_range",
        0.5D,
        0.0D,
        Double.MAX_VALUE).setShouldWatch(true);
    public static final IAttribute MAID_PASSIVE_USE_SHIELD_TICK = new RangedAttribute(
        "attribute." + TouhouLittleMaid.MOD_ID + ".maid_passive_use_shield_tick",
        100.0D,
        0.0D,
        Integer.MAX_VALUE).setShouldWatch(true);
    public static final IAttribute MAID_HUNGER = new RangedAttribute(
        "attribute." + TouhouLittleMaid.MOD_ID + ".maid_hunger",
        20.0D,
        0.0D,
        Integer.MAX_VALUE).setShouldWatch(true);
    private static final double MAX_LOCAL_PICKUP_QUERY_RANGE = 64.0D;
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
    private static final int DATA_BACKPACK_FLUID = 27;
    private static final int DATA_BACKPACK_FLUID_AMOUNT = 28;
    /** Remaining use ticks in bits 2–30; hand + 1 in bits 0–1; a new-use marker in bit 31. */
    private static final int DATA_ITEM_USE = 29;
    private static final int DATA_CHAT_BUBBLE = 30;
    private static final int DATA_BACK_ITEM = 31;
    static final byte STATUS_HEARTS = 7;
    private static final byte STATUS_SWING_MAIN = 60;
    private static final byte STATUS_SWING_OFF = 61;
    private static final byte STATUS_GAME_WIN = 62;
    private static final byte STATUS_GAME_LOST = 63;
    private static final byte STATUS_GAME_RESET = 64;
    private static final byte STATUS_HEAL_MEAL_PARTICLES = 65;
    public static final byte STATUS_BAUBLE_HEART = 66;
    public static final byte STATUS_BAUBLE_BUBBLE = 67;
    public static final byte STATUS_BAUBLE_CLOUD = 68;
    private int swingingHand = MaidInventory.MAIN_HAND;
    private byte gameStatue;
    private final MaidBackpackInteraction backpackInteraction = new MaidBackpackInteraction(this);
    private final MaidUseItemState itemUseState = new MaidUseItemState(this, DATA_ITEM_USE);
    private final MaidHandItemMemory handItemMemory = new MaidHandItemMemory(this);
    private final MaidShield shield = new MaidShield(this);
    private MaidFishingHook fishingHook;
    private int workMealHeartDelay;
    private boolean updatingPotionEffects;
    private boolean clearProtectionPotionEffects;
    private int gomokuWinCount;
    public static final String FURNACE_BACKPACK_NBT = "MaidBackpackFurnace";
    public static final String TANK_BACKPACK_NBT = "MaidBackpackTank";
    private final BackpackFurnace backpackFurnace = new BackpackFurnace(this);
    private final BackpackTank backpackTank = new BackpackTank(this);
    private String backpackDataId;
    private IBackpackData backpackData;
    public static final String BACKPACK_DATA_NBT = "MaidBackpackData";
    private static final int FLAG_HOME = 1;
    private static final int FLAG_PICKUP = 2;
    private static final int FLAG_RIDEABLE = 4;
    private static final int SAVED_FLAGS = FLAG_HOME | FLAG_PICKUP | FLAG_RIDEABLE;
    private static final int FLAG_SNOWBALL_MAIN = 8;
    private static final int FLAG_SNOWBALL_OFF = 16;
    private static final int FLAG_SNOWBALL_PICKUP = 32;
    private static final int SNOWBALL_FLAGS = FLAG_SNOWBALL_MAIN | FLAG_SNOWBALL_OFF | FLAG_SNOWBALL_PICKUP;
    private static final int FLAG_LIGHTNING = 64;
    private static final int FLAG_BEGGING = 128;
    private static final int FLAG_SWIMMING = 256;
    private static final int FLAG_INVULNERABLE = 512;
    private static final int FLAG_NO_AI = 1024;
    private static final int FLAG_BELL_HIGHLIGHT = 2048;
    private final ItemStack snowballForRender = new ItemStack(Items.snowball);
    private static final String TASK_NBT = "MaidTask";
    private static final String FLAGS_NBT = "MaidFlags";
    private static final String SKIN_NBT = "MaidSkin";
    private static final String INVENTORY_NBT = "MaidInventory";
    private static final String VANILLA_EQUIPMENT_NBT = "Equipment";
    private static final int VANILLA_EQUIPMENT_SLOTS = 5;
    private static final String EXPERIENCE_NBT = "MaidExperience";
    private static final String FAVORABILITY_NBT = "MaidFavorability";
    private static final String FAVORABILITY_ATTRIBUTES_NBT = "MaidFavorabilityAttributes";
    private static final String LIGHTNING_NBT = "StruckByLightning";
    private static final String SCHEDULE_NBT = "MaidScheduleMode";
    private static final String CONFIG_NBT = "MaidSubConfig";
    private static final String SOUND_PACK_NBT = "MaidSoundPack";
    private static final String BACKPACK_NBT = "MaidBackpack";
    private static final String HOME_MEAL_NBT = "LastMaidHomeMeal";
    private long nextHomeMeal;
    private long nextBoardingTick;
    private static final String INVULNERABLE_NBT = "MaidInvulnerable";
    private static final String SCHEDULE_POS_NBT = "MaidSchedulePos";
    private static final String SCHEDULE_WORK_NBT = "Work";
    private static final String SCHEDULE_IDLE_NBT = "Idle";
    private static final String SCHEDULE_REST_NBT = "Rest";
    private static final String SCHEDULE_DIMENSION_NBT = "Dimension";
    private static final String SCHEDULE_CONFIGURED_NBT = "Configured";

    /** PORT: upstream SchedulePos, persisted as three coordinates and a numeric dimension. */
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
    public static final int MAX_FAVORABILITY = 384;
    private static final int DEATH_FAVORABILITY_COOLDOWN = 12000;
    private static final int LIGHTNING_HEALTH_BONUS = 20;
    private final FavorabilityCooldowns favorabilityCooldowns = new FavorabilityCooldowns();

    private final MaidInventory maidInventory = new MaidInventory(this);
    private final AttackListData attackList = new AttackListData();
    private final MaidTaskDataMaps taskData = new MaidTaskDataMaps();
    private final MaidKillRecordManager killRecord = new MaidKillRecordManager();
    private final BaubleInventory baubleInventory = new BaubleInventory(this);
    private final MaidBrain brain = new MaidBrain(this);
    private final EntityAIMaidEdible edibleBlockAI = new EntityAIMaidEdible(this);
    private MaidAnimatable animatable;
    private List<IMaidTask.WorkGoal> workGoals = List.of();
    private boolean taskAIRegistered;
    private boolean resolvingTypeName;
    /** Remaining ticks of the PANIC activity; see {@link MaidBrain}. */
    private int panicTicks;
    /** Set only while {@link #attackEntityFrom} runs, so {@code getHurtSound} can see it. */
    private DamageSource lastDamageSource;
    private static final int PLAYER_HURT_SOUND_INTERVAL = 120;
    private int playerHurtSoundCooldown = PLAYER_HURT_SOUND_INTERVAL;
    private boolean skipHurtSound;
    private int bellHighlightTicks;
    /** PORT: upstream EntityMaid#onClimbable/baseTick; deliberately not persisted. */
    private int climbFallDelayTicks;
    private int pickupsUntilVoice = 5;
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
    private Vec3 swimDirection;
    private float combatStrafeForward;
    private float combatStrafeSideways;
    private float swimAmount;
    private float previousSwimAmount;
    private int chatBubbleTicks;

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

    /** PORT: upstream Mob#setNoAi; Forge 1.7.10 has no built-in NoAI flag. */
    public boolean isNoAi() {
        return hasFlag(FLAG_NO_AI);
    }

    /** PORT: upstream guiOpening; derive it from the active window so tab replacement cannot clear a new menu. */
    public boolean isMaidGuiOpen() {
        return getOwner() instanceof EntityPlayer player
            && player.openContainer instanceof AbstractMaidContainer container
            && container.getMaid() == this;
    }

    public void setNoAi(boolean noAi) {
        if (isNoAi() == noAi) {
            return;
        }
        setMaidFlag(FLAG_NO_AI, noAi);
        if (noAi && !this.worldObj.isRemote) {
            // removeTask calls resetTask only for running goals; re-add the same ordered goal instances.
            stopRunningGoals(this.tasks);
            stopRunningGoals(this.targetTasks);
            setAttackTarget(null);
            setBegging(false);
            setSnowballFightPose(-1, false);
            setMaidFlag(FLAG_SWIMMING, false);
            stopAiMovement();
        }
    }

    private static void stopRunningGoals(EntityAITasks selector) {
        List<EntityAITasks.EntityAITaskEntry> entries = new ArrayList<>(selector.taskEntries);
        for (EntityAITasks.EntityAITaskEntry entry : entries) {
            selector.removeTask(entry.action);
        }
        for (EntityAITasks.EntityAITaskEntry entry : entries) {
            selector.addTask(entry.priority, entry.action);
        }
    }

    private void stopAiMovement() {
        getNavigator().clearPathEntity();
        this.moveStrafing = 0.0F;
        this.moveForward = 0.0F;
        this.randomYawVelocity = 0.0F;
        this.swimDirection = null;
        setCombatStrafe(0.0F, 0.0F);
        setAIMoveSpeed(0.0F);
        // Consume queued control requests without applying them on the first enabled tick.
        getMoveHelper().setMoveTo(this.posX, MathHelper.floor_double(this.boundingBox.minY + 0.5D), this.posZ, 0.0D);
        getMoveHelper().onUpdateMoveHelper();
        getJumpHelper().doJump();
        setJumping(false);
    }

    @Override
    protected void updateAITasks() {
        // Keep isAIEnabled true: false would enable 1.7.10's legacy wandering/swimming AI instead.
        if (isNoAi()) {
            stopAiMovement();
            return;
        }
        if (isMaidGuiOpen()) {
            // PORT: EntityLiving#updateAITasks, excluding the selectors that implement upstream Brain behaviors.
            // Navigation and movement/look/jump controls still tick outside the upstream guiOpening guard.
            ++this.entityAge;
            despawnEntity();
            getEntitySenses().clearSensingCache();
            getNavigator().onUpdateNavigation();
            updateAITick();
            getMoveHelper().onUpdateMoveHelper();
            getLookHelper().onUpdateLook();
            getJumpHelper().doJump();
            return;
        }
        if (!GeneralConfig.maidAiTimeDebug || this.worldObj.isRemote) {
            super.updateAITasks();
            return;
        }
        // PORT: upstream Brain includes behavior updates; 1.7.10 dispatches them through native EntityAITasks.
        long started = System.nanoTime();
        try {
            super.updateAITasks();
        } finally {
            this.brain.recordAiTime(System.nanoTime() - started);
        }
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TASK_ID, TaskIdle.ID);
        // Upstream defaults: pickup and riding enabled, home mode off.
        this.dataWatcher.addObject(DATA_FLAGS, FLAG_PICKUP | FLAG_RIDEABLE);
        this.dataWatcher.addObject(DATA_SKIN, MaidSkins.DEFAULT);
        this.dataWatcher.addObject(DATA_EXPERIENCE, 0);
        this.dataWatcher.addObject(DATA_FAVORABILITY, 0);
        this.dataWatcher.addObject(DATA_SCHEDULE, (byte) MaidSchedule.DAY.ordinal());
        this.dataWatcher.addObject(DATA_CONFIG, DEFAULT_CONFIG);
        this.dataWatcher.addObject(DATA_SOUND_PACK, MaidSoundPacks.randomInitial(this.rand));
        this.dataWatcher.addObject(DATA_BACKPACK, "");
        this.dataWatcher.addObject(DATA_BACKPACK_FLUID, "");
        this.dataWatcher.addObject(DATA_BACKPACK_FLUID_AMOUNT, 0);
        this.dataWatcher.addObject(DATA_ITEM_USE, 0);
        this.dataWatcher.addObject(DATA_CHAT_BUBBLE, "");
        this.dataWatcher.addObjectByDataType(DATA_BACK_ITEM, 5);
    }

    // PORT: 1.7.10's mod entity spawn packet omits UUID; UI identity must use the server's value.
    @Override
    public void writeSpawnData(ByteBuf buffer) {
        UUID uuid = getUniqueID();
        buffer.writeLong(uuid.getMostSignificantBits());
        buffer.writeLong(uuid.getLeastSignificantBits());
    }

    @Override
    public void readSpawnData(ByteBuf buffer) {
        this.entityUniqueID = new UUID(buffer.readLong(), buffer.readLong());
    }

    /** Upstream {@code DATA_SOUND_PACK_ID}. */
    public String getSoundPackId() {
        return this.dataWatcher.getWatchableObjectString(DATA_SOUND_PACK);
    }

    @Override
    public String getCommandSenderName() {
        if (hasCustomNameTag() || this.resolvingTypeName) {
            return super.getCommandSenderName();
        }
        this.resolvingTypeName = true;
        try {
            MaidTypeNameEvent event = new MaidTypeNameEvent(this);
            MinecraftForge.EVENT_BUS.post(event);
            if (event.getTypeName() != null) {
                return event.getTypeName()
                    .getUnformattedText();
            }
            // PORT: upstream EntityMaid#getTypeName resolves the current model without setting CustomName.
            String name = this.worldObj.isRemote ? TouhouLittleMaid.PROXY.clientMaidModelName(getModelId())
                : MaidModelSpawnCatalog.displayName(getModelId());
            return name == null || name.isBlank() ? super.getCommandSenderName() : name;
        } finally {
            this.resolvingTypeName = false;
        }
    }

    public void setSoundPackId(String id) {
        if (MaidSoundPacks.isValidId(id)) {
            this.dataWatcher.updateObject(DATA_SOUND_PACK, id);
        }
    }

    public String getSkinId() {
        return MaidSkins.resolve(this.dataWatcher.getWatchableObjectString(DATA_SKIN));
    }

    @Override
    public String getModelId() {
        return getSkinId();
    }

    @Override
    public EntityMaid asStrictMaid() {
        return this;
    }

    @Override
    public boolean isMaidInSittingPose() {
        return isSitting();
    }

    @Override
    public ItemStack getItemInHand(EntityLiving mob, int hand) {
        return getItemInHand(hand);
    }

    public void setSkinId(String id) {
        if (id != null && !id.isEmpty()) {
            this.dataWatcher.updateObject(DATA_SKIN, MaidSkins.resolve(id));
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
        int previousLevel = getFavorabilityLevel();
        this.dataWatcher.updateObject(DATA_FAVORABILITY, MathHelper.clamp_int(favorability, 0, MAX_FAVORABILITY));
        int level = getFavorabilityLevel();
        if (level != previousLevel) {
            if (!this.worldObj.isRemote) {
                updateFavorabilityAttributes();
                if (level > previousLevel) {
                    EntityLivingBase owner = getOwner();
                    MaidAchievements.FAVORABILITY_INCREASED.award(owner);
                    if (level == 3) {
                        MaidAchievements.FAVORABILITY_INCREASED_MAX.award(owner);
                    }
                    if (getMaxHealth() >= 100.0F) {
                        MaidAchievements.MAID_100_HEALTHY.award(owner);
                    }
                }
                // PORT: MaidDropBaubleEvent also retries locked slots when a level increases.
                if (level < 3) {
                    this.baubleInventory.dropLockedSlots();
                }
                MaidBaubleHelper.onFavorabilityLevelChange(this, previousLevel, level);
            }
            MinecraftForge.EVENT_BUS.post(new MaidFavorabilityLevelChangeEvent(this, previousLevel, level));
        }
    }

    public void addFavorability(int points) {
        if (!this.worldObj.isRemote) {
            setFavorability(getFavorability() + MathHelper.clamp_int(points, 0, MAX_FAVORABILITY));
            this.worldObj.setEntityState(this, STATUS_HEARTS);
        }
    }

    /** PORT: upstream FavorabilityManager — base attributes follow the current level. */
    private void updateFavorabilityAttributes() {
        int level = getFavorabilityLevel();
        int maxHealth = switch (level) {
            case 1 -> 30;
            case 2 -> 40;
            case 3 -> 80;
            default -> 20;
        };
        int attack = switch (level) {
            case 1 -> 3;
            case 2 -> 4;
            case 3 -> 6;
            default -> 2;
        };
        getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(maxHealth + (isStruckByLightning() ? LIGHTNING_HEALTH_BONUS : 0));
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(attack);
        if (getHealth() > getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    private void reduceFavorabilityOnDeath() {
        if (!this.favorabilityCooldowns.isReady(FavorabilityCooldowns.DEATH, DEATH_FAVORABILITY_COOLDOWN)) {
            return;
        }
        int floor = switch (getFavorabilityLevel()) {
            case 1 -> FAVORABILITY_LEVEL_1;
            case 2 -> FAVORABILITY_LEVEL_2;
            case 3 -> MAX_FAVORABILITY;
            default -> 0;
        };
        setFavorability(Math.max(floor, getFavorability() - 2));
        this.favorabilityCooldowns.start(FavorabilityCooldowns.DEATH, DEATH_FAVORABILITY_COOLDOWN);
    }

    public boolean isStruckByLightning() {
        return hasFlag(FLAG_LIGHTNING);
    }

    /** PORT: upstream EntityMaid#thunderHit — keep the one-time bonus in 1.7.10's lightning callback. */
    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        super.onStruckByLightning(bolt);
        if (!this.worldObj.isRemote && !isStruckByLightning()) {
            var health = getEntityAttribute(SharedMonsterAttributes.maxHealth);
            health.setBaseValue(health.getBaseValue() + LIGHTNING_HEALTH_BONUS);
            setMaidFlag(FLAG_LIGHTNING, true);
            EntityLivingBase owner = getOwner();
            MaidAchievements.LIGHTNING_BOLT.award(owner);
            if (getMaxHealth() >= 100.0F) {
                MaidAchievements.MAID_100_HEALTHY.award(owner);
            }
        }
    }

    public BaubleInventory getBaubleInventory() {
        return this.baubleInventory;
    }

    public AttackListData getAttackList() {
        return this.attackList;
    }

    /** PORT: upstream joy favorability types share a persistent 20 minute cooldown per type. */
    public void applyJoyFavorability(String type) {
        applyTimedFavorability(type, "OnHomeMeal".equals(type) ? 1 : 2, 24000);
    }

    public void applyGameWinFavorability(String type, int points, int cooldownTicks) {
        applyTimedFavorability(type, points, cooldownTicks);
    }

    public void onMaidBedEntered() {
        this.setHealth(this.getMaxHealth());
        applyJoyFavorability("Sleep");
        MaidAchievements.MAID_SLEEP.award(getOwner());
    }

    public void recordCakeBite() {
        recordEdibleBlock(1);
    }

    public boolean canTakeEdibleBlock() {
        return this.favorabilityCooldowns.isReady("StealEdibleBlock", 3 * 60 * 20);
    }

    public void recordEdibleBlock(int points) {
        applyTimedFavorability("StealEdibleBlock", points, 3 * 60 * 20);
    }

    private static final int WORK_MEAL_COOLDOWN = 3 * 60 * 20;
    private static final int PICNIC_MEAL_COOLDOWN = 60 * 20;
    private static final int PICNIC_NUTRITION_PER_POINT = 15;
    private static final int HEAL_MEAL_NUTRITION = 5;

    public boolean canTakeWorkMeal() {
        return this.favorabilityCooldowns.isReady("WorkMeal", WORK_MEAL_COOLDOWN);
    }

    public boolean canTakePicnicMeal() {
        return this.favorabilityCooldowns.isReady("HomeMeal", PICNIC_MEAL_COOLDOWN);
    }

    // PORT: upstream DefaultMaidHomeMeal. One point per 15 food/saturation with a random remainder.
    public void recordPicnicMeal(ItemStack meal, ItemFood food) {
        recordPicnicMeal(mealNutrition(meal, food));
    }

    private int recordPicnicMeal(float total) {
        int points = Math.round(total) / PICNIC_NUTRITION_PER_POINT;
        float tail = total - points * PICNIC_NUTRITION_PER_POINT;
        if (tail > 0.0F && getRNG().nextInt(PICNIC_NUTRITION_PER_POINT) < tail) {
            points++;
        }
        recordPicnicMeal(points);
        return points;
    }

    public void recordPicnicMeal(int points) {
        applyTimedFavorability("HomeMeal", points, PICNIC_MEAL_COOLDOWN);
        MaidAchievements.MAID_PICNIC_EAT.award(getOwner());
    }

    public void consumeDefaultHomeMeal(ItemStack meal, ItemFood food) {
        this.itemUseState.finishHomeFood(meal, food);
    }

    private static float mealNutrition(ItemStack meal, ItemFood food) {
        int nutrition = food.func_150905_g(meal);
        return nutrition + nutrition * food.func_150906_h(meal) * 2.0F;
    }

    private void applyTimedFavorability(String type, int points, int cooldownTicks) {
        if (worldObj.isRemote || type == null || type.isEmpty()) {
            return;
        }
        if (!this.favorabilityCooldowns.isReady(type, cooldownTicks)) {
            return;
        }
        this.favorabilityCooldowns.start(type, cooldownTicks);
        addFavorability(points);
    }

    public int getGomokuWinCount() {
        return gomokuWinCount;
    }

    public void addGomokuWinCount() {
        gomokuWinCount++;
    }

    public boolean isGameWin() {
        return gameStatue == 1;
    }

    public boolean isGameLost() {
        return gameStatue == 2;
    }

    public void markGameStatue(boolean win) {
        if (worldObj.isRemote) {
            return;
        }
        gameStatue = (byte) (win ? 1 : 2);
        worldObj.setEntityState(this, win ? STATUS_GAME_WIN : STATUS_GAME_LOST);
        playSound(maidSound("ai", win ? "game_win" : "game_lost"), 1.0F, 1.0F);
    }

    public void resetGameStatue() {
        if (!worldObj.isRemote && gameStatue != 0) {
            gameStatue = 0;
            worldObj.setEntityState(this, STATUS_GAME_RESET);
        }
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
        return favorability < MAX_FAVORABILITY ? 2 : 3;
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
        if (favorability < MAX_FAVORABILITY) {
            return (favorability - FAVORABILITY_LEVEL_2) / (double) (MAX_FAVORABILITY - FAVORABILITY_LEVEL_2);
        }
        return 0.0D;
    }

    public MaidSchedule getSchedule() {
        return MaidSchedule.byOrdinal(this.dataWatcher.getWatchableObjectByte(DATA_SCHEDULE));
    }

    public void setSchedule(MaidSchedule schedule) {
        boolean changed = schedule != getSchedule();
        this.dataWatcher.updateObject(DATA_SCHEDULE, (byte) schedule.ordinal());
        if (changed && !this.worldObj.isRemote && isHomeMode()) {
            // Manual switches also request a walk when both schedules share the same activity.
            requestScheduleWalk();
        }
    }

    void requestScheduleWalk() {
        updateHomeRestriction();
        if (hasHome()) {
            getBrain()
                .setMemory(MaidBrain.HOME_SCHEDULE_WALK, getSchedule().getActivityAt(this.worldObj.getWorldTime()));
        }
    }

    public int getSubConfig() {
        return this.dataWatcher.getWatchableObjectInt(DATA_CONFIG);
    }

    public void setSubConfig(int config) {
        int changed = getSubConfig() ^ config;
        this.dataWatcher.updateObject(DATA_CONFIG, config);
        if (!this.worldObj.isRemote
            && (changed & (CONFIG_OPEN_DOOR | CONFIG_OPEN_FENCE_GATE | CONFIG_ACTIVE_CLIMBING)) != 0) {
            getNavigator().clearPathEntity();
        }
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

    public String getChatBubble() {
        String value = this.dataWatcher.getWatchableObjectString(DATA_CHAT_BUBBLE);
        ChatBubbleValue bubble = ChatBubbleValue.read(value);
        return bubble.payload;
    }

    public String getChatBubbleTypeId() {
        String value = this.dataWatcher.getWatchableObjectString(DATA_CHAT_BUBBLE);
        return ChatBubbleValue.read(value).typeId;
    }

    public ItemStack getBackpackShowItem() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_BACK_ITEM);
    }

    // PORT: upstream MaidBackpackHandler previews storage slot 5 (zero-based).
    private void syncBackpackShowItem() {
        ItemStack current = getBackpackShowItem();
        ItemStack stack = MaidInventory.BACK_ITEM_SLOT < getAvailableBackpackIndex()
            ? this.maidInventory.getStackInSlot(MaidInventory.BACK_ITEM_SLOT)
            : null;
        if (stack == null || stack.stackSize <= 0) {
            if (current != null) {
                this.dataWatcher.updateObject(DATA_BACK_ITEM, null);
            }
        } else if (current == null || !stack.isItemEqual(current) || !ItemStack.areItemStackTagsEqual(stack, current)) {
            ItemStack preview = stack.copy();
            preview.stackSize = 1;
            this.dataWatcher.updateObject(DATA_BACK_ITEM, preview);
        }
    }

    // PORT: upstream ChatBubbleManager. 1.7.10 syncs one bubble at a time.
    private void tickChatBubble() {
        if (this.chatBubbleTicks > 0) {
            if (--this.chatBubbleTicks == 0 || !isChatBubbleShow()) {
                this.chatBubbleTicks = 0;
                this.dataWatcher.updateObject(DATA_CHAT_BUBBLE, "");
            }
            return;
        }
        if (isChatBubbleShow()) {
            RandomEmoji.tick(this);
        }
    }

    /** Display a text key or a literal until its duration expires. */
    public void showChatBubble(String text, int durationTicks) {
        showChatBubble("touhou_little_maid:text", text, durationTicks);
    }

    /** Display an extension-defined chat-bubble payload until its duration expires. */
    public void showChatBubble(String typeId, String payload, int durationTicks) {
        if (!worldObj.isRemote && isChatBubbleShow() && this.chatBubbleTicks == 0 && durationTicks > 0) {
            if (!"touhou_little_maid:text".equals(typeId) && !ChatBubbleRegister.INSTANCE.contains(typeId)) {
                return;
            }
            this.chatBubbleTicks = durationTicks;
            this.dataWatcher.updateObject(DATA_CHAT_BUBBLE, ChatBubbleValue.write(typeId, payload));
        }
    }

    private record ChatBubbleValue(String typeId, String payload) {

        private static ChatBubbleValue read(String value) {
            if (!value.startsWith("\u0001")) {
                return new ChatBubbleValue("touhou_little_maid:text", value);
            }
            int separator = value.indexOf(':', 1);
            if (separator < 0) {
                return new ChatBubbleValue("touhou_little_maid:text", value);
            }
            int idLength;
            try {
                idLength = Integer.parseInt(value.substring(1, separator));
            } catch (NumberFormatException ignored) {
                return new ChatBubbleValue("touhou_little_maid:text", value);
            }
            int idStart = separator + 1;
            int payloadStart = idStart + idLength;
            if (idLength <= 0 || payloadStart > value.length()) {
                return new ChatBubbleValue("touhou_little_maid:text", value);
            }
            return new ChatBubbleValue(value.substring(idStart, payloadStart), value.substring(payloadStart));
        }

        private static String write(String typeId, String payload) {
            return "\u0001" + typeId.length() + ":" + typeId + payload;
        }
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

    /** Renews the upstream protection while the navigator verifies an active vertical ladder route. */
    public void onClimbed() {
        this.climbFallDelayTicks = 30;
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

    // PORT: upstream ItemServantBell applies GLOWING for 200 ticks, independent of AI and held item.
    public void highlightFromBell() {
        bellHighlightTicks = 200;
        setMaidFlag(FLAG_BELL_HIGHLIGHT, true);
    }

    public boolean isBellHighlighted() {
        return hasFlag(FLAG_BELL_HIGHLIGHT);
    }

    private boolean hasFlag(int flag) {
        return (this.dataWatcher.getWatchableObjectInt(DATA_FLAGS) & flag) != 0;
    }

    public boolean isBegging() {
        return hasFlag(FLAG_BEGGING);
    }

    public void setBegging(boolean begging) {
        setMaidFlag(FLAG_BEGGING, begging);
    }

    private void setMaidFlag(int flag, boolean value) {
        int flags = this.dataWatcher.getWatchableObjectInt(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, value ? flags | flag : flags & ~flag);
    }

    public byte getFlags() {
        return (byte) (this.dataWatcher.getWatchableObjectInt(DATA_FLAGS) & SAVED_FLAGS);
    }

    public void setFlags(byte flags) {
        boolean home = (flags & FLAG_HOME) != 0;
        if (home != isHomeMode()) {
            setHomeMode(home);
        }
        int current = this.dataWatcher.getWatchableObjectInt(DATA_FLAGS);
        int toggles = FLAG_PICKUP | FLAG_RIDEABLE;
        this.dataWatcher.updateObject(DATA_FLAGS, (flags & toggles) | (current & ~toggles));
        if (!worldObj.isRemote) {
            // The GUI predicts flags locally; rejected home activation must still correct that prediction.
            this.dataWatcher.setObjectWatched(DATA_FLAGS);
        }
    }

    /** Upstream home mode: the maid stops following and stays around home. */
    public boolean isHomeMode() {
        return hasFlag(FLAG_HOME);
    }

    public void setHomeMode(boolean value) {
        if (!worldObj.isRemote && value && !isHomeMode()) {
            if (getHomeModeError() != null) {
                return;
            }
            if (!scheduleConfigured) {
                resetHomePoints();
            }
        }
        setMaidFlag(FLAG_HOME, value);
        updateHomeRestriction();
        getNavigator().clearPathEntity();
    }

    /** Validation shared by GUI packets and direct callers, matching upstream handleHome. */
    public String getHomeModeError() {
        if (!scheduleConfigured) {
            return null;
        }
        if (scheduleDimension != dimension) {
            return "message.touhou_little_maid.check_schedule_pos.dimension";
        }
        double nearest = Double.MAX_VALUE;
        for (int[] point : new int[][] { scheduleWorkPos, scheduleIdlePos, scheduleRestPos }) {
            if (point != null) {
                nearest = Math.min(nearest, homeDistanceSq(point[0], point[1], point[2]));
            }
        }
        return nearest > 32 * 32 ? "message.touhou_little_maid.check_schedule_pos.too_far" : null;
    }

    /** PORT: SchedulePos uses the block occupied by the maid, including at negative coordinates. */
    public double homeDistanceSq(int x, int y, int z) {
        double dx = (double) MathHelper.floor_double(posX) - x;
        double dy = (double) MathHelper.floor_double(posY) - y;
        double dz = (double) MathHelper.floor_double(posZ) - z;
        return dx * dx + dy * dy + dz * dz;
    }

    private void resetHomePoints() {
        int x = MathHelper.floor_double(posX);
        int y = MathHelper.floor_double(posY);
        int z = MathHelper.floor_double(posZ);
        scheduleWorkPos = new int[] { x, y, z };
        scheduleIdlePos = scheduleWorkPos.clone();
        scheduleRestPos = scheduleWorkPos.clone();
        scheduleDimension = dimension;
    }

    /** EntityCreature#setHomeArea also constrains vanilla wandering/random path targets. */
    public void updateHomeRestriction() {
        if (worldObj.isRemote) {
            return;
        }
        if (!isHomeMode() || (scheduleConfigured && scheduleDimension != dimension)) {
            detachHome();
            return;
        }
        if (scheduleWorkPos == null && !scheduleConfigured) {
            resetHomePoints(); // Upgrade home-enabled saves written before area restrictions existed.
        }
        MaidActivity activity = getSchedule().getActivityAt(worldObj.getWorldTime());
        int[] point = switch (activity) {
            case IDLE -> scheduleIdlePos;
            case REST -> scheduleRestPos;
            default -> scheduleWorkPos;
        };
        if (point == null) {
            point = scheduleWorkPos;
        }
        if (point == null) {
            detachHome();
            return;
        }
        int radius = switch (activity) {
            case IDLE -> GeneralConfig.maidIdleRange;
            case REST -> GeneralConfig.maidSleepRange;
            default -> GeneralConfig.maidWorkRange;
        };
        if (!hasHome() || getHomePosition().posX != point[0]
            || getHomePosition().posY != point[1]
            || getHomePosition().posZ != point[2]
            || func_110174_bM() != radius) {
            getNavigator().clearPathEntity();
            setHomeArea(point[0], point[1], point[2], radius);
        }
    }

    public boolean isWithinHome(Entity target) {
        return target != null && target.dimension == dimension
            && isWithinHomeDistance(
                MathHelper.floor_double(target.posX),
                MathHelper.floor_double(target.posY),
                MathHelper.floor_double(target.posZ));
    }

    public boolean teleportToHome() {
        if (!isHomeMode() || !hasHome()) {
            return false;
        }
        var center = getHomePosition();
        for (int i = 0; i < 10; i++) {
            int x = center.posX + rand.nextInt(5) - 2;
            int y = center.posY + rand.nextInt(3) - 1;
            int z = center.posZ + rand.nextInt(5) - 2;
            if (!worldObj.blockExists(x, y, z) || !isWithinHomeDistance(x, y, z) || !canTeleportTo(x, y, z)) {
                continue;
            }
            var box = boundingBox.getOffsetBoundingBox(x + 0.5D - posX, y - posY, z + 0.5D - posZ);
            if (!worldObj.getCollidingBoundingBoxes(this, box)
                .isEmpty() || worldObj.isAnyLiquid(box)) {
                continue;
            }
            worldObj.playSoundEffect(posX, posY, posZ, "mob.endermen.portal", 1.0F, 1.0F);
            setLocationAndAngles(x + 0.5D, y, z + 0.5D, rotationYaw, rotationPitch);
            playSound("mob.endermen.portal", 1.0F, 1.0F);
            getNavigator().clearPathEntity();
            return true;
        }
        return false;
    }

    public boolean isPickupEnabled() {
        return hasFlag(FLAG_PICKUP);
    }

    public void setPickupEnabled(boolean value) {
        setMaidFlag(FLAG_PICKUP, value);
    }

    /** PORT: upstream EntityMaid#canPickup, shared by collision, walking and the magnet. */
    public boolean canPickupItem(EntityItem item) {
        if (!isTamed() || !isEntityAlive() || !isPickupEnabled() || !getPickupType().canPickItem()) {
            return false;
        }
        return pickupItem(item, true);
    }

    /** PORT: upstream EntityMaid#pickupItem; inventory insertion returns a copy of the remainder. */
    public boolean pickupItem(EntityItem item) {
        return pickupItem(item, false);
    }

    private boolean pickupItem(EntityItem item, boolean simulate) {
        if (item == null) return false;
        // Query listeners may provide storage beyond the ordinary backpack, including when it is full.
        MaidPickupEvent.ItemResultPre event = new MaidPickupEvent.ItemResultPre(this, item, simulate);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return event.isCanPickup();
        }
        // PORT: upstream pickupItem leaves maid policy to callers; recheck only server and target state.
        if (this.worldObj.isRemote || item.isDead) {
            return false;
        }
        ItemStack stack = item.getEntityItem();
        if (item.delayBeforeCanPickup > 0 || stack == null
            || stack.stackSize <= 0
            || !this.maidInventory.canInsert(stack)) {
            return false;
        }
        if (simulate) {
            return true;
        }
        ItemStack original = stack.copy();
        ItemStack remaining = this.maidInventory.addItemStackToInventory(stack);
        int pickedUp = original.stackSize - (remaining == null ? 0 : remaining.stackSize);
        if (remaining == null) {
            onItemPickup(item, item.getEntityItem().stackSize);
            item.setDead();
        } else {
            // 1.7.10's collect packet removes the whole client entity, so only send it for a full pickup.
            item.setEntityItemStack(remaining);
        }
        ItemStack pickedUpStack = original.copy();
        pickedUpStack.stackSize = pickedUp;
        tryPlayMaidPickupSound();
        MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.ItemResultPost(this, pickedUpStack));
        return true;
    }

    /** PORT: upstream EntityMaid#canPickup admits XP candidates without age or positive-value requirements. */
    public boolean canPickupExperience(EntityXPOrb orb) {
        return isTamed() && isEntityAlive()
            && isPickupEnabled()
            && getPickupType().canPickXp()
            && orb != null
            && !orb.isDead;
    }

    public boolean pickupExperience(EntityXPOrb orb) {
        if (orb == null) return false;
        // PORT: upstream pickupXPOrb posts the actual event before checking the orb's current age/alive state.
        if (MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.ExperienceResult(this, orb, false))) {
            return false;
        }
        if (this.worldObj.isRemote || orb.isDead || orb.ticksExisted <= 2) {
            return false;
        }
        onItemPickup(orb, 1);
        int remainingExperience = repairMendingEquipment(orb.xpValue, false);
        if (remainingExperience > 0) {
            setExperience(getExperience() + remainingExperience);
        }
        orb.setDead();
        tryPlayMaidPickupSound();
        return true;
    }

    public boolean canPickupArrow(EntityArrow arrow) {
        if (!isTamed() || !isEntityAlive() || !isPickupEnabled() || !getPickupType().canPickItem()) {
            return false;
        }
        return pickupArrow(arrow, true);
    }

    public boolean pickupArrow(EntityArrow arrow) {
        return pickupArrow(arrow, false);
    }

    private boolean pickupArrow(EntityArrow arrow, boolean simulate) {
        if (arrow == null) return false;
        MaidPickupEvent.ArrowResult event = new MaidPickupEvent.ArrowResult(this, arrow, simulate);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return event.isCanPickup();
        }
        // PORT: upstream pickupArrow leaves maid policy to callers; recheck only server and target state.
        if (this.worldObj.isRemote || arrow.isDead) {
            return false;
        }
        // Keep the existing 1.7.10 embedded-arrow and ordinary arrow-item mapping.
        if (!((ArrowAccessor) arrow).tlmInGround() || arrow.arrowShake > 0
            || arrow.canBePickedUp != 1
            || !this.maidInventory.canInsert(new ItemStack(Items.arrow))) {
            return false;
        }
        if (simulate) {
            return true;
        }
        ItemStack remaining = this.maidInventory.addItemStackToInventory(new ItemStack(Items.arrow));
        if (remaining != null) {
            return false;
        }
        onItemPickup(arrow, 1);
        arrow.setDead();
        tryPlayMaidPickupSound();
        return true;
    }

    public boolean canPickupPowerPoint(EntityPowerPoint point) {
        return isTamed() && isEntityAlive()
            && isPickupEnabled()
            && getPickupType().canPickXp()
            && point != null
            && !point.isDead;
    }

    public void pickupPowerPoint(EntityPowerPoint point) {
        if (point == null) return;
        if (MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.PowerPointResult(this, point, false))) {
            return;
        }
        // PORT: upstream posts PowerPointResult before server, liveness and throwTime checks.
        if (this.worldObj.isRemote || point.isDead || point.throwTime != 0) return;
        int experience = EntityPowerPoint.transPowerValueToXpValue(point.getValue());
        int remainingExperience = repairMendingEquipment(experience, true);
        if (remainingExperience > 0) {
            setExperience(getExperience() + remainingExperience);
        }
        point.collect(this);
        tryPlayMaidPickupSound();
    }

    private int repairMendingEquipment(int experience, boolean includeStorage) {
        if (experience <= 0) {
            return experience;
        }
        Enchantment mending = EtFuturumMendingCompat.getMendingEnchantment();
        if (mending == null) {
            return experience;
        }

        List<ItemStack> candidates = new ArrayList<>();
        for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
            addMendingCandidate(candidates, this.maidInventory.getStackInSlot(slot), mending.effectId);
        }
        if (includeStorage) {
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < this.maidInventory.getAvailableMaxIndex(); slot++) {
                addMendingCandidate(candidates, this.maidInventory.getStackInSlot(slot), mending.effectId);
            }
        }
        for (int slot = 0; slot < BaubleInventory.SIZE; slot++) {
            addMendingCandidate(candidates, this.baubleInventory.getStackInSlot(slot), mending.effectId);
        }
        if (candidates.isEmpty()) {
            return experience;
        }

        ItemStack item = candidates.get(this.rand.nextInt(candidates.size()));
        MaidMendingEvent event = new MaidMendingEvent(this, item);
        MinecraftForge.EVENT_BUS.post(event);
        int damage = item.getItemDamage();
        int repair = Math.min((int) (experience * event.getRatio()), damage);
        if (repair <= 0) return experience;
        item.setItemDamage(damage - repair);
        this.maidInventory.markDirty();
        this.baubleInventory.markDirty();
        return Math.max(0, experience - repair / 2);
    }

    private static void addMendingCandidate(List<ItemStack> candidates, ItemStack item, int mendingId) {
        if (item != null && item.stackSize > 0
            && !GeneralConfig.containsItem(GeneralConfig.maidMendingBlocklist, item)
            && item.getItemDamage() > 0
            && EnchantmentHelper.getEnchantmentLevel(mendingId, item) > 0) {
            candidates.add(item);
        }
    }

    private void tryPlayMaidPickupSound() {
        if (!suppressMaidVoice() && --this.pickupsUntilVoice == 0) {
            this.pickupsUntilVoice = 5;
            playSound(maidSound("ai", "item_get"), 1.0F, 1.0F);
        }
    }

    /** PORT: upstream EntityMaid#pushEntities collects nearby items independently of the selected task. */
    private void pickupNearbyItems() {
        if (!isTamed() || !isPickupEnabled()) return;
        double range = getEntityAttribute(MAID_PICKUP_RANGE).getAttributeValue();
        pickupEntitiesInBounds(this.boundingBox.expand(range, range, range), range > MAX_LOCAL_PICKUP_QUERY_RANGE);
    }

    /** PORT: upstream EntityMaid#pushEntities and ItemMagnetBauble#handlePickup query the complete batch first. */
    public boolean pickupEntitiesInBounds(AxisAlignedBB bounds, boolean scanLoadedEntities) {
        if (!isTamed() || !isPickupEnabled()) return false;
        List<Entity> nearby;
        if (scanLoadedEntities) {
            // Keep the existing large-range loaded-entity fallback; freeze discovery before callbacks.
            nearby = new ArrayList<>();
            for (Entity entity : this.worldObj.loadedEntityList) {
                if (entity != this && bounds.intersectsWith(entity.boundingBox)) nearby.add(entity);
            }
        } else {
            nearby = this.worldObj.getEntitiesWithinAABBExcludingEntity(this, bounds);
        }
        // 1.7.10 exposes no predicate overload here; apply the upstream canPickup predicate to the frozen list.
        List<Entity> candidates = new ArrayList<>();
        for (Entity entity : nearby) {
            if (canPickupInBatch(entity)) candidates.add(entity);
        }
        // Upstream tests maid liveness after the full candidate query, once for this batch.
        if (candidates.isEmpty() || !isEntityAlive()) return false;
        for (Entity entity : candidates) {
            switch (entity) {
                case EntityItem item -> pickupItem(item);
                case EntityXPOrb orb -> pickupExperience(orb);
                case EntityPowerPoint point -> pickupPowerPoint(point);
                case EntityArrow arrow -> pickupArrow(arrow);
                default -> {}
            }
        }
        return true;
    }

    /** PORT: upstream EntityMaid#canPickup; automatic caller policy is checked outside this query. */
    private boolean canPickupInBatch(Entity entity) {
        // 1.7.10 can retain dead entities in loaded chunks until the next world update.
        if (entity.isDead || !isPickupEnabled()) return false;
        PickType type = getPickupType();
        return switch (entity) {
            case EntityItem item -> type.canPickItem() && pickupItem(item, true);
            case EntityArrow arrow -> type.canPickItem() && pickupArrow(arrow, true);
            case EntityXPOrb orb -> type.canPickXp();
            case EntityPowerPoint point -> type.canPickXp();
            default -> false;
        };
    }

    public boolean isRideable() {
        return hasFlag(FLAG_RIDEABLE);
    }

    public void setRideable(boolean value) {
        setMaidFlag(FLAG_RIDEABLE, value);
    }

    public boolean isBoardingOnCooldown() {
        return worldObj.getTotalWorldTime() < this.nextBoardingTick;
    }

    public void dismountByOwner() {
        // 1.7.10 mountEntity has no 1.20 boarding cooldown.
        this.nextBoardingTick = worldObj.getTotalWorldTime() + 60L;
        mountEntity(null);
    }

    /** PORT: upstream {@code isOwnedBy}; 1.7.10 exposes the mapped owner check. */
    public boolean isOwnedBy(net.minecraft.entity.EntityLivingBase player) {
        return func_152114_e(player);
    }

    public void openMaidGui(EntityPlayer player) {
        openMaidGui(player, MaidGuiHandler.MAIN);
    }

    // PORT: upstream EntityMaid#openMaidGui — all tabs share the sleep gate and navigation stop.
    public void openMaidGui(EntityPlayer player, int guiId) {
        if (!(player instanceof EntityPlayerMP) || this.worldObj.isRemote || isSleeping()) {
            return;
        }
        // PORT: upstream EntityMaid#getGuiProvider — MAIN uses the currently equipped backpack's provider.
        IMaidBackpack backpack = getMaidBackpackType();
        Item item = backpack == null ? null : backpack.getItem();
        int type = 0;
        switch (guiId) {
            case MaidGuiHandler.MAIN:
                guiId = item == null ? MaidGuiHandler.MAIN : MaidGuiHandler.BACKPACK;
                type = item == null ? 0 : Item.getIdFromItem(item);
                break;
            case MaidGuiHandler.BACKPACK:
                if (item == null) {
                    return;
                }
                type = Item.getIdFromItem(item);
                break;
            case MaidGuiHandler.BAUBLE:
                type = this.baubleInventory.getUnlockedSlots();
                break;
            case MaidGuiHandler.TASK_CONFIG:
                guiId = MaidGuiHandler.taskConfigId(this);
                break;
            case MaidGuiHandler.MAID_CONFIG:
            case MaidGuiHandler.ATTACK_CONFIG:
                break;
            default:
                return;
        }
        getNavigator().clearPathEntity();
        player.openGui(TouhouLittleMaid.INSTANCE, guiId, worldObj, getEntityId(), type, 0);
    }

    public MaidInventory getMaidInventory() {
        return this.maidInventory;
    }

    /** PORT: upstream getHideInv; persistent storage for a temporarily displaced hand item. */
    public IInventory getHideInv() {
        return this.handItemMemory.inventory();
    }

    /** PORT: upstream memoryHandItemStack; callers transfer a copy after replacing the hand. */
    public void memoryHandItemStack(ItemStack stack) {
        this.handItemMemory.remember(stack);
    }

    public void finishUsingHandItems() {
        this.handItemMemory.finishUsingItem();
    }

    void dropUseRemainder(ItemStack stack) {
        this.handItemMemory.dropOrRemember(stack);
    }

    void collectRememberedHandItems(java.util.function.Consumer<ItemStack> collect) {
        this.handItemMemory.collect(collect);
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
        return hasFlag(FLAG_INVULNERABLE);
    }

    public void setMaidInvulnerable(boolean invulnerable) {
        setMaidFlag(FLAG_INVULNERABLE, invulnerable);
    }

    @Override
    public boolean isEntityInvulnerable() {
        return isMaidInvulnerable() || super.isEntityInvulnerable();
    }

    public String getMaidBackpackId() {
        return this.dataWatcher.getWatchableObjectString(DATA_BACKPACK);
    }

    public void setMaidBackpackId(String id) {
        String next = id == null ? "" : id;
        if (!next.equals(getMaidBackpackId())) {
            backpackDataId = null;
            backpackData = null;
        }
        this.dataWatcher.updateObject(DATA_BACKPACK, next);
    }

    /** Per-maid state; an extension's factory never shares state between different entities. */
    public IBackpackData getBackpackData() {
        String id = getMaidBackpackId();
        if (!id.equals(backpackDataId)) {
            backpackDataId = id;
            IMaidBackpack backpack = getMaidBackpackType();
            backpackData = backpack != null && backpack.hasBackpackData() ? backpack.getBackpackData(this) : null;
        }
        return backpackData;
    }

    public BackpackFurnace getBackpackFurnace() {
        return backpackFurnace;
    }

    public BackpackTank getBackpackTank() {
        return backpackTank;
    }

    public String getBackpackFluidName() {
        return dataWatcher.getWatchableObjectString(DATA_BACKPACK_FLUID);
    }

    public int getBackpackFluidAmount() {
        return dataWatcher.getWatchableObjectInt(DATA_BACKPACK_FLUID_AMOUNT);
    }

    void syncBackpackFluid() {
        net.minecraftforge.fluids.FluidStack fluid = backpackTank.getFluid();
        dataWatcher.updateObject(
            DATA_BACKPACK_FLUID,
            fluid == null ? ""
                : fluid.getFluid()
                    .getName());
        dataWatcher.updateObject(DATA_BACKPACK_FLUID_AMOUNT, fluid == null ? 0 : fluid.amount);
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

    /** PORT: upstream EntityMaid#placeItemBlock's default main-hand / UP context. */
    public boolean placeItemBlock(int x, int y, int z, ItemStack stack) {
        return com.github.tartaricacid.touhoulittlemaid.util.MaidBlockPlacement.place(this.worldObj, x, y, z, stack);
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
        updateHomeRestriction();
    }

    /** PORT: upstream SchedulePos#clear retains work and resets the other activities to that point. */
    public void resetScheduleToWorkPoint() {
        // Upstream schedules start at BlockPos.ZERO. Map the port's legacy unset work to the same origin.
        if (this.scheduleWorkPos == null) this.scheduleWorkPos = new int[] { 0, 0, 0 };
        this.scheduleIdlePos = this.scheduleWorkPos.clone();
        this.scheduleRestPos = this.scheduleWorkPos.clone();
        this.scheduleDimension = this.worldObj.provider.dimensionId;
        this.scheduleConfigured = false;
        updateHomeRestriction();
    }

    public void setScheduleDimension(int dimension) {
        this.scheduleDimension = dimension;
    }

    public int getScheduleDimension() {
        return this.scheduleDimension;
    }

    public void setScheduleConfigured(boolean configured) {
        this.scheduleConfigured = configured;
        updateHomeRestriction();
    }

    public boolean isScheduleConfigured() {
        return this.scheduleConfigured;
    }

    public boolean canTakeHomeMeal() {
        return worldObj.getTotalWorldTime() >= nextHomeMeal;
    }

    public void recordHomeMeal() {
        nextHomeMeal = worldObj.getTotalWorldTime() + 600L;
    }

    @Override
    public ItemStack getHeldItem() {
        return this.maidInventory.getStackInSlot(MaidInventory.MAIN_HAND);
    }

    // PORT: upstream EntityMaid#setItemSlot uses EquipmentSlot. Vanilla 1.7.10 orders armor feet-first.
    private static int maidSlotForVanillaEquipment(int slot) {
        return switch (slot) {
            case 0 -> MaidInventory.MAIN_HAND;
            case 1 -> MaidInventory.FEET;
            case 2 -> MaidInventory.LEGS;
            case 3 -> MaidInventory.CHEST;
            case 4 -> MaidInventory.HEAD;
            default -> -1;
        };
    }

    @Override
    public ItemStack getEquipmentInSlot(int slot) {
        return this.maidInventory.getStackInSlot(maidSlotForVanillaEquipment(slot));
    }

    @Override
    public void setCurrentItemOrArmor(int slot, ItemStack stack) {
        this.maidInventory.setInventorySlotContents(maidSlotForVanillaEquipment(slot), stack);
    }

    @Override
    public ItemStack func_130225_q(int armorSlot) {
        return armorSlot >= 0 && armorSlot < VANILLA_EQUIPMENT_SLOTS - 1 ? getEquipmentInSlot(armorSlot + 1) : null;
    }

    @Override
    public ItemStack[] getLastActiveItems() {
        ItemStack[] equipment = new ItemStack[VANILLA_EQUIPMENT_SLOTS];
        for (int slot = 0; slot < equipment.length; slot++) {
            equipment[slot] = getEquipmentInSlot(slot);
        }
        return equipment;
    }

    @Override
    public int getTotalArmorValue() {
        int armor = 0;
        for (int slot = MaidInventory.HEAD; slot <= MaidInventory.FEET; slot++) {
            ItemStack stack = this.maidInventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemArmor worn) {
                armor += worn.damageReduceAmount;
            }
        }
        return armor;
    }

    /** PORT: upstream worn armor reduction and durability use the 1.7.10 Forge armor API. */
    @Override
    protected float applyArmorCalculations(DamageSource source, float damage) {
        ItemStack[] armor = new ItemStack[MaidInventory.FEET - MaidInventory.HEAD + 1];
        for (int i = 0; i < armor.length; i++) {
            armor[i] = this.maidInventory.getStackInSlot(MaidInventory.FEET - i);
        }
        float reduced = ArmorProperties.ApplyArmor(this, armor, source, damage);
        for (int slot = MaidInventory.HEAD; slot <= MaidInventory.FEET; slot++) {
            ItemStack stack = this.maidInventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize <= 0) {
                this.maidInventory.setInventorySlotContents(slot, null);
            }
        }
        return reduced;
    }

    /** PORT: upstream EntityMaid#getItemInHand; hands are the port's equipment indices. */
    public ItemStack getItemInHand(int hand) {
        checkHand(hand);
        return this.maidInventory.getStackInSlot(hand);
    }

    /** Snowballs scooped from snow are visual equipment and never occupy a real slot. */
    public ItemStack getRenderedHandItem(int hand) {
        ItemStack held = getItemInHand(hand);
        return held == null && hasFlag(hand == MaidInventory.MAIN_HAND ? FLAG_SNOWBALL_MAIN : FLAG_SNOWBALL_OFF)
            ? this.snowballForRender
            : held;
    }

    public boolean isPickingUpSnowball() {
        return hasFlag(FLAG_SNOWBALL_PICKUP);
    }

    public void setSnowballFightPose(int hand, boolean pickingUp) {
        int pose = switch (hand) {
            case MaidInventory.MAIN_HAND -> FLAG_SNOWBALL_MAIN;
            case MaidInventory.OFF_HAND -> FLAG_SNOWBALL_OFF;
            default -> 0;
        };
        if (pose != 0 && pickingUp) {
            pose |= FLAG_SNOWBALL_PICKUP;
        }
        int flags = this.dataWatcher.getWatchableObjectInt(DATA_FLAGS);
        this.dataWatcher.updateObject(DATA_FLAGS, (flags & ~SNOWBALL_FLAGS) | pose);
    }

    public int getSwingingHand() {
        return this.swingingHand;
    }

    @Override
    public void swingItem() {
        swingHand(MaidInventory.MAIN_HAND);
    }

    /** PORT: EntityLivingBase#swingItem, with an explicit hand and a hand-aware entity status. */
    public void swingHand(int hand) {
        checkHand(hand);
        ItemStack stack = getItemInHand(hand);
        if (stack != null && stack.getItem()
            .onEntitySwing(this, stack)) {
            return;
        }
        int duration = isPotionActive(Potion.digSpeed) ? 6 - (1 + getActivePotionEffect(Potion.digSpeed).getAmplifier())
            : isPotionActive(Potion.digSlowdown)
                ? 6 + (1 + getActivePotionEffect(Potion.digSlowdown).getAmplifier()) * 2
                : 6;
        if (!this.isSwingInProgress || this.swingProgressInt >= duration / 2 || this.swingProgressInt < 0) {
            beginHandSwing(hand);
            if (!this.worldObj.isRemote) {
                this.worldObj
                    .setEntityState(this, hand == MaidInventory.MAIN_HAND ? STATUS_SWING_MAIN : STATUS_SWING_OFF);
            }
        }
    }

    public void setFishingHook(MaidFishingHook hook) {
        this.fishingHook = hook;
    }

    public boolean hasFishingHook() {
        return this.fishingHook != null && !this.fishingHook.isDead
            && this.fishingHook.worldObj == this.worldObj
            && this.fishingHook.getMaidOwner() == this;
    }

    // PORT: upstream mixin/client/ItemPropertiesMixin — 1.7.10 ItemRenderer asks the entity for its icon.
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getItemIcon(ItemStack stack, int pass) {
        if (stack == getHeldItem() && stack.getItem() == Items.fishing_rod && hasFishingHook()) {
            return Items.fishing_rod.func_94597_g();
        }
        return super.getItemIcon(stack, pass);
    }

    private void beginHandSwing(int hand) {
        this.swingingHand = hand;
        this.swingProgressInt = -1;
        this.isSwingInProgress = true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void handleHealthUpdate(byte status) {
        if (status == STATUS_SWING_MAIN || status == STATUS_SWING_OFF) {
            beginHandSwing(status == STATUS_SWING_MAIN ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND);
        } else if (status == STATUS_GAME_WIN) {
            gameStatue = 1;
        } else if (status == STATUS_GAME_LOST) {
            gameStatue = 2;
        } else if (status == STATUS_GAME_RESET) {
            gameStatue = 0;
        } else if (status == STATUS_HEAL_MEAL_PARTICLES) {
            spawnHealParticles();
        } else if (status == STATUS_BAUBLE_CLOUD) {
            com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem
                .spawnMaidReleaseParticles(worldObj, posX, posY, posZ);
        } else if (status == STATUS_BAUBLE_BUBBLE || status == STATUS_BAUBLE_HEART) {
            spawnBaubleParticles(status == STATUS_BAUBLE_BUBBLE);
        } else {
            super.handleHealthUpdate(status);
        }
    }

    @SideOnly(Side.CLIENT)
    private void spawnBaubleParticles(boolean bubbles) {
        for (int i = 0; i < 8; i++) {
            double radius = bubbles ? 1 : width;
            double x = posX + (2 * rand.nextDouble() - 1) * radius;
            double y = posY + (bubbles ? rand.nextDouble() / 2 : rand.nextDouble() * height + 0.5D);
            double z = posZ + (2 * rand.nextDouble() - 1) * radius;
            if (bubbles) {
                worldObj.spawnParticle("bubble", x, y, z, 0, 0.1D, 0);
            } else {
                worldObj.spawnParticle(
                    "heart",
                    x,
                    y,
                    z,
                    rand.nextGaussian() * 0.02D,
                    rand.nextGaussian() * 0.02D,
                    rand.nextGaussian() * 0.02D);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public void spawnHealParticles() {
        spawnHealParticles(7 + this.rand.nextInt(3));
    }

    @SideOnly(Side.CLIENT)
    private void spawnHealParticles(int count) {
        for (int i = 0; i < count; i++) {
            double x = this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width;
            double y = this.posY + this.rand.nextDouble() * this.height;
            double z = this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width;
            this.worldObj.spawnParticle("mobSpell", x, y, z, 0.9D, 0.1D, 0.1D);
        }
    }

    public boolean isUsingItem() {
        return this.itemUseState.isUsingItem();
    }

    public boolean isUsingItem(ItemStack stack) {
        return this.itemUseState.isUsingItem(stack);
    }

    public int getUsedItemHand() {
        return this.itemUseState.getUsedItemHand();
    }

    public int getTicksUsingItem() {
        return this.itemUseState.getTicksUsingItem();
    }

    /** Remaining synchronized item-use duration in ticks, including the maid's use-speed adjustment. */
    public int getItemUseRemainingTicks() {
        return this.itemUseState.getRemainingUseTicks();
    }

    public void startUsingItem(int hand) {
        startUsingItem(hand, 0);
    }

    public boolean startUsingItem(int hand, int minimumDuration) {
        return this.itemUseState.start(hand, minimumDuration, false);
    }

    // PORT: upstream MaidBreathAirTask#startEatBreatheItem bypasses the meal selection rules.
    public void startBreathingItem(int hand) {
        ItemStack stack = getItemInHand(hand);
        if (!startUsingItem(hand, 0)) {
            return;
        }
        float total = stack.getItem() instanceof ItemFood food ? mealNutrition(stack, food) : 0.0F;
        if (getRNG().nextInt(HEAL_MEAL_NUTRITION) < total) {
            heal(Math.max(total / HEAL_MEAL_NUTRITION, 1.0F));
            // Each successful start keeps its delayed particle even if consumption is interrupted.
            MaidHealParticleMessage.sendToNearby(this, stack.getMaxItemUseDuration());
        }
    }

    public boolean startChargingItem(int hand, int minimumDuration) {
        return this.itemUseState.start(hand, minimumDuration, true);
    }

    public boolean startHoldingItem(int hand) {
        return this.itemUseState.start(hand, 72_000, true);
    }

    public void stopUsingItem() {
        this.itemUseState.stop();
    }

    public void applyDrinkingPotion(ItemStack stack, ItemPotion potion) {
        this.itemUseState.applyDrinkingPotion(stack, potion);
    }

    public boolean isSleeping() {
        return this.ridingEntity instanceof EntitySit seat && EntitySit.MAID_BED.equals(seat.getJoyType());
    }

    public void startWorkMeal(int hand) {
        startMeal(hand, MaidMealType.WORK_MEAL);
    }

    public void startMeal(int hand, MaidMealType mealType) {
        if (worldObj.isRemote) {
            return;
        }
        ItemStack meal = getItemInHand(hand);
        IMaidMeal rule = MaidMealManager.findMeal(mealType, this, meal, hand);
        if (rule != null) startMeal(rule, meal, hand);
    }

    /** PORT: upstream meal tasks invoke the selected extension rule without an extra global bauble phase. */
    public void startMeal(IMaidMeal rule, ItemStack meal, int hand) {
        if (worldObj.isRemote) return;
        long previousActionId = this.itemUseState.getActionId();
        rule.onMaidEat(this, meal, hand);
        this.itemUseState.bindNewMealAction(rule, previousActionId);
    }

    public void startDefaultMeal(int hand, MaidMealType mealType) {
        startDefaultMeal(getItemInHand(hand), hand, mealType);
    }

    /** PORT: default meal callbacks capture food properties before baubles can mutate the current hand. */
    public void startDefaultMeal(ItemStack meal, int hand, MaidMealType mealType) {
        if (worldObj.isRemote || meal == null || !(meal.getItem() instanceof ItemFood food)) {
            return;
        }
        float total = mealNutrition(meal, food);
        MaidBaubleHelper.onMaidEat(this, meal, mealType);
        // PORT: default HEAL/WORK callbacks still apply their start effects when native startUsingItem
        // keeps an existing action. Do not reset that action's remaining duration or completion rule.
        startUsingItem(hand, 0);
        if (mealType == MaidMealType.HEAL_MEAL && getRNG().nextInt(HEAL_MEAL_NUTRITION) < total) {
            // PORT: upstream DefaultMaidHealSelfMeal applies the health change before consumption.
            heal(Math.max(1.0F, total / HEAL_MEAL_NUTRITION));
            MaidHealParticleMessage.sendToNearby(this, meal.getMaxItemUseDuration());
        } else if (mealType == MaidMealType.WORK_MEAL) {
            int points = getRNG().nextInt(100) < total ? 0 : 1;
            applyTimedFavorability("WorkMeal", points, WORK_MEAL_COOLDOWN);
            if (points > 0) {
                this.workMealHeartDelay = meal.getMaxItemUseDuration();
            }
        } else if (mealType == MaidMealType.HOME_MEAL) {
            // PORT: DefaultMaidHomeMeal uses the captured nutrition after baubles, even after dismount.
            int points = recordPicnicMeal(total);
            if (points > 0) {
                this.workMealHeartDelay = meal.getMaxItemUseDuration();
            }
        }
    }

    private static void checkHand(int hand) {
        if (hand != MaidInventory.MAIN_HAND && hand != MaidInventory.OFF_HAND) {
            throw new IllegalArgumentException("Not a maid hand: " + hand);
        }
    }

    /**
     * PORT: {@code EntityLivingBase.attackEntityAsMob} is an empty stub on
     * 1.7.10 (it only records the last attacker and returns false); the real
     * implementation lives in {@code EntityMob}. The maid is not a mob, so the
     * damage application has to be reimplemented here.
     */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        if (!worldObj.isRemote) {
            if (MinecraftForge.EVENT_BUS.post(new MaidHurtTarget.Pre(this, target))) {
                return true;
            }
            MaidBaubleHelper.onMeleeAttack(this, target);
        }
        setLastAttacker(target);
        // PORT: EntityMob does this for mobs; the maid is not a mob, so the
        // arm swing (and therefore the swing animation state) needs it here.
        swingItem();
        ItemStack held = getHeldItem();
        boolean hit = TConstructMeleeCompat.isWeapon(held) ? TConstructMeleeCompat.attack(held, this, target)
            : attackWithVanillaDamage(target);
        if (!worldObj.isRemote) {
            MinecraftForge.EVENT_BUS.post(new MaidHurtTarget.Post(this, target, hit));
        }
        if (getTask() instanceof IAttackTask attackTask && attackTask.hasExtraAttack(this, target)) {
            return attackTask.doExtraAttack(this, target) && hit;
        }
        return hit;
    }

    private boolean attackWithVanillaDamage(Entity target) {
        float damage = (float) getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
        int knockback = 0;
        if (target instanceof EntityLivingBase living) {
            damage += EnchantmentHelper.getEnchantmentModifierLiving(this, living);
            knockback = EnchantmentHelper.getKnockbackModifier(this, living);
        }
        boolean hit = target.attackEntityFrom(DamageSource.causeMobDamage(this), damage);
        if (!worldObj.isRemote) {
            // PORT: upstream super.doHurtTarget delegates these effects to Mob; use EntityMob's 1.7.10 hooks.
            if (hit) {
                if (knockback > 0) {
                    float yaw = this.rotationYaw * (float) Math.PI / 180.0F;
                    target.addVelocity(
                        -MathHelper.sin(yaw) * knockback * 0.5D,
                        0.1D,
                        MathHelper.cos(yaw) * knockback * 0.5D);
                    this.motionX *= 0.6D;
                    this.motionZ *= 0.6D;
                }
                int fireAspect = EnchantmentHelper.getFireAspectModifier(this);
                if (fireAspect > 0) {
                    target.setFire(fireAspect * 4);
                }
                if (target instanceof EntityLivingBase living) {
                    EnchantmentHelper.func_151384_a(living, this);
                }
                EnchantmentHelper.func_151385_b(this, target);
            }
            ItemStack weapon = getHeldItem();
            if (hit && weapon != null && target instanceof EntityLivingBase living) {
                // PORT: upstream hurtEnemy is Item#hitEntity in 1.7.10.
                weapon.getItem()
                    .hitEntity(weapon, living, this);
                if (weapon.stackSize <= 0 && getHeldItem() == weapon) {
                    this.maidInventory.setInventorySlotContents(MaidInventory.MAIN_HAND, null);
                }
            }
        }
        return hit;
    }

    public boolean canAttackTarget(EntityLivingBase target) {
        return target != null && target != this
            && target.isEntityAlive()
            && target.worldObj == worldObj
            && (getTask() instanceof IAttackTask attackTask ? attackTask.canAttack(this, target)
                : getAttackList().canAttack(this, target));
    }

    public boolean canSee(EntityLivingBase target) {
        return getTask() instanceof IRangedAttackTask rangedTask ? rangedTask.canSee(this, target)
            : getEntitySenses().canSee(target);
    }

    public void performRangedAttack(EntityLivingBase target, float distanceFactor) {
        if (!worldObj.isRemote && getTask() instanceof IRangedAttackTask rangedTask) {
            MaidBaubleHelper.onRangedAttack(this, rangedTask);
            rangedTask.performRangedAttack(this, target, distanceFactor);
        }
    }

    @Override
    public void onKillEntity(EntityLivingBase target) {
        super.onKillEntity(target);
        if (!worldObj.isRemote) {
            // The 1.7.10 callback runs after Forge has accepted the victim's death.
            this.killRecord.onTargetDeath(this, target);
        }
    }

    /** PORT: upstream EntityMaid#getMeleeAttackRangeSqr, with a base reach of 2 in 1.7.10. */
    public double getMeleeAttackReachSquared() {
        double reach = switch (getFavorabilityLevel()) {
            case 1 -> 3.0D;
            case 2 -> 5.0D;
            case 3 -> 7.0D;
            default -> 2.0D;
        };
        return reach * reach;
    }

    /** PORT: vanilla 1.20 weapon attack speeds, since 1.7.10 has no built-in attack-speed attribute. */
    public int getMeleeAttackCooldownTicks() {
        ItemStack held = getHeldItem();
        Collection<AttributeModifier> speedModifiers = held == null ? List.of()
            : held.getAttributeModifiers()
                .get("generic.attackSpeed");
        double baseSpeed = speedModifiers.isEmpty() ? legacyMeleeAttackSpeed(held) : 4.0D;
        double attackSpeed = applyAttributeModifiers(baseSpeed, speedModifiers);
        return attackSpeed > 0.0D ? Math.max(1, (int) (20.0D / attackSpeed)) : 20;
    }

    private static double legacyMeleeAttackSpeed(ItemStack held) {
        if (held == null) {
            return 4.0D;
        }
        Item item = held.getItem();
        if (item instanceof ItemSword || TConstructMeleeCompat.isWeapon(held)) {
            return 1.6D;
        }
        if (item instanceof ItemAxe) {
            return 0.8D;
        }
        if (item instanceof ItemPickaxe) {
            return 1.2D;
        }
        if (item instanceof ItemSpade) {
            return 1.0D;
        }
        if (item == Items.wooden_hoe || item == Items.golden_hoe) {
            return 1.0D;
        }
        if (item == Items.stone_hoe) {
            return 2.0D;
        }
        if (item == Items.iron_hoe) {
            return 3.0D;
        }
        return 4.0D;
    }

    private static double applyAttributeModifiers(double baseValue, Collection<AttributeModifier> modifiers) {
        double additive = 0.0D;
        double addToBase = 0.0D;
        double multiplyTotal = 1.0D;
        for (AttributeModifier modifier : modifiers) {
            switch (modifier.getOperation()) {
                case 0 -> additive += modifier.getAmount();
                case 1 -> addToBase += modifier.getAmount();
                case 2 -> multiplyTotal *= 1.0D + modifier.getAmount();
                default -> throw new IllegalArgumentException("Unknown attack modifier operation");
            }
        }
        double adjustedBase = baseValue + additive;
        return (adjustedBase + adjustedBase * addToBase) * multiplyTotal;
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
        IMaidTask next = MaidTaskManager.get(id);
        if (next == null || !next.isAvailable()) {
            return false;
        }
        if (id.equals(getTaskId())) {
            return true;
        }
        this.dataWatcher.updateObject(DATA_TASK_ID, id);
        refreshTaskAI();
        return true;
    }

    /** Rebuild the active task goals using the current configuration. */
    public void refreshTaskAI() {
        if (this.taskAIRegistered) {
            removeWorkGoals();
            this.taskAIRegistered = false;
        }
        this.workGoals = List.copyOf(getTask().createWorkGoals(this));
        onActivityChanged(this.brain.getActivity());
    }

    private void removeWorkGoals() {
        for (IMaidTask.WorkGoal workGoal : this.workGoals) {
            this.tasks.removeTask(workGoal.goal());
        }
    }

    /** PORT: upstream {@code EntityMaid#getBrain()}. */
    public MaidBrain getBrain() {
        return this.brain;
    }

    public MaidShield getShield() {
        return this.shield;
    }

    /** PORT: upstream {@code EntityMaid#getTask()}, falling back to idle. */
    public IMaidTask getTask() {
        IMaidTask task = MaidTaskManager.get(getTaskId());
        return task == null || !task.isAvailable() ? MaidTaskManager.getIdleTask() : task;
    }

    /**
     * Switches the work AI on or off. Keeping the same task instance across
     * WORK and RIDE_WORK allows fishing to keep its seat and hook state.
     */
    public void onActivityChanged(MaidActivity activity) {
        boolean shouldWork = !this.workGoals.isEmpty()
            && (activity == MaidActivity.WORK || activity == MaidActivity.RIDE_WORK && getTask().canWorkWhileRiding());
        if (shouldWork == this.taskAIRegistered) {
            return;
        }
        if (shouldWork) {
            for (IMaidTask.WorkGoal workGoal : this.workGoals) {
                this.tasks.addTask(workGoal.priority(), workGoal.goal());
            }
        } else {
            removeWorkGoals();
        }
        this.taskAIRegistered = shouldWork;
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
        tag.removeTag(VANILLA_EQUIPMENT_NBT);
        tag.setString(TASK_NBT, getTaskId());
        tag.setByte(FLAGS_NBT, getFlags());
        tag.setString(SKIN_NBT, getSkinId());
        tag.setString(SOUND_PACK_NBT, getSoundPackId());
        tag.setString(BACKPACK_NBT, getMaidBackpackId());
        IBackpackData customBackpack = getBackpackData();
        if (customBackpack != null) {
            NBTTagCompound backpackTag = new NBTTagCompound();
            customBackpack.save(backpackTag, this);
            tag.setTag(BACKPACK_DATA_NBT, backpackTag);
        } else {
            tag.removeTag(BACKPACK_DATA_NBT);
        }
        tag.setLong(HOME_MEAL_NBT, Math.max(0L, nextHomeMeal - worldObj.getTotalWorldTime()));
        if ("furnace_backpack".equals(getMaidBackpackId())) {
            NBTTagCompound furnace = new NBTTagCompound();
            backpackFurnace.writeToNBT(furnace);
            tag.setTag(FURNACE_BACKPACK_NBT, furnace);
        } else if ("tank_backpack".equals(getMaidBackpackId())) {
            NBTTagCompound tank = new NBTTagCompound();
            backpackTank.write(tank);
            tag.setTag(TANK_BACKPACK_NBT, tank);
        }
        tag.setBoolean(INVULNERABLE_NBT, isMaidInvulnerable());
        tag.setBoolean("NoAI", isNoAi());
        tag.setInteger(EXPERIENCE_NBT, getExperience());
        tag.setInteger(FAVORABILITY_NBT, getFavorability());
        tag.setBoolean(FAVORABILITY_ATTRIBUTES_NBT, true);
        this.favorabilityCooldowns.write(tag);
        tag.setBoolean(LIGHTNING_NBT, isStruckByLightning());
        tag.setInteger("GomokuWinCount", gomokuWinCount);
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
        this.handItemMemory.write(tag);
        this.baubleInventory.writeToNBT(tag);
        this.attackList.writeToNBT(tag);
        this.killRecord.write(tag);
        this.taskData.writeToEntityTag(tag);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        // Vanilla clamps the saved health against the maximum while reading it.
        readMaidInventory(tag);
        super.readEntityFromNBT(tag);
        readMaidSaveData(tag);
    }

    /**
     * PORT: upstream readAdditionalSaveData skips Entity root names. Only the vanilla
     * parent chain needs a current-name copy; maid and extension data retain the full input.
     */
    public void readMaidAdditionalData(NBTTagCompound tag) {
        NBTTagCompound livingData = (NBTTagCompound) tag.copy();
        livingData.setString("CustomName", getCustomNameTag());
        livingData.setBoolean("CustomNameVisible", getAlwaysRenderNameTag());
        // Preserve the same inventory-before-health ordering as the full NBT reader.
        readMaidInventory(tag);
        super.readEntityFromNBT(livingData);
        readMaidSaveData(tag);
    }

    private void readMaidSaveData(NBTTagCompound tag) {
        this.taskData.readSaveData(tag);
        this.killRecord.read(tag);
        String saved = tag.getString(TASK_NBT);
        IMaidTask savedTask = MaidTaskManager.get(saved);
        this.dataWatcher.updateObject(DATA_TASK_ID, savedTask != null && savedTask.isAvailable() ? saved : TaskIdle.ID);
        this.dataWatcher.updateObject(DATA_FLAGS, tag.getByte(FLAGS_NBT) & SAVED_FLAGS);
        this.dataWatcher.updateObject(DATA_SKIN, MaidSkins.resolve(tag.getString(SKIN_NBT)));
        String soundPack = tag.getString(SOUND_PACK_NBT);
        if (MaidSoundPacks.isValidId(soundPack)) {
            this.dataWatcher.updateObject(DATA_SOUND_PACK, soundPack);
        }
        String backpack = tag.getString(BACKPACK_NBT);
        nextHomeMeal = worldObj.getTotalWorldTime() + Math.min(600L, Math.max(0L, tag.getLong(HOME_MEAL_NBT)));
        setMaidBackpackId(BackpackManager.find(backpack) == null ? "" : backpack);
        // Reading into an existing entity must also replace an earlier instance's custom data.
        backpackDataId = null;
        IBackpackData customBackpack = getBackpackData();
        if (customBackpack != null && tag.hasKey(BACKPACK_DATA_NBT, 10)) {
            customBackpack.load(tag.getCompoundTag(BACKPACK_DATA_NBT), this);
        }
        if ("furnace_backpack".equals(getMaidBackpackId())) {
            backpackFurnace.readFromNBT(tag.getCompoundTag(FURNACE_BACKPACK_NBT));
        } else if ("tank_backpack".equals(getMaidBackpackId())) {
            backpackTank.read(tag.getCompoundTag(TANK_BACKPACK_NBT));
            syncBackpackFluid();
        }
        setMaidInvulnerable(tag.getBoolean(INVULNERABLE_NBT));
        this.dataWatcher.updateObject(DATA_EXPERIENCE, Math.max(0, tag.getInteger(EXPERIENCE_NBT)));
        this.dataWatcher.updateObject(
            DATA_FAVORABILITY,
            MathHelper.clamp_int(tag.getInteger(FAVORABILITY_NBT), 0, MAX_FAVORABILITY));
        setMaidFlag(FLAG_LIGHTNING, tag.getBoolean(LIGHTNING_NBT));
        this.favorabilityCooldowns.read(tag, this.worldObj.getTotalWorldTime());
        if (this.worldObj.isRemote || !tag.getBoolean(FAVORABILITY_ATTRIBUTES_NBT)) {
            updateFavorabilityAttributes();
            if (!tag.hasKey("HealF", 99) && !tag.hasKey("Health", 99)) {
                setHealth(getMaxHealth());
            }
        }
        gomokuWinCount = Math.max(0, tag.getInteger("GomokuWinCount"));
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
        this.baubleInventory.readFromNBT(tag);
        this.attackList.readFromNBT(tag);
        // The constructor installed the default task; rebuild for the saved id.
        refreshTaskAI();
        updateHomeRestriction();
        setNoAi(tag.getBoolean("NoAI"));
    }

    private void readMaidInventory(NBTTagCompound tag) {
        this.itemUseState.stop();
        this.handItemMemory.read(tag);
        ItemStack[] stacks = new ItemStack[MaidInventory.SIZE];
        // Prior versions let vanilla callers write to the inherited equipment array independently.
        NBTTagList legacy = tag.getTagList(VANILLA_EQUIPMENT_NBT, 10);
        for (int slot = 0; slot < Math.min(legacy.tagCount(), VANILLA_EQUIPMENT_SLOTS); slot++) {
            stacks[maidSlotForVanillaEquipment(slot)] = ItemStack.loadItemStackFromNBT(legacy.getCompoundTagAt(slot));
        }
        NBTTagList items = tag.getTagList(INVENTORY_NBT, 10);
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound item = items.getCompoundTagAt(i);
            int slot = item.getByte("Slot") & 255;
            if (slot < stacks.length) {
                stacks[slot] = ItemStack.loadItemStackFromNBT(item);
            }
        }
        for (int slot = 0; slot < stacks.length; slot++) {
            this.maidInventory.loadSlotFromNBT(slot, stacks[slot]);
        }
    }

    /** Returns extension data associated with a registered task-data key. */
    public <T> T getData(TaskDataKey<T> key) {
        return this.taskData.getData(key);
    }

    /** Returns existing data or stores and returns the supplied default value. */
    public <T> T getOrCreateData(TaskDataKey<T> key, T defaultValue) {
        return this.taskData.getOrCreateData(key, defaultValue);
    }

    /** Stores extension data without sending it to clients. */
    public <T> void setData(TaskDataKey<T> key, T value) {
        this.taskData.setData(key, value);
    }

    /** Stores extension data and immediately synchronizes its client representation. */
    public <T> void setAndSyncData(TaskDataKey<T> key, T value) {
        this.taskData.setData(key, value);
        if (!this.worldObj.isRemote) {
            MaidTaskDataMessage.sendToTracking(this);
        }
    }

    public void applySyncedTaskData(NBTTagCompound data) {
        this.taskData.readSyncData(data);
    }

    public NBTTagCompound getSyncedTaskData() {
        return this.taskData.getSyncData();
    }

    // PORT: upstream EntityMaid#changeDimension avoids portals by teleporting locally instead of changing worlds.
    @Override
    public void travelToDimension(int dimensionId) {
        MaidBaubleHelper.teleportRandomly(this);
    }

    @Override
    public void onDeath(DamageSource source) {
        if (this.dead) {
            return;
        }
        if (this.worldObj.isRemote) {
            super.onDeath(source);
            return;
        }
        if (MaidBaubleHelper.onDeath(this, source) || MinecraftForge.EVENT_BUS.post(new MaidDeathEvent(this, source))) {
            restoreHealthAfterCancelledDeath();
            return;
        }
        super.onDeath(source);
        // Forge 1.7.10 invokes its own cancellable death event at the start of super.onDeath.
        if (!this.dead) {
            restoreHealthAfterCancelledDeath();
            return;
        }
        extinguish();
        setFlag(0, false);
        clearActivePotions();
        reduceFavorabilityOnDeath();
        MaidDeathInventory.drop(this);
        sendMaidDeathPosition();
    }

    // PORT: upstream EntityMaid#sendMaidPos — 1.7.10 uses numeric dimension IDs and plain chat components.
    private void sendMaidDeathPosition() {
        // Vanilla 1.7.10 does not register this modern rule; absence keeps the upstream enabled default.
        boolean showDeathMessages = !this.worldObj.getGameRules()
            .hasRule("showDeathMessages") || this.worldObj.getGameRules()
                .getGameRuleBooleanValue("showDeathMessages");
        if (showDeathMessages && getOwner() instanceof EntityPlayerMP owner) {
            String modelId = getModelId();
            String modelName = modelId.substring(modelId.indexOf(':') + 1);
            owner.addChatMessage(
                new ChatComponentText(
                    String.format(
                        "[name:\"%s\", x:%d, y:%d, z:%d, dim:%d]",
                        modelName,
                        MathHelper.floor_double(this.posX),
                        MathHelper.floor_double(this.posY),
                        MathHelper.floor_double(this.posZ),
                        this.dimension)));
        }
    }

    private void restoreHealthAfterCancelledDeath() {
        if (getHealth() <= 0.0F) {
            setHealth(1.0F);
        }
    }

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        // PORT: upstream EntityMaid#getExperienceReward returns the maid's stored experience.
        return getExperience();
    }

    @Override
    protected void onDeathUpdate() {
        // PORT: upstream isAlwaysExperienceDropper. 1.7.10 gates the native XP payout on recentlyHit/isPlayer.
        // Scope the compatibility flag to the payout tick so kill attribution and normal hit timers stay intact.
        int previousHit = this.recentlyHit;
        if (!this.worldObj.isRemote && this.deathTime == 19) {
            this.recentlyHit = Math.max(1, previousHit);
        }
        try {
            super.onDeathUpdate();
        } finally {
            this.recentlyHit = previousHit;
        }
    }

    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        // Equipment is collected with the rest of the maid inventory after death is accepted.
    }

    void removeBackpackOnDeath(com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone tombstone,
        Consumer<ItemStack> collect) {
        this.backpackInteraction.remove(tombstone, collect);
    }

    /**
     * PORT: upstream plays maid voices as custom OpenAL buffers selected by the
     * synced sound-pack id. 1.7.10 resolves sound names through sounds.json, so
     * each voice pack has its own name prefix ({@code maid.<pack>.<category>.<event>})
     * generated by {@code scripts/gen-sounds-json.py}.
     */
    String maidSound(String category, String event) {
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

    /** PORT: upstream EntityMaid#playSound — preserve the source entity for client-side playback. */
    @Override
    public void playSound(String name, float volume, float pitch) {
        if (name == null) {
            return;
        }
        if (name.startsWith(TouhouLittleMaid.MOD_ID + ":maid.")) {
            if (!worldObj.isRemote) {
                PlayMaidSoundMessage.sendToNearby(this, name);
            } else {
                TouhouLittleMaid.PROXY.playMaidSound(getEntityId(), name);
            }
        } else {
            super.playSound(name, volume, pitch);
        }
    }

    private boolean suppressMaidVoice() {
        // 1.7.10 replays hurt/death sounds with the client health status packet.
        // Use the server voice so cancellation applies once, without duplicate client health sounds.
        return this.worldObj.isRemote || MinecraftForge.EVENT_BUS.post(new MaidPlaySoundEvent(this))
            || MaidBaubleHelper.isMuted(this);
    }

    /** PORT: upstream {@code getAmbientSound()} delegates to the current task. */
    @Override
    protected String getLivingSound() {
        if (suppressMaidVoice()) {
            return null;
        }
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
        if (this.worldObj.isRemote || this.skipHurtSound) {
            return null;
        }
        // PORT: 1.20 Mob#playHurtSound resets ambient timing even if the maid returns no voice.
        this.livingSoundTime = -getTalkInterval();
        if (suppressMaidVoice()) {
            return null;
        }
        DamageSource source = this.lastDamageSource;
        if (source != null) {
            if (source.isFireDamage()) {
                return maidSound("ai", "hurt_fire");
            }
            if (source.getEntity() instanceof EntityPlayer) {
                if (this.playerHurtSoundCooldown <= 0) {
                    this.playerHurtSoundCooldown = PLAYER_HURT_SOUND_INTERVAL;
                    return maidSound("ai", "hurt_player");
                }
                return null;
            }
        }
        return maidSound("ai", "hurt");
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote) {
            if (MinecraftForge.EVENT_BUS.post(new MaidAttackEvent(this, source, amount))
                || MaidBaubleHelper.onInjured(this, source)) {
                return false;
            }
            // PORT: upstream EntityMaid#hurt uses the damage owner, including projectile shooters.
            if (source.getEntity() instanceof EntityPlayer player && isOnSameTeam(player)) {
                amount = MathHelper.clamp_float(amount / 5.0F, 0.0F, 2.0F);
            }
        }
        DamageSource previousSource = this.lastDamageSource;
        boolean previousSkipHurtSound = this.skipHurtSound;
        this.lastDamageSource = source;
        // 1.7.10 calls getHurtSound even when its damage immunity check skips playback.
        this.skipHurtSound = this.hurtResistantTime > this.maxHurtResistantTime / 2.0F;
        boolean hurt;
        try {
            hurt = super.attackEntityFrom(source, amount);
        } finally {
            this.lastDamageSource = previousSource;
            this.skipHurtSound = previousSkipHurtSound;
        }
        if (hurt && !this.worldObj.isRemote) {
            this.brain.startPanic();
            RandomEmoji.onHurt(this);
        }
        return hurt;
    }

    // PORT: upstream MaidLivingEntityEvent uses LivingDamageEvent, which 1.7.10 does not expose.
    @Override
    protected void damageEntity(DamageSource source, float amount) {
        if (this.worldObj.isRemote || isEntityInvulnerable()) {
            return;
        }
        amount = ForgeHooks.onLivingHurt(this, source, amount);
        if (amount <= 0.0F) {
            return;
        }
        amount = applyPotionDamageCalculations(source, applyArmorCalculations(source, amount));
        float healthDamage = Math.max(amount - getAbsorptionAmount(), 0.0F);
        setAbsorptionAmount(getAbsorptionAmount() - (amount - healthDamage));
        healthDamage = MaidBaubleHelper.modifyInjury(this, source, healthDamage);
        if (healthDamage > 0.0F) {
            MaidDamageEvent event = new MaidDamageEvent(this, source, healthDamage);
            if (!MinecraftForge.EVENT_BUS.post(event) && event.getAmount() > 0.0F) {
                float previousHealth = getHealth();
                setHealth(previousHealth - event.getAmount());
                func_110142_aN().func_94547_a(source, previousHealth, event.getAmount());
            }
        }
    }

    /** PORT: MagicProtectBauble#onInjured may run inside 1.7.10's mutable potion-map iterator. */
    public void clearPotionEffectsFromProtection() {
        if (this.updatingPotionEffects) {
            this.clearProtectionPotionEffects = true;
        } else {
            clearActivePotions();
        }
    }

    @Override
    protected void updatePotionEffects() {
        this.updatingPotionEffects = true;
        try {
            super.updatePotionEffects();
        } finally {
            this.updatingPotionEffects = false;
            if (this.clearProtectionPotionEffects) {
                this.clearProtectionPotionEffects = false;
                clearActivePotions();
            }
        }
    }

    // PORT: upstream mixin/EntityMixin#positionRider — adjust the maid after vanilla updates its rider position.
    @Override
    public void updateRidden() {
        super.updateRidden();
        if (this.ridingEntity instanceof EntityPlayer player) {
            float yaw = player.renderYawOffset * ((float) Math.PI / 180.0F);
            setPosition(
                player.posX - 0.75D * MathHelper.sin(yaw),
                player.boundingBox.minY + (player.isSneaking() ? -0.15D : 0.15D) + this.yOffset - this.ySize,
                player.posZ + 0.75D * MathHelper.cos(yaw));
        }
    }

    @Override
    public void mountEntity(Entity vehicle) {
        // PORT: MaidMountEvent leaves boarding to the chair. Vanilla has only one passenger slot.
        if (vehicle instanceof EntityBoat && vehicle.riddenByEntity instanceof EntityChair
            || vehicle != null && EntityChairMount.hasEmptyChair(vehicle)) {
            return;
        }
        if (vehicle != null && !(vehicle instanceof EntitySit) && !isRideable()) {
            return;
        }
        if (vehicle == null && this.ridingEntity instanceof EntityPlayer player) {
            // Vanilla puts dismounted riders above their mount. Use the player's feet so a low ceiling is safe.
            boolean sameWorld = player.worldObj == this.worldObj;
            double x = sameWorld ? player.posX : this.posX;
            double y = sameWorld ? player.boundingBox.minY : this.boundingBox.minY;
            double z = sameWorld ? player.posZ : this.posZ;
            super.mountEntity(null);
            this.ySize = 0.0F;
            setLocationAndAngles(x, y, z, this.rotationYaw, this.rotationPitch);
            return;
        }
        super.mountEntity(vehicle);
    }

    @Override
    public void onUpdate() {
        if (!MinecraftForge.EVENT_BUS.post(new MaidTickEvent(this))) {
            super.onUpdate();
        }
        if (!this.worldObj.isRemote && !this.isDead) {
            long intervalTicks = Math.max(5L, GeneralConfig.maidBackupIntervalSeconds) * 20L;
            if (this.worldObj.getTotalWorldTime() % intervalTicks == Math.floorMod(
                (long) this.getUniqueID()
                    .hashCode(),
                intervalTicks)) {
                com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager.save(this);
            }
        }
    }

    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();
        if (this.playerHurtSoundCooldown > 0) {
            --this.playerHurtSoundCooldown;
        }
        if (!worldObj.isRemote && bellHighlightTicks > 0 && --bellHighlightTicks == 0) {
            setMaidFlag(FLAG_BELL_HIGHLIGHT, false);
        }
        if (this.climbFallDelayTicks > 0) {
            --this.climbFallDelayTicks;
            this.fallDistance = 0.0F;
        }
        // PORT: upstream EntityMaid#baseTick/randomRestoreHealth runs independently of the maid's AI.
        if (getHealth() < getMaxHealth() && this.rand.nextFloat() < 0.0025) {
            heal(1.0F);
            int count = 7 + this.rand.nextInt(3);
            if (this.worldObj.isRemote) {
                spawnHealParticles(count);
            }
        }
    }

    @Override
    public void onLivingUpdate() {
        this.swimDirection = null;
        setCombatStrafe(0.0F, 0.0F);
        updateHomeRestriction();
        boolean aiEnabled = !isNoAi();
        try {
            if (aiEnabled) {
                this.brain.tick();
                if (!this.worldObj.isRemote && isEntityAlive() && !isMaidGuiOpen()) {
                    this.edibleBlockAI.tickSearchCooldown();
                }
            }
            super.onLivingUpdate();
        } finally {
            this.brain.finishAiTime();
        }
        this.itemUseState.tick();
        if (!this.worldObj.isRemote) {
            this.backpackInteraction.tick();
            IBackpackData customBackpack = getBackpackData();
            if (customBackpack != null) {
                customBackpack.serverTick(this);
            }
            this.shield.tick();
            tickMealParticles();
            updateSwimmingPose();
            this.favorabilityCooldowns.tick();
            if (!(this.ridingEntity instanceof EntitySit)) {
                resetGameStatue();
            }
            if (ticksExisted % 20 == 0) {
                var index = com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.get(worldObj);
                if (index != null) {
                    index.track(this);
                }
            }
            if (aiEnabled) {
                pickupNearbyItems();
            }
            syncEquipment();
            syncBackpackShowItem();
            tickChatBubble();
            WirelessIOHelper.tick(this);
            MaidBaubleHelper.tick(this);
            if (this.worldObj instanceof WorldServer world) {
                this.baubleInventory.syncDisplay(world);
            }
            if ("furnace_backpack".equals(getMaidBackpackId())) {
                backpackFurnace.updateEntity();
            } else if ("tank_backpack".equals(getMaidBackpackId())) {
                backpackTank.tick();
                syncBackpackFluid();
            }
        } else {
            // Network DataWatcher changes also detach/recreate the client-side extension state.
            getBackpackData();
            spawnInvulnerableParticles();
            this.previousSwimAmount = this.swimAmount;
            this.swimAmount = MathHelper.clamp_float(this.swimAmount + (isMaidSwimming() ? 0.15F : -0.15F), 0, 1);
            if (this.clientHeadYawTargetSet) {
                this.rotationYawHead = approachRotation(
                    this.rotationYawHead,
                    this.clientHeadYawTarget,
                    HEAD_LOOK_SPEED);
            }
        }
    }

    // PORT: upstream EntityMaid#spawnPortalParticle — 1.7.10 particle names are strings.
    private void spawnInvulnerableParticles() {
        if (GeneralConfig.invulnerableParticleEffect && isMaidInvulnerable() && getOwner() != null) {
            this.worldObj.spawnParticle(
                "portal",
                this.posX + (this.rand.nextDouble() - 0.5D) * this.width,
                this.posY + this.rand.nextDouble() * this.height - 0.25D,
                this.posZ + (this.rand.nextDouble() - 0.5D) * this.width,
                (this.rand.nextDouble() - 0.5D) * 2.0D,
                -this.rand.nextDouble(),
                (this.rand.nextDouble() - 0.5D) * 2.0D);
        }
    }

    // PORT: upstream event/maid/MaidFarmlandTrample — 1.7.10 has no cancellable farmland trample event.
    @Override
    protected void updateFallState(double distanceFallenThisTick, boolean onGround) {
        if (!onGround || this.fallDistance <= 0.0F) {
            super.updateFallState(distanceFallenThisTick, onGround);
            return;
        }
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY - 0.20000000298023224D - this.yOffset);
        int z = MathHelper.floor_double(this.posZ);
        Block landedBlock = this.worldObj.getBlock(x, y, z);
        if (landedBlock.getMaterial() == Material.air) {
            Block below = this.worldObj.getBlock(x, y - 1, z);
            int renderType = below.getRenderType();
            if (renderType == 11 || renderType == 32 || renderType == 21) {
                landedBlock = below;
            }
        }
        if (landedBlock != Blocks.farmland) {
            super.updateFallState(distanceFallenThisTick, onGround);
            return;
        }
        if (!isInWater()) {
            handleWaterMovement();
        }
        if (!this.worldObj.isRemote && this.fallDistance > 3.0F) {
            this.worldObj.playAuxSFX(2006, x, y, z, MathHelper.ceiling_float_int(this.fallDistance - 3.0F));
        }
        fall(this.fallDistance);
        this.fallDistance = 0.0F;
    }

    /** Supplies combat movement for the current tick, after the vanilla move helper has run. */
    public void setCombatStrafe(float forward, float sideways) {
        this.combatStrafeForward = forward;
        this.combatStrafeSideways = sideways;
    }

    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.combatStrafeSideways != 0.0F || this.combatStrafeForward != 0.0F) {
            this.rotationYaw = this.rotationYawHead;
            setAIMoveSpeed(
                (float) (0.25D * getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue()));
            setMoveForward(0.0F);
            strafe = this.combatStrafeSideways;
            forward = this.combatStrafeForward;
            setCombatStrafe(0.0F, 0.0F);
        }
        super.moveEntityWithHeading(strafe, forward);
    }

    private void tickMealParticles() {
        if (this.workMealHeartDelay > 0 && --this.workMealHeartDelay == 0
            && this.worldObj instanceof WorldServer server) {
            server.func_147487_a("heart", this.posX, this.posY + 1.0D, this.posZ, 8, 0.3D, 0.4D, 0.3D, 0.02D);
        }
    }

    public boolean isMaidSwimming() {
        return hasFlag(FLAG_SWIMMING);
    }

    public float getSwimAmount(float partialTicks) {
        return this.previousSwimAmount + (this.swimAmount - this.previousSwimAmount) * partialTicks;
    }

    /** Called by the server's swimming and breathing goals before vanilla movement. */
    public void swimTowards(double x, double y, double z) {
        setAIMoveSpeed(0.0F);
        this.motionX = x;
        this.motionY = y;
        this.motionZ = z;
        if (isInWater()) {
            this.swimDirection = Vec3.createVectorHelper(x, y, z);
        }
    }

    // PORT: upstream MaidSwimManager. Sync the pose through DataWatcher using the 1.7.10 entity bounds.
    private void updateSwimmingPose() {
        Vec3 direction = this.swimDirection;
        boolean swimming = direction != null && !this.onGround && !isSitting() && this.ridingEntity == null;
        setMaidFlag(FLAG_SWIMMING, swimming);
        if (!swimming) {
            return;
        }
        double horizontal = Math.hypot(direction.xCoord, direction.zCoord);
        if (horizontal > 1.0E-4D) {
            float yaw = (float) Math.toDegrees(Math.atan2(direction.zCoord, direction.xCoord)) - 90.0F;
            this.rotationYaw = approachRotation(this.rotationYaw, yaw, 45.0F);
        }
        float pitch = (float) -Math.toDegrees(Math.atan2(direction.yCoord, horizontal));
        this.rotationPitch = pitch;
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
        if (suppressMaidVoice() || MaidBaubleHelper.canPreventDeath(this, this.lastDamageSource)) {
            return null;
        }
        return maidSound("ai", "death");
    }

    public EntityMaid(World world) {
        super(world);
        this.navigator = new MaidNavigate(this);
        setSize(0.6F, 1.8F);
        getNavigator().setAvoidsWater(true);

        tasks.addTask(0, new EntityAIMaidBreath(this));
        tasks.addTask(1, new EntityAISwimming(this) {

            @Override
            public boolean shouldExecute() {
                return getNavigator().noPath()
                    && (handleLavaMovement() || isInWater() && !isInsideOfMaterial(Material.water));
            }
        });
        // PORT: vanilla EntityAISit cannot be used here. Its private commanded
        // flag is write-only, it blocks follow through EntityAITasks.canUse,
        // and it cannot be toggled back off deterministically.
        tasks.addTask(2, new EntityAIMaidSit(this));
        // PORT: upstream PANIC activity (MaidRunAwayTask); the brain raises the
        // panic window, this AI only does the actual fleeing.
        tasks.addTask(2, new EntityAIMaidPanic(this));
        tasks.addTask(3, new EntityAIMaidReturnHome(this));
        tasks.addTask(3, new EntityAIMaidFollowOwnerVehicle(this));
        tasks.addTask(4, new EntityAIMaidBeg(this));
        tasks.addTask(5, new EntityAIMaidHome(this));
        tasks.addTask(6, this.edibleBlockAI);
        refreshTaskAI();
        // PORT: upstream MaidBrain#registerCoreGoals keeps pickup active in every task/activity.
        tasks.addTask(6, new EntityAIMaidBeg(this, true));
        tasks.addTask(6, new EntityAIMaidPickupItems(this));
        // PORT: upstream MaidFollowOwnerTask runs in CORE beside the active task.
        // Run after work goals and leave their scheduler state active while following.
        tasks.addTask(7, new EntityAIMaidFollowOwner(this));
        tasks.addTask(7, new EntityAIMaidAmbient(this, false));
        tasks.addTask(7, new EntityAIMaidAmbient(this, true));
    }

    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        IEntityLivingData result = super.onSpawnWithEgg(data);
        initializeSpawnModel();
        return result;
    }

    // PORT: upstream EntityMaid#finalizeSpawn — Smart Slab already owns initialization and must not run
    // EntityLiving#onSpawnWithEgg a second time (that adds unrelated random spawn attributes).
    public void initializeSpawnModel() {
        if (!this.worldObj.isRemote) {
            String modelId = MaidModelSpawnCatalog.randomModelId(this.rand);
            if (modelId != null) {
                setSkinId(modelId);
            }
        }
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        // PORT: upstream EntityMaid#createAttributes uses FOLLOW_RANGE for the 64-block path search.
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(64.0D);
        // 1.20 base 0.7 * follow speedModifier 0.5.
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
        // PORT: EntityCreature does not register attack damage; register it
        // before touching it or getEntityAttribute returns null.
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getAttributeMap().registerAttribute(MAID_SHOOT_COOLDOWN);
        getAttributeMap().registerAttribute(MAID_USE_ITEM_SPEED);
        getAttributeMap().registerAttribute(MAID_PICKUP_RANGE);
        getAttributeMap().registerAttribute(MAID_HUNGER);
        getAttributeMap().registerAttribute(MAID_PASSIVE_USE_SHIELD_TICK);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    /** PORT: upstream EntityMaid#mobInteract/tameMaid, with persistent UUID ownership. */
    @Override
    public boolean interact(EntityPlayer player) {
        return MaidInteraction.interact(this, player, () -> super.interact(player));
    }

    public static boolean isTemptationItem(ItemStack held) {
        return MaidInteraction.isTemptationItem(held);
    }

    boolean interactBackpack(EntityPlayer player) {
        return this.backpackInteraction.interact(player);
    }

    @Override
    public void setDead() {
        var index = com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.get(worldObj);
        if (index != null) {
            index.remove(getUniqueID());
        }
        super.setDead();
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
        var index = com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.get(worldObj);
        if (index != null && addedToChunk) {
            index.track(this);
        }
    }

    @Override
    public EntityAgeable createChild(EntityAgeable ageable) {
        return null;
    }

    // PORT: upstream EntityMaid#isFood — do not inherit EntityAnimal's wheat/love interaction.
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    // PORT: upstream EntityMaid#canBeLeashed — 1.7.10 checks the actual tameable owner in interactFirst.
    @Override
    public boolean allowLeashing() {
        return isTamed() && super.allowLeashing();
    }

    /**
     * PORT: upstream {@code EntityMaid#teleportToOwner} — ten random attempts
     * in a 7x3x7 box around the owner, rejecting positions closer than two
     * blocks horizontally and positions that cannot be stood on.
     */
    public boolean teleportToOwner(EntityLivingBase owner) {
        return teleportToOwner(owner, null);
    }

    /** A chunk filter may restrict rescue destinations to loaded, watched chunks. */
    public boolean teleportToOwner(EntityLivingBase owner, Predicate<ChunkCoordIntPair> destinationAllowed) {
        int ownerX = MathHelper.floor_double(owner.posX);
        int ownerY = MathHelper.floor_double(owner.posY);
        int ownerZ = MathHelper.floor_double(owner.posZ);
        for (int i = 0; i < 10; i++) {
            int x = ownerX + this.rand.nextInt(7) - 3;
            int y = ownerY + this.rand.nextInt(3) - 1;
            int z = ownerZ + this.rand.nextInt(7) - 3;
            if (destinationAllowed != null && !destinationAllowed.test(new ChunkCoordIntPair(x >> 4, z >> 4))) {
                continue;
            }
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
        if (!worldObj.blockExists(x, y, z) || !canTeleportTo(x, y, z)) {
            return false;
        }
        var destination = boundingBox.getOffsetBoundingBox(x + 0.5D - posX, y - posY, z + 0.5D - posZ);
        if (!worldObj.getCollidingBoundingBoxes(this, destination)
            .isEmpty()) return false;
        setLocationAndAngles(x + 0.5D, (double) y, z + 0.5D, this.rotationYaw, this.rotationPitch);
        getNavigator().clearPathEntity();
        setAttackTarget(null);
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
