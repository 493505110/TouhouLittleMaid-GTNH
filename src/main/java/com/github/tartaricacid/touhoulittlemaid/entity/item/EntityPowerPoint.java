package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S0DPacketCollectItem;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.init.PowerAchievements;

/**
 * PORT: upstream {@code entity/item/EntityPowerPoint}. A floating power orb
 * that drifts towards the nearest player and is absorbed on contact; excess
 * power is converted to experience at the upstream 4:1 ratio. The value is
 * synced through a 1.7.10 data watcher instead of additional spawn data.
 */
public class EntityPowerPoint extends Entity {

    private static final int DATA_VALUE = 20;
    private static final int MAX_AGE = 6000;
    private static final String HEALTH_TAG = "Health";
    private static final String AGE_TAG = "Age";
    private static final String VALUE_TAG = "Value";

    private int health = 5;
    private int age;
    /** PORT: upstream EntityPowerPoint#throwTime delays collection without hiding candidates. */
    public int throwTime;
    // PORT: upstream EntityPowerPoint hides Entity#tickCount and advances it after followingMovement.
    private int followClock;
    private int followingTicks;
    private EntityPlayer followingPlayer;

    public EntityPowerPoint(World world) {
        super(world);
        setSize(0.5F, 0.5F);
    }

    public EntityPowerPoint(World world, double x, double y, double z, int value) {
        this(world);
        setPosition(x, y, z);
        this.rotationYaw = (float) (this.rand.nextDouble() * 360.0D);
        this.motionX = (this.rand.nextDouble() * 0.2D - 0.1D) * 2.0D;
        this.motionY = this.rand.nextDouble() * 0.2D * 2.0D;
        this.motionZ = (this.rand.nextDouble() * 0.2D - 0.1D) * 2.0D;
        setValue(value);
    }

    public static int getPowerValue(int powerValue) {
        if (powerValue >= 485) {
            return 485;
        } else if (powerValue >= 385) {
            return 385;
        } else if (powerValue >= 285) {
            return 285;
        } else if (powerValue >= 185) {
            return 185;
        } else if (powerValue >= 89) {
            return 89;
        } else if (powerValue >= 36) {
            return 34;
        } else if (powerValue >= 17) {
            return 13;
        } else if (powerValue >= 7) {
            return 7;
        } else if (powerValue >= 5) {
            return 5;
        } else {
            return powerValue >= 3 ? 3 : 1;
        }
    }

    public static void scatter(World world, double x, double y, double z, int total) {
        while (total > 0) {
            int value = getPowerValue(total);
            world.spawnEntityInWorld(new EntityPowerPoint(world, x, y, z, value));
            total -= value;
        }
    }

