package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.effect.EntityLightningBolt;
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
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemSoup;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;
import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAttackEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDamageEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidFavorabilityLevelChangeEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidHurtTarget;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPlaySoundEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTamedEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTypeNameEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBeg;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBreath;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwnerVehicle;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHealSelf;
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
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidFoodEffects;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ItemOwnerConversionTool;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskDataMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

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
public class EntityMaid extends EntityTameable implements IMaid {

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
    private static final int BACKPACK_COOLDOWN_TICKS = 20;
    private static final String BACKPACK_ITEM_READY = "TLMBackpackItemReady";
    private static final String BACKPACK_SHEARS_READY_PREFIX = "TLMBackpackShearsReady.";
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
    private static final int NEW_ITEM_USE = Integer.MIN_VALUE;
    private static final int MAX_ITEM_USE_DURATION = Integer.MAX_VALUE >>> 2;
    private static final int DATA_CHAT_BUBBLE = 30;
    private static final int DATA_BACK_ITEM = 31;
    private static final byte STATUS_HEARTS = 7;
    private static final byte STATUS_SWING_MAIN = 60;
    private static final byte STATUS_SWING_OFF = 61;
    private static final byte STATUS_GAME_WIN = 62;
    private static final byte STATUS_GAME_LOST = 63;
    private static final byte STATUS_GAME_RESET = 64;
    private static final byte STATUS_HEAL_MEAL_PARTICLES = 65;
    private int swingingHand = MaidInventory.MAIN_HAND;
    private byte gameStatue;
    private ItemStack itemInUse;
    private IMaidMeal mealInUse;
    private int itemUseStartDuration;
    private int itemUseSequence;
    private boolean continuousItemUse;
    private final MaidShield shield = new MaidShield(this);
    private int workMealHeartDelay;
    private int healMealParticleDelay;
    private int clientTicksUsingItem;
    private int clientItemUseMarker;
    private int gomokuWinCount;
    public static final String FURNACE_BACKPACK_NBT = "MaidBackpackFurnace";
    public static final String TANK_BACKPACK_NBT = "MaidBackpackTank";
    private final BackpackFurnace backpackFurnace = new BackpackFurnace();
    private final BackpackTank backpackTank = new BackpackTank();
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
    private int backpackDelay;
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
    private MaidAnimatable animatable;
    private List<IMaidTask.WorkGoal> workGoals = List.of();
    private boolean taskAIRegistered;
    private boolean resolvingTypeName;
    /** Remaining ticks of the PANIC activity; see {@link MaidBrain}. */
    private int panicTicks;
    /** Set only while {@link #attackEntityFrom} runs, so {@code getHurtSound} can see it. */
    private DamageSource lastDamageSource;
    private int playerHurtSoundCooldown;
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
            return event.getTypeName() == null ? super.getCommandSenderName()
                : event.getTypeName()
                    .getUnformattedText();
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
        return this.dataWatcher.getWatchableObjectString(DATA_SKIN);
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
                if (level < previousLevel && previousLevel >= 2) {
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
        if (!this.worldObj.isRemote && isEntityAlive() && !isStruckByLightning()) {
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
        float total = mealNutrition(meal, food);
        int points = Math.round(total) / PICNIC_NUTRITION_PER_POINT;
        if (getRNG().nextInt(PICNIC_NUTRITION_PER_POINT) < total - points * PICNIC_NUTRITION_PER_POINT) {
            points++;
        }
        recordPicnicMeal(points);
    }

    public void recordPicnicMeal(int points) {
        applyTimedFavorability("HomeMeal", points, PICNIC_MEAL_COOLDOWN);
        MaidAchievements.MAID_PICNIC_EAT.award(getOwner());
    }

    public void consumeDefaultHomeMeal(ItemStack meal, ItemFood food) {
        heal(food.func_150905_g(meal));
        MaidFoodEffects.apply(this, meal);
        if (this.ridingEntity instanceof EntitySit seat && EntitySit.HOME_MEAL.equals(seat.getJoyType())) {
            recordPicnicMeal(meal, food);
        }
        MinecraftForge.EVENT_BUS.post(new MaidAfterEatEvent(this, meal.copy()));
        playSound("random.eat", 0.6F, 1.0F);
        returnUseContainer(meal, food instanceof ItemSoup ? Items.bowl : null);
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
        this.dataWatcher.updateObject(DATA_SCHEDULE, (byte) schedule.ordinal());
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
        setHomeMode((flags & FLAG_HOME) != 0);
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
                nearest = Math.min(nearest, getDistanceSq(point[0], point[1], point[2]));
            }
        }
        return nearest > 32 * 32 ? "message.touhou_little_maid.check_schedule_pos.too_far" : null;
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
            setLocationAndAngles(x + 0.5D, y, z + 0.5D, rotationYaw, rotationPitch);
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
        return isTamed() && isEntityAlive()
            && isPickupEnabled()
            && getPickupType().canPickItem()
            && item != null
            && !item.isDead
            && item.delayBeforeCanPickup <= 0
            && item.getEntityItem() != null
            && item.getEntityItem().stackSize > 0
            && this.maidInventory.canInsert(item.getEntityItem());
    }

    /** PORT: upstream EntityMaid#pickupItem; inventory insertion returns a copy of the remainder. */
    public boolean pickupItem(EntityItem item) {
        if (this.worldObj.isRemote || !canPickupItem(item)) {
            return false;
        }
        MaidPickupEvent.ItemResultPre event = new MaidPickupEvent.ItemResultPre(this, item, false);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return event.isCanPickup();
        }
        ItemStack original = item.getEntityItem()
            .copy();
        ItemStack remaining = this.maidInventory.addItemStackToInventory(item.getEntityItem());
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
        MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.ItemResultPost(this, pickedUpStack));
        tryPlayMaidPickupSound();
        return true;
    }

    public boolean canPickupExperience(EntityXPOrb orb) {
        return isTamed() && isEntityAlive()
            && isPickupEnabled()
            && getPickupType().canPickXp()
            && orb != null
            && !orb.isDead
            && orb.xpOrbAge > 2
            && orb.xpValue > 0;
    }

    public boolean pickupExperience(EntityXPOrb orb) {
        if (this.worldObj.isRemote || !canPickupExperience(orb)) {
            return false;
        }
        if (MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.ExperienceResult(this, orb, false))) {
            return false;
        }
        onItemPickup(orb, 1);
        setExperience(getExperience() + orb.xpValue);
        orb.setDead();
        tryPlayMaidPickupSound();
        return true;
    }

    public boolean canPickupArrow(EntityArrow arrow) {
        return isTamed() && isEntityAlive()
            && isPickupEnabled()
            && getPickupType().canPickItem()
            && arrow != null
            && !arrow.isDead
            && arrow.arrowShake <= 0
            && arrow.canBePickedUp == 1
            && this.maidInventory.canInsert(new ItemStack(Items.arrow));
    }

    public boolean pickupArrow(EntityArrow arrow) {
        if (this.worldObj.isRemote || !canPickupArrow(arrow)) {
            return false;
        }
        MaidPickupEvent.ArrowResult event = new MaidPickupEvent.ArrowResult(this, arrow, false);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return event.isCanPickup();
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
        if (this.worldObj.isRemote || !canPickupPowerPoint(point)) {
            return;
        }
        if (MinecraftForge.EVENT_BUS.post(new MaidPickupEvent.PowerPointResult(this, point, false))) {
            return;
        }
        setExperience(getExperience() + EntityPowerPoint.transPowerValueToXpValue(point.getValue()));
        point.collect(this);
        tryPlayMaidPickupSound();
    }

    private void tryPlayMaidPickupSound() {
        if (!suppressMaidVoice() && --this.pickupsUntilVoice == 0) {
            this.pickupsUntilVoice = 5;
            playSound(maidSound("ai", "item_get"), 1.0F, 1.0F);
        }
    }

    /** PORT: upstream EntityMaid#pushEntities collects nearby items independently of the selected task. */
    private void pickupNearbyItems() {
        if (!isTamed() || !isEntityAlive() || !isPickupEnabled()) {
            return;
        }
        double range = getEntityAttribute(MAID_PICKUP_RANGE).getAttributeValue();
        AxisAlignedBB pickupBox = this.boundingBox.expand(range, range, range);
        boolean scanLoadedEntities = range > MAX_LOCAL_PICKUP_QUERY_RANGE;
        if (getPickupType().canPickItem()) {
            List<EntityItem> items = findNearbyPickups(EntityItem.class, pickupBox, scanLoadedEntities);
            for (EntityItem item : items) {
                pickupItem(item);
            }
        }
        if (getPickupType().canPickXp()) {
            List<EntityXPOrb> experienceOrbs = findNearbyPickups(EntityXPOrb.class, pickupBox, scanLoadedEntities);
            for (EntityXPOrb orb : experienceOrbs) {
                pickupExperience(orb);
            }
            List<EntityPowerPoint> points = findNearbyPickups(EntityPowerPoint.class, pickupBox, scanLoadedEntities);
            for (EntityPowerPoint point : points) {
                pickupPowerPoint(point);
            }
        }
        if (getPickupType().canPickItem()) {
            List<EntityArrow> arrows = findNearbyPickups(EntityArrow.class, pickupBox, scanLoadedEntities);
            for (EntityArrow arrow : arrows) {
                pickupArrow(arrow);
            }
        }
    }

    private <T extends Entity> List<T> findNearbyPickups(Class<T> type, AxisAlignedBB bounds,
        boolean scanLoadedEntities) {
        if (!scanLoadedEntities) {
            return this.worldObj.getEntitiesWithinAABB(type, bounds);
        }
        // 1.7.10 searches every chunk coordinate covered by the box, even when no chunk is loaded there.
        List<T> matches = new ArrayList<>();
        for (Entity entity : this.worldObj.loadedEntityList) {
            if (type.isInstance(entity) && bounds.intersectsWith(entity.boundingBox)) {
                matches.add(type.cast(entity));
            }
        }
        return matches;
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

    private void dismountByOwner() {
        // 1.7.10 mountEntity has no 1.20 boarding cooldown.
        this.nextBoardingTick = worldObj.getTotalWorldTime() + 60L;
        mountEntity(null);
    }

    /** PORT: upstream {@code isOwnedBy}; 1.7.10 exposes the mapped owner check. */
    public boolean isOwnedBy(net.minecraft.entity.EntityLivingBase player) {
        return func_152114_e(player);
    }

    public void openMaidGui(EntityPlayer player) {
        player.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.MAIN, worldObj, getEntityId(), 0, 0);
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
        this.dataWatcher.updateObject(DATA_BACKPACK, id == null ? "" : id);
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

    private void syncBackpackFluid() {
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
            int count = 7 + this.rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                double x = this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width;
                double y = this.posY + this.rand.nextDouble() * this.height;
                double z = this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width;
                this.worldObj.spawnParticle("mobSpell", x, y, z, 0.9D, 0.1D, 0.1D);
            }
        } else {
            super.handleHealthUpdate(status);
        }
    }

    public boolean isUsingItem() {
        return (this.dataWatcher.getWatchableObjectInt(DATA_ITEM_USE) & 3) != 0;
    }

    /** Tests the exact stack backing the server-side use action. */
    public boolean isUsingItem(ItemStack stack) {
        return stack != null && this.itemInUse == stack && isUsingItem();
    }

    /** PORT: the port represents sleeping with an EntitySit attached to a maid bed. */
    public boolean isSleeping() {
        return this.ridingEntity instanceof EntitySit seat && EntitySit.MAID_BED.equals(seat.getJoyType());
    }

    public int getUsedItemHand() {
        return (this.dataWatcher.getWatchableObjectInt(DATA_ITEM_USE) & 3) - 1;
    }

    public int getTicksUsingItem() {
        if (this.worldObj.isRemote) {
            return this.clientTicksUsingItem;
        }
        int state = this.dataWatcher.getWatchableObjectInt(DATA_ITEM_USE);
        return (state & 3) == 0 ? 0 : this.itemUseStartDuration - remainingUseTicks(state);
    }

    /** PORT: upstream startUsingItem. Player-only onEaten hooks cannot be called on a maid. */
    public void startUsingItem(int hand) {
        startUsingItem(hand, 0);
    }

    public void startWorkMeal(int hand) {
        startMeal(hand, MaidMealType.WORK_MEAL);
    }

    public void startMeal(int hand, MaidMealType mealType) {
        if (worldObj.isRemote || isUsingItem() || mealType == MaidMealType.HOME_MEAL) {
            return;
        }
        ItemStack meal = getItemInHand(hand);
        IMaidMeal rule = MaidMealManager.findMeal(mealType, this, meal, hand);
        if (rule == null) {
            return;
        }
        MaidBaubleHelper.onMaidEat(this, meal, mealType);
        if (getItemInHand(hand) != meal || meal.stackSize <= 0 || isUsingItem()) {
            return;
        }
        rule.onMaidEat(this, meal, hand);
        if (isUsingItem(meal) && getUsedItemHand() == hand) {
            this.mealInUse = rule;
        }
    }

    public void startDefaultMeal(int hand, MaidMealType mealType) {
        ItemStack meal = getItemInHand(hand);
        if (meal == null || !(meal.getItem() instanceof ItemFood food) || !startUsingItem(hand, 0)) {
            return;
        }
        float total = mealNutrition(meal, food);
        if (mealType == MaidMealType.HEAL_MEAL && getRNG().nextInt(HEAL_MEAL_NUTRITION) < total) {
            // PORT: upstream DefaultMaidHealSelfMeal applies the health change before consumption.
            heal(Math.max(1.0F, total / HEAL_MEAL_NUTRITION));
            this.healMealParticleDelay = meal.getMaxItemUseDuration();
        } else if (mealType == MaidMealType.WORK_MEAL) {
            int points = getRNG().nextInt(100) < total ? 0 : 1;
            applyTimedFavorability("WorkMeal", points, WORK_MEAL_COOLDOWN);
            if (points > 0) {
                this.workMealHeartDelay = meal.getMaxItemUseDuration();
            }
        }
    }

    /** Starts a synchronized item use action with at least the given duration. */
    public boolean startUsingItem(int hand, int minimumDuration) {
        return startItemUse(hand, minimumDuration, false);
    }

    /** Starts a ranged charge that waits for its goal to release the item. */
    public boolean startChargingItem(int hand, int minimumDuration) {
        return startItemUse(hand, minimumDuration, true);
    }

    /** Keeps a held item in use until the behavior lowers it or the stack is removed. */
    public boolean startHoldingItem(int hand) {
        return startItemUse(hand, 72_000, true);
    }

    private boolean startItemUse(int hand, int minimumDuration, boolean continuous) {
        ItemStack stack = getItemInHand(hand);
        if (this.worldObj.isRemote || isUsingItem() || stack == null || stack.stackSize <= 0) {
            return false;
        }
        int duration = Math.max(stack.getMaxItemUseDuration(), minimumDuration);
        if (duration > 0) {
            this.itemInUse = stack;
            this.itemUseStartDuration = Math.min(duration, MAX_ITEM_USE_DURATION);
            this.continuousItemUse = continuous;
            this.itemUseSequence ^= NEW_ITEM_USE;
            this.dataWatcher
                .updateObject(DATA_ITEM_USE, (this.itemUseStartDuration << 2) | this.itemUseSequence | (hand + 1));
            return true;
        }
        return false;
    }

    public void stopUsingItem() {
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_ITEM_USE, 0);
        }
        this.itemInUse = null;
        this.mealInUse = null;
        this.itemUseStartDuration = 0;
        this.continuousItemUse = false;
        this.clientTicksUsingItem = 0;
        this.clientItemUseMarker = 0;
    }

    private void tickUsingItem() {
        int state = this.dataWatcher.getWatchableObjectInt(DATA_ITEM_USE);
        if (this.worldObj.isRemote) {
            int marker = state & (NEW_ITEM_USE | 3);
            this.clientTicksUsingItem = marker == 0 ? 0
                : marker == this.clientItemUseMarker ? this.clientTicksUsingItem + 1 : 1;
            this.clientItemUseMarker = marker;
            return;
        }
        int hand = (state & 3) - 1;
        if (hand < 0) {
            return;
        }
        ItemStack stack = getItemInHand(hand);
        if (!isEntityAlive() || isSleeping() || stack == null || stack != this.itemInUse || stack.stackSize <= 0) {
            stopUsingItem();
            return;
        }
        // PORT: upstream updateUsingItem consumes the integer attribute value each server tick.
        int speed = (int) getEntityAttribute(MAID_USE_ITEM_SPEED).getAttributeValue();
        long remaining = (long) remainingUseTicks(state) - speed;
        if (remaining > 0 || this.continuousItemUse) {
            int bounded = (int) Math.clamp(remaining, 1L, MAX_ITEM_USE_DURATION);
            this.dataWatcher.updateObject(DATA_ITEM_USE, (bounded << 2) | (state & (NEW_ITEM_USE | 3)));
        } else {
            IMaidMeal meal = this.mealInUse;
            stopUsingItem();
            if (meal != null && (meal.onMaidFinishEating(this, stack, hand) || getItemInHand(hand) != stack
                || stack.stackSize <= 0)) {
                return;
            }
            if (stack.getItem() instanceof ItemFood food) {
                finishFood(hand, food);
            } else if (stack.getItem() instanceof ItemPotion potion && !ItemPotion.isSplash(stack.getItemDamage())) {
                finishPotion(hand, potion);
            }
        }
    }

    private static int remainingUseTicks(int state) {
        return (state >>> 2) & MAX_ITEM_USE_DURATION;
    }

    private void finishFood(int hand, ItemFood food) {
        ItemStack consumed = this.maidInventory.decrStackSize(hand, 1);
        MaidFoodEffects.apply(this, consumed);
        MinecraftForge.EVENT_BUS.post(new MaidAfterEatEvent(this, consumed.copy()));
        this.worldObj.playSoundAtEntity(this, "random.burp", 0.5F, 1.0F);
        returnUseContainer(consumed, food instanceof ItemSoup ? Items.bowl : null);
    }

    private void finishPotion(int hand, ItemPotion potion) {
        ItemStack consumed = this.maidInventory.decrStackSize(hand, 1);
        applyDrinkingPotion(consumed, potion);
        playSound("random.drink", 0.5F, 1.0F);
        returnUseContainer(consumed, Items.glass_bottle);
    }

    public void applyDrinkingPotion(ItemStack stack, ItemPotion potion) {
        List<PotionEffect> effects = potion.getEffects(stack);
        if (effects != null) {
            for (PotionEffect effect : effects) {
                Potion type = Potion.potionTypes[effect.getPotionID()];
                if (type != null) {
                    if (type.isInstant()) {
                        type.performEffect(this, effect.getAmplifier());
                    } else {
                        addPotionEffect(new PotionEffect(effect));
                    }
                }
            }
        }
    }

    private void returnUseContainer(ItemStack consumed, Item fallback) {
        ItemStack remainder = consumed.getItem()
            .getContainerItem(consumed);
        if (remainder == null) {
            Item configuredContainer = GeneralConfig.findConfiguredEatenReturnContainer(consumed);
            if (configuredContainer != null) {
                remainder = new ItemStack(configuredContainer);
            }
        }
        if (remainder == null && fallback != null) {
            remainder = new ItemStack(fallback);
        }
        if (remainder != null) {
            ItemStack excess = this.maidInventory.addItemStackToInventory(remainder);
            if (excess != null) {
                entityDropItem(excess, 0.0F);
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
        float damage = (float) getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
        boolean hit = target.attackEntityFrom(DamageSource.causeMobDamage(this), damage);
        if (!worldObj.isRemote) {
            ItemStack weapon = getHeldItem();
            if (hit && weapon != null && target instanceof EntityLivingBase living) {
                // PORT: upstream hurtEnemy is Item#hitEntity in 1.7.10.
                weapon.getItem()
                    .hitEntity(weapon, living, this);
                if (weapon.stackSize <= 0 && getHeldItem() == weapon) {
                    this.maidInventory.setInventorySlotContents(MaidInventory.MAIN_HAND, null);
                }
            }
            MinecraftForge.EVENT_BUS.post(new MaidHurtTarget.Post(this, target, hit));
        }
        if (getTask() instanceof IAttackTask attackTask && attackTask.hasExtraAttack(this, target)) {
            return attackTask.doExtraAttack(this, target) && hit;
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
        if (item instanceof ItemSword) {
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
        return (baseValue + additive + baseValue * addToBase) * multiplyTotal;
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
        this.taskData.readSaveData(tag);
        this.killRecord.read(tag);
        String saved = tag.getString(TASK_NBT);
        IMaidTask savedTask = MaidTaskManager.get(saved);
        this.dataWatcher.updateObject(DATA_TASK_ID, savedTask != null && savedTask.isAvailable() ? saved : TaskIdle.ID);
        this.dataWatcher.updateObject(DATA_FLAGS, tag.getByte(FLAGS_NBT) & SAVED_FLAGS);
        String skin = tag.getString(SKIN_NBT);
        if (!skin.isEmpty()) {
            this.dataWatcher.updateObject(DATA_SKIN, skin);
        }
        String soundPack = tag.getString(SOUND_PACK_NBT);
        if (MaidSoundPacks.isValidId(soundPack)) {
            this.dataWatcher.updateObject(DATA_SOUND_PACK, soundPack);
        }
        String backpack = tag.getString(BACKPACK_NBT);
        nextHomeMeal = worldObj.getTotalWorldTime() + Math.min(600L, Math.max(0L, tag.getLong(HOME_MEAL_NBT)));
        if (BackpackManager.find(backpack) != null) {
            this.dataWatcher.updateObject(DATA_BACKPACK, backpack);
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
    }

    private void readMaidInventory(NBTTagCompound tag) {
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
        dropMaidInventory();
    }

    private void restoreHealthAfterCancelledDeath() {
        if (getHealth() <= 0.0F) {
            setHealth(1.0F);
        }
    }

    @Override
    protected void dropEquipment(boolean recentlyHit, int looting) {
        // Equipment is collected with the rest of the maid inventory after death is accepted.
    }

    private void dropMaidInventory() {
        String ownerId = func_152113_b();
        if (isTamed() && ownerId != null && !ownerId.isEmpty()) {
            // PORT: upstream collects the maid inventory, backpack and film
            // in an EntityTombstone, including when the owner is offline.
            EntityTombstone tombstone = new EntityTombstone(this.worldObj, ownerId, this.posX, this.posY, this.posZ);
            tombstone.setMaidName(getCommandSenderName());
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                ItemStack stack = this.maidInventory.getStackInSlot(slot);
                if (stack != null) {
                    tombstone.insertItem(stack);
                    this.maidInventory.setInventorySlotContents(slot, null);
                }
            }
            collectBaubles(tombstone::insertItem);
            removeBackpack(tombstone::insertItem);
            tombstone.insertItem(ItemFilm.maidToFilm(this));
            if (MinecraftForge.EVENT_BUS.post(new MaidTombstoneEvent(this, tombstone))) {
                return;
            }
            if (!this.worldObj.spawnEntityInWorld(tombstone)) {
                // An earlier EntityJoinWorldEvent listener may already have indexed the rejected entity.
                tombstone.setDead();
                for (ItemStack stack : tombstone.getItems()) {
                    if (stack != null) {
                        entityDropItem(stack, 0.0F);
                    }
                }
            }
        } else {
            for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
                ItemStack stack = this.maidInventory.getStackInSlot(slot);
                if (stack != null) {
                    entityDropItem(stack, 0.0F);
                }
            }
            collectBaubles(stack -> entityDropItem(stack, 0.0F));
            removeBackpack(stack -> entityDropItem(stack, 0.0F));
            entityDropItem(ItemFilm.maidToFilm(this), 0.0F);
        }
    }

    private void collectBaubles(java.util.function.Consumer<ItemStack> collect) {
        for (int slot = 0; slot < this.baubleInventory.getSizeInventory(); slot++) {
            ItemStack stack = this.baubleInventory.getStackInSlotOnClosing(slot);
            if (stack != null) {
                collect.accept(stack);
            }
        }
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
     * {@code soundFrequency} times the global percentage on the client.
     * 1.7.10 broadcasts a resolved sound event at a position, so roll once
     * on the server while the source maid is still available.
     */
    @Override
    public void playSound(String name, float volume, float pitch) {
        if (name == null || (name.startsWith(TouhouLittleMaid.MOD_ID + ":maid.") && !this.worldObj.isRemote
            && (MaidBaubleHelper.isMuted(this) || !isSoundAllowed()))) {
            return;
        }
        super.playSound(name, volume, pitch);
    }

    private boolean suppressMaidVoice() {
        // 1.7.10 replays hurt/death sounds with the client health status packet.
        // Use the server voice so cancellation and sound frequency apply to every recipient.
        return this.worldObj.isRemote || MinecraftForge.EVENT_BUS.post(new MaidPlaySoundEvent(this))
            || MaidBaubleHelper.isMuted(this);
    }

    private boolean isSoundAllowed() {
        float frequency = getSoundFreq() * GeneralConfig.globalMaidSoundFrequency / 100.0F;
        return frequency >= 1.0F || this.rand.nextFloat() < frequency;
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
        if (suppressMaidVoice()) {
            return null;
        }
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
        this.lastDamageSource = source;
        boolean hurt;
        try {
            hurt = super.attackEntityFrom(source, amount);
        } finally {
            this.lastDamageSource = previousSource;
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
    }

    @Override
    public void onLivingUpdate() {
        this.swimDirection = null;
        setCombatStrafe(0.0F, 0.0F);
        updateHomeRestriction();
        this.brain.tick();
        super.onLivingUpdate();
        tickUsingItem();
        if (this.playerHurtSoundCooldown > 0) {
            --this.playerHurtSoundCooldown;
        }
        if (!this.worldObj.isRemote) {
            if (this.backpackDelay > 0) {
                --this.backpackDelay;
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
            pickupNearbyItems();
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
        if (this.healMealParticleDelay > 0 && --this.healMealParticleDelay == 0 && isEntityAlive()) {
            this.worldObj.setEntityState(this, STATUS_HEAL_MEAL_PARTICLES);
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

    @Override
    protected float getSoundVolume() {
        return 0.6F;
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
                return handleLavaMovement()
                    || isInWater() && !isInsideOfMaterial(Material.water) && getNavigator().noPath();
            }
        });
        // PORT: vanilla EntityAISit cannot be used here. Its private commanded
        // flag is write-only, it blocks follow through EntityAITasks.canUse,
        // and it cannot be toggled back off deterministically.
        tasks.addTask(2, new EntityAIMaidSit(this));
        // PORT: upstream PANIC activity (MaidRunAwayTask); the brain raises the
        // panic window, this AI only does the actual fleeing.
        tasks.addTask(2, new EntityAIMaidPanic(this));
        tasks.addTask(2, new EntityAIMaidHealSelf(this));
        tasks.addTask(3, new EntityAIMaidReturnHome(this));
        tasks.addTask(3, new EntityAIMaidFollowOwnerVehicle(this));
        // PORT: upstream registers MaidFollowOwnerTask in Activity.CORE, where
        // it runs alongside the task activity and is only suppressed by home
        // mode / sitting. Keep it always on instead of modelling follow as a
        // selectable task.
        tasks.addTask(4, new EntityAIMaidFollowOwner(this));
        tasks.addTask(4, new EntityAIMaidBeg(this));
        tasks.addTask(5, new EntityAIMaidHome(this));
        tasks.addTask(6, new EntityAIMaidEdible(this));
        refreshTaskAI();
        // PORT: upstream MaidBrain#registerCoreGoals keeps pickup active in every task/activity.
        tasks.addTask(6, new EntityAIMaidBeg(this, true));
        tasks.addTask(6, new EntityAIMaidPickupItems(this));
        tasks.addTask(7, new EntityAIMaidAmbient(this, false));
        tasks.addTask(7, new EntityAIMaidAmbient(this, true));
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
        if (player instanceof net.minecraftforge.common.util.FakePlayer) {
            return false;
        }
        // getOwner() only resolves players in this world; an offline owner still owns the maid.
        if (isTamed() && player.getUniqueID()
            .toString()
            .equals(func_152113_b())) {
            if (MinecraftForge.EVENT_BUS.post(new InteractMaidEvent(player, this, player.getHeldItem()))) {
                return true;
            }
            if (!worldObj.isRemote && handleBackpackInteraction(player)) {
                return true;
            }
            ItemStack held = player.getHeldItem();
            if (held != null && held.getItem() == Items.name_tag && held.hasDisplayName()) {
                // Let vanilla apply the name from an anvil-named tag.
                return false;
            }
            // PORT: upstream event/maid/DismountMaidEvent and SwitchSittingEvent run after item interactions.
            if (player.isSneaking()) {
                if (held != null && held.getItem() instanceof ItemKappaCompass) {
                    // Let EntityPlayer.interactWith fall through to the compass's schedule action.
                    return false;
                }
                if (ridingEntity != null || riddenByEntity != null) {
                    if (!worldObj.isRemote) {
                        if (ridingEntity != null) {
                            dismountByOwner();
                        }
                        if (riddenByEntity instanceof EntityMaid passenger) {
                            passenger.dismountByOwner();
                        } else if (riddenByEntity != null) {
                            riddenByEntity.mountEntity(null);
                        }
                    }
                    return true;
                }
                if (!worldObj.isRemote) {
                    setSitting(!isSitting());
                    if (isSitting()) {
                        getNavigator().clearPathEntity();
                        setAttackTarget(null);
                    }
                    playSound("random.pop", 0.2F, ((rand.nextFloat() - rand.nextFloat()) * 0.7F + 1.0F) * 2.0F);
                }
                return true;
            }
            if (!worldObj.isRemote) {
                openMaidGui(player);
                return true;
            }
        }
        if (worldObj.isRemote) {
            return super.interact(player);
        }
        ItemStack held = player.getHeldItem();
        boolean conversion = held != null && held.stackSize > 0 && held.getItem() instanceof ItemOwnerConversionTool;
        if ((!isTamed() && isTamingItem(held)) || conversion) {
            if (!MaidNumCapability.checkLimit(player)) {
                return false;
            }
            setMaidOwner(player);
            MinecraftForge.EVENT_BUS.post(new MaidTamedEvent(this, player, conversion));
            if (!player.capabilities.isCreativeMode) {
                --held.stackSize;
                if (held.stackSize == 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            MaidNumCapability.recordAcquisition(player);
            getNavigator().clearPathEntity();
            setAttackTarget(null);
            worldObj.setEntityState(this, STATUS_HEARTS);
            worldObj.playSoundAtEntity(player, maidSound("ai", "tamed"), 1.0F, 1.0F);
            MaidAchievements.TAMED_MAID.award(player);
            if (conversion) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.owner_conversion_tool.success"));
            }
            return true;
        }
        return super.interact(player);
    }

    public static boolean isTemptationItem(ItemStack held) {
        if (held == null || held.stackSize <= 0) {
            return false;
        }
        String name = GeneralConfig.maidTemptationItem;
        if (name.startsWith("#")) {
            String ore = name.substring(1);
            if (OreDictionary.doesOreNameExist(ore)) {
                int acceptedId = OreDictionary.getOreID(ore);
                for (int candidate : OreDictionary.getOreIDs(held)) {
                    if (candidate == acceptedId) {
                        return true;
                    }
                }
                return false;
            }
            return held.getItem() == Items.cake;
        }
        Object item = Item.itemRegistry.getObject(name);
        return held.getItem() == (item instanceof Item ? item : Items.cake);
    }

    private static boolean isTamingItem(ItemStack held) {
        if (held == null || held.stackSize <= 0) {
            return false;
        }
        if (held.getItem() == Items.cake) {
            return true;
        }
        String configured = GeneralConfig.maidTamedItem;
        boolean oreConfigured = configured.startsWith("#");
        for (int oreId : OreDictionary.getOreIDs(held)) {
            String name = OreDictionary.getOreName(oreId);
            if ("foodCake".equals(name) || oreConfigured && name.equals(configured.substring(1))) {
                return true;
            }
        }
        Object item = Item.itemRegistry.getObject(configured);
        return !oreConfigured && held.getItem() == (item instanceof Item ? item : Items.cake);
    }

    // PORT: upstream event/maid/HandleBackpackEvent — 1.7.10 has no player item cooldown tracker.
    private boolean handleBackpackInteraction(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held == null || held.stackSize <= 0 || this.backpackDelay > 0) {
            return false;
        }
        IMaidBackpack empty = BackpackManager.getEmptyBackpack();
        IMaidBackpack current = getMaidBackpackType();
        boolean shears = held.getItem() instanceof ItemShears;
        IMaidBackpack replacement = shears ? empty : BackpackManager.find(held);
        NBTTagCompound cooldowns = player.getEntityData();
        long now = worldObj.getTotalWorldTime();
        String cooldown = shears ? BACKPACK_SHEARS_READY_PREFIX + Item.itemRegistry.getNameForObject(held.getItem())
            : BACKPACK_ITEM_READY;
        if (replacement == null || replacement == current
            || (!shears && replacement == empty)
            || now < cooldowns.getLong(cooldown)) {
            return false;
        }
        this.backpackDelay = BACKPACK_COOLDOWN_TICKS;
        int firstOverflow = Math.max(MaidInventory.EQUIPMENT_SLOTS, replacement.getAvailableMaxContainerIndex());
        if (!collectBackpackSlots(this.maidInventory, firstOverflow, stack -> dropBackpackItem(this, stack, 0.0F))
            || !removeBackpack(
                stack -> giveToPlayer(player, stack),
                backpack -> backpack.onTakeOff(held, player, this))) {
            this.backpackDelay = 0;
            return true;
        }
        cooldowns.setLong(cooldown, now + BACKPACK_COOLDOWN_TICKS);
        if (shears) {
            held.damageItem(1, player);
        } else {
            equipBackpack(player, held, replacement);
        }
        playSound("mob.horse.leather", 0.5F, 1.0F);
        return true;
    }

    private void equipBackpack(EntityPlayer player, ItemStack held, IMaidBackpack backpack) {
        setMaidBackpackId(backpack.getId());
        if ("tank_backpack".equals(backpack.getId())) {
            backpackTank.readFromItem(held);
            syncBackpackFluid();
        }
        --held.stackSize;
        if (player.capabilities.isCreativeMode) {
            // Replacing the stack prevents EntityPlayer.interactWith from restoring its creative count.
            player.inventory
                .setInventorySlotContents(player.inventory.currentItem, held.stackSize == 0 ? null : held.copy());
        } else if (held.stackSize == 0) {
            player.destroyCurrentEquippedItem();
        }
        backpack.onPutOn(held, player, this);
        MaidAchievements.MAID_BACKPACK.award(player);
    }

    private void removeBackpack(Consumer<ItemStack> collect) {
        removeBackpack(stack -> {
            collect.accept(stack);
            return true;
        }, backpack -> {});
    }

    private boolean removeBackpack(Predicate<ItemStack> collect, Consumer<IMaidBackpack> onTakeOff) {
        IMaidBackpack current = getMaidBackpackType();
        if (current == null || current.getItem() == null) {
            return true;
        }
        ItemStack bag = new ItemStack(current.getItem());
        IInventory extraSlots = switch (current.getId()) {
            case "furnace_backpack" -> this.backpackFurnace;
            case "tank_backpack" -> this.backpackTank;
            default -> null;
        };
        if (extraSlots != null && !collectBackpackSlots(extraSlots, 0, collect)) {
            return false;
        }
        if (extraSlots == this.backpackTank) {
            this.backpackTank.writeToItem(bag);
        }
        if (!collect.test(bag)) {
            return false;
        }
        onTakeOff.accept(current);
        if (extraSlots == this.backpackFurnace) {
            this.backpackFurnace.resetProgress();
        } else if (extraSlots == this.backpackTank) {
            this.backpackTank.clearFluid();
            syncBackpackFluid();
        }
        setMaidBackpackId("");
        return true;
    }

    private static boolean collectBackpackSlots(IInventory inventory, int first, Predicate<ItemStack> collect) {
        for (int slot = first; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null) {
                if (stack.stackSize > 0 && !collect.test(stack)) {
                    return false;
                }
                inventory.setInventorySlotContents(slot, null);
            }
        }
        return true;
    }

    private static boolean giveToPlayer(EntityPlayer player, ItemStack stack) {
        // InventoryPlayer can discard the remainder when a creative player's inventory is full.
        if (!player.capabilities.isCreativeMode || player.inventory.getFirstEmptyStack() >= 0
            && stack.stackSize <= Math.min(stack.getMaxStackSize(), player.inventory.getInventoryStackLimit())) {
            player.inventory.addItemStackToInventory(stack);
        }
        return stack.stackSize <= 0 || dropBackpackItem(player, stack, 0.5F);
    }

    private static boolean dropBackpackItem(Entity source, ItemStack stack, float offsetY) {
        EntityItem drop = new EntityItem(
            source.worldObj,
            source.posX,
            source.posY + offsetY,
            source.posZ,
            stack.copy());
        drop.delayBeforeCanPickup = 10;
        return source.worldObj.spawnEntityInWorld(drop);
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
        return new EntityMaid(worldObj);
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
