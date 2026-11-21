package com.github.tartaricacid.touhoulittlemaid.entity.item;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;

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
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        // Fluid / gravity.
        if (this.handleWaterMovement()) {
            this.motionY = Math.min(this.motionY + 0.0005D, 0.06D);
            this.motionX *= 0.99D;
            this.motionZ *= 0.99D;
        } else {
            this.motionY -= 0.03D;
        }

        followNearestPlayer();
        moveEntity(this.motionX, this.motionY, this.motionZ);

        // 1.7.10 only calls onCollideWithPlayer for EntityItem; check players here.
        if (!this.worldObj.isRemote) {
            List<EntityPlayer> players = this.worldObj
                .getEntitiesWithinAABB(EntityPlayer.class, this.boundingBox.expand(0.5D, 0.5D, 0.5D));
            for (EntityPlayer player : players) {
                if (!player.isDead) {
                    onCollideWithPlayer(player);
                }
            }
        }

        // Ground friction / bounce.
        double friction = this.onGround ? 0.9D : 0.98D;
        this.motionX *= friction;
        this.motionY *= 0.98D;
        this.motionZ *= friction;
        if (this.onGround) {
            this.motionY *= -0.9D;
        }

        ++this.ticksExisted;
        ++this.age;
        if (this.age >= MAX_AGE) {
            setDead();
        }
    }

    private void followNearestPlayer() {
        if (this.ticksExisted - this.followingTicks >= 20 || this.followingPlayer == null
            || !this.followingPlayer.isEntityAlive()
            || this.followingPlayer.getDistanceSqToEntity(this) > 64.0D) {
            this.followingPlayer = this.worldObj.getClosestPlayerToEntity(this, 8.0D);
            this.followingTicks = this.ticksExisted;
        }
        EntityPlayer player = this.followingPlayer;
        if (player == null) {
            return;
        }
        double dx = player.posX - this.posX;
        double dy = player.posY + player.getEyeHeight() / 2.0D - this.posY;
        double dz = player.posZ - this.posZ;
        double length = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
        if (length > 0.1D && length < 8.0D) {
            double factor = 1.0D - length / 8.0D;
            this.motionX += dx / length * factor * factor * 0.1D;
            this.motionY += dy / length * factor * factor * 0.1D;
            this.motionZ += dz / length * factor * factor * 0.1D;
        }
    }

    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (this.worldObj.isRemote || this.isDead || player.xpCooldown > 0) {
            return;
        }
        float power = PowerCapability.get(player);
        float add = getValue() / 100.0F;
        if (power + add > PowerCapability.MAX_POWER) {
            PowerCapability.set(player, PowerCapability.MAX_POWER);
            int residual = getValue() - (int) ((PowerCapability.MAX_POWER - power) * 100.0F);
            if (residual > 0) {
                player.addExperience(transPowerValueToXpValue(residual));
            }
        } else {
            PowerCapability.add(player, add);
        }
        player.xpCooldown = 2;
        this.worldObj.playSoundAtEntity(
            player,
            "random.orb",
            0.1F,
            0.5F * ((this.rand.nextFloat() - this.rand.nextFloat()) * 0.7F + 1.8F));
        setDead();
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote || this.isDead) {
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