    /** 4P = 1 XP, as upstream. */
    public static int transPowerValueToXpValue(int powerValue) {
        return powerValue / 4;
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_VALUE, 0);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.throwTime > 0) {
            --this.throwTime;
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        if (this.isInsideOfMaterial(Material.water)) {
            this.motionY = Math.min(this.motionY + 0.0005D, 0.06D);
            this.motionX *= 0.99D;
            this.motionZ *= 0.99D;
        } else {
            this.motionY -= 0.03D;
        }
        if (this.handleLavaMovement()) {
            this.motionX = (this.rand.nextDouble() - this.rand.nextDouble()) * 0.2D;
            this.motionY = 0.2D;
            this.motionZ = (this.rand.nextDouble() - this.rand.nextDouble()) * 0.2D;
            playSound("random.fizz", 0.4F, 2.0F + this.rand.nextFloat() * 0.4F);
        }
        this.noClip = func_145771_j(this.posX, (this.boundingBox.minY + this.boundingBox.maxY) / 2.0D, this.posZ);

        followNearestPlayer();
        moveEntity(this.motionX, this.motionY, this.motionZ);

        double friction = 0.98D;
        if (this.onGround) {
            friction *= this.worldObj.getBlock((int) this.posX, (int) (this.posY - 1.0D), (int) this.posZ).slipperiness;
        }
        this.motionX *= friction;
        this.motionY *= 0.98D;
        this.motionZ *= friction;
        if (this.onGround) {
            this.motionY *= -0.9D;
        }

        ++this.followClock;
        ++this.age;
        if (this.age >= MAX_AGE) {
            setDead();
        }
    }

    private void followNearestPlayer() {
        if (this.followingTicks < this.followClock - 20 + this.getEntityId() % 100) {
            if (this.followingPlayer == null || this.followingPlayer.getDistanceSqToEntity(this) > 64.0D) {
                this.followingPlayer = this.worldObj.getClosestPlayerToEntity(this, 8.0D);
            }
            this.followingTicks = this.followClock;
        }
        EntityPlayer player = this.followingPlayer;
        if (player == null) {
            return;
        }
        double dx = player.posX - this.posX;
        double dy = player.posY + player.getEyeHeight() / 2.0D - this.posY;
        double dz = player.posZ - this.posZ;
        double length = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
        if (length >= 0.0001D && length < 8.0D) {
            double factor = 1.0D - length / 8.0D;
            this.motionX += dx / length * factor * factor * 0.1D;
            this.motionY += dy / length * factor * factor * 0.1D;
            this.motionZ += dz / length * factor * factor * 0.1D;
        }
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        // PORT: upstream also waits for throwTime; xpCooldown is the 1.7.10 takeXpDelay equivalent.
        if (this.worldObj.isRemote || this.isDead || this.throwTime != 0 || player.xpCooldown != 0) {
            return;
        }
        int value = getValue();
        if (value > 0) {
            float power = PowerCapability.get(player);
            float add = value / 100.0F;
            if (power + add > PowerCapability.MAX_POWER) {
                PowerCapability.set(player, PowerCapability.MAX_POWER);
                // Upstream computes the XP after capping Power, so it uses the full orb value.
                player.addExperience(transPowerValueToXpValue(value));
            } else {
                PowerCapability.add(player, add);
            }
        }
        player.xpCooldown = 2;
        collect(player);
        if (player instanceof EntityPlayerMP serverPlayer) {
            PowerAchievements.onPickup(serverPlayer);
        }
    }

    public void collect(Entity collector) {
        if (this.worldObj instanceof WorldServer server && !this.isDead) {
            server.getEntityTracker()
                .func_151247_a(this, new S0DPacketCollectItem(this.getEntityId(), collector.getEntityId()));
            setDead();
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote || this.isDead || this.isEntityInvulnerable()) {
            return false;
        }
        this.health = (int) (this.health - amount);
        if (this.health <= 0) {
            setDead();
        }
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.health = tag.getShort(HEALTH_TAG);
        this.age = tag.getShort(AGE_TAG);
        setValue(tag.getShort(VALUE_TAG));
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setShort(HEALTH_TAG, (short) this.health);
        tag.setShort(AGE_TAG, (short) this.age);
        tag.setShort(VALUE_TAG, (short) getValue());
    }

    public int getValue() {
        return this.dataWatcher.getWatchableObjectInt(DATA_VALUE);
    }

    public void setValue(int value) {
        this.dataWatcher.updateObject(DATA_VALUE, value);
    }

    /** Upstream {@code getIcon}: index 0-10 into the 4x3 sprite sheet. */
    public int getIcon() {
        int value = getValue();
        if (value >= 485) {
            return 10;
        } else if (value >= 385) {
            return 9;
        } else if (value >= 285) {
            return 8;
        } else if (value >= 185) {
            return 7;
        } else if (value >= 89) {
            return 6;
        } else if (value >= 36) {
            return 5;
        } else if (value >= 17) {
            return 4;
        } else if (value >= 7) {
            return 3;
        } else if (value >= 5) {
            return 2;
        } else {
            return value >= 3 ? 1 : 0;
        }
    }
}
