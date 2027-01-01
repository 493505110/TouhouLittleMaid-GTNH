package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;

// PORT: upstream entity/item/EntityBox.java — the unopened box stores the summon in its stage.
public class EntityBox extends Entity {

    public static final int CLOSED = 0;
    public static final int OPEN = 1;
    public static final int COLLAPSED = 2;
    private static final int DATA_STAGE = 20;
    private static final int DATA_COLOR = 21;
    private static final int DATA_COLLAPSE_TICKS = 22;
    private static final int ANIMATION_TICKS = 60;
    private static final int CLEANUP_TICKS = 100;

    private int collapseTicks;
    private int clientStage = CLOSED;
    private int clientCollapseTicks;
    private int previousClientCollapseTicks;

    public EntityBox(World world) {
        super(world);
        setSize(2.0F, 2.0F);
        this.preventEntitySpawning = true;
        if (!world.isRemote) {
            this.dataWatcher.updateObject(DATA_COLOR, (byte) Math.max(1, this.rand.nextInt(8)));
        }
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_STAGE, (byte) CLOSED);
        this.dataWatcher.addObject(DATA_COLOR, (byte) 0);
        this.dataWatcher.addObject(DATA_COLLAPSE_TICKS, 0);
    }

    public int getStage() {
        return this.dataWatcher.getWatchableObjectByte(DATA_STAGE);
    }

    public int getColorIndex() {
        return this.dataWatcher.getWatchableObjectByte(DATA_COLOR);
    }

    /** PORT: synchronized tick age for late tracking, reset on reload like upstream thirdStageTicks. */
    public float getCollapseProgress(float partialTicks) {
        if (getStage() != COLLAPSED) {
            return 0;
        }
        float age = this.collapseTicks + partialTicks;
        if (this.worldObj.isRemote) {
            age = this.dataWatcher.getWatchableObjectInt(DATA_COLLAPSE_TICKS);
            if (this.clientStage == COLLAPSED) {
                age = Math.max(
                    age,
                    this.previousClientCollapseTicks
                        + (this.clientCollapseTicks - this.previousClientCollapseTicks) * partialTicks);
            }
        }
        return MathHelper.clamp_float(age / ANIMATION_TICKS, 0, 1);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            this.previousClientCollapseTicks = this.clientCollapseTicks;
            int stage = getStage();
            if (stage == COLLAPSED) {
                int syncedAge = this.dataWatcher.getWatchableObjectInt(DATA_COLLAPSE_TICKS);
                if (this.clientStage != COLLAPSED) {
                    this.previousClientCollapseTicks = this.clientCollapseTicks = syncedAge;
                } else {
                    this.clientCollapseTicks = Math.max(this.clientCollapseTicks + 1, syncedAge);
                }
            } else {
                this.previousClientCollapseTicks = this.clientCollapseTicks = 0;
            }
            this.clientStage = stage;
            return;
        }
        if (!onGround) {
            moveEntity(motionX, motionY - 0.1D, motionZ);
        }
        if (getStage() == COLLAPSED) {
            this.dataWatcher.updateObject(DATA_COLLAPSE_TICKS, ++this.collapseTicks);
            if (this.collapseTicks > CLEANUP_TICKS) {
                disappear();
            }
        }
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (this.worldObj.isRemote || this.isDead) {
            return true;
        }
        switch (getStage()) {
            case CLOSED:
                if (releaseMaid()) {
                    setStage(OPEN);
                    playSound(InitSounds.BOX_OPEN, 3.0F, 1.0F);
                }
                break;
            case OPEN:
                setStage(COLLAPSED);
                playSound(InitSounds.BOX_OPEN, 3.0F, 1.0F);
                break;
            case COLLAPSED:
                playSound(InitSounds.BOX_OPEN, 3.0F, 2.0F);
                disappear();
                break;
            default:
                break;
        }
        return true;
    }

    private boolean releaseMaid() {
        EntityMaid maid = new EntityMaid(this.worldObj);
        maid.setPosition(this.posX, this.posY, this.posZ);
        // The port creates the passenger on opening. Ignore only this box, not other obstructions.
        for (AxisAlignedBB obstacle : worldObj.getCollidingBoundingBoxes(maid, maid.boundingBox)) {
            if (obstacle != boundingBox) {
                return false;
            }
        }
        return worldObj.spawnEntityInWorld(maid);
    }

    private void disappear() {
        if (this.isDead) {
            return;
        }
        setDead();
        if (this.worldObj instanceof WorldServer server) {
            server.func_147487_a("explode", this.posX, this.posY + 0.25D, this.posZ, 20, 1, 1, 1, 0.2D);
            // PORT: upstream loot_tables/entities/box.json — one paper on either cleanup path.
            dropItem(Items.paper, 1);
        }
    }

    private void setStage(int stage) {
        this.dataWatcher.updateObject(DATA_STAGE, (byte) stage);
        this.collapseTicks = 0;
        this.dataWatcher.updateObject(DATA_COLLAPSE_TICKS, 0);
    }

    @Override
    public AxisAlignedBB getBoundingBox() {
        return isDead ? null : boundingBox;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        setStage(MathHelper.clamp_int(tag.getInteger("OpenStage"), CLOSED, COLLAPSED));
        if (tag.hasKey("TextureIndex")) {
            dataWatcher.updateObject(DATA_COLOR, (byte) MathHelper.clamp_int(tag.getInteger("TextureIndex"), 1, 7));
        } else if (tag.hasKey("Color")) {
            // Preserve legacy color zero and finish any already saved animation once.
            dataWatcher.updateObject(DATA_COLOR, (byte) MathHelper.clamp_int(tag.getInteger("Color"), 0, 7));
            collapseTicks = MathHelper.clamp_int(tag.getInteger("CollapseTicks"), 0, CLEANUP_TICKS);
            dataWatcher.updateObject(DATA_COLLAPSE_TICKS, collapseTicks);
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("OpenStage", getStage());
        tag.setInteger(getColorIndex() == 0 ? "Color" : "TextureIndex", getColorIndex());
    }
}
