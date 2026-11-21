package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.task.TaskBoardGames;

public abstract class TileEntityBoard extends TileEntity {

    private int facing;

    public abstract void syncToClients();

    public void playMoveSound() {
        playBoardSound(InitSounds.GOMOKU, 0.8F + worldObj.rand.nextFloat() * 0.4F);
    }

    public void playResetSound() {
        playBoardSound(InitSounds.GOMOKU_RESET, 1.0F);
    }

    private void playBoardSound(String name, float pitch) {
        if (!worldObj.isRemote) {
            worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, name, 1.0F, pitch);
        }
    }

    public void setFacingFromYaw(float yaw) {
        facing = -MathHelper.floor_double(yaw / 90.0F + 0.5D) & 3;
        markDirty();
    }

    public int getFacing() {
        return facing;
    }

    protected void writeFacing(NBTTagCompound nbt) {
        nbt.setByte("BoardFacing", (byte) facing);
    }

    protected void readFacing(NBTTagCompound nbt) {
        facing = nbt.getByte("BoardFacing") & 3;
    }

    public Vec3 localHit(double x, double z) {
        return switch (facing) {
            case 1 -> Vec3.createVectorHelper(-z, 0, x);
            case 2 -> Vec3.createVectorHelper(-x, 0, -z);
            case 3 -> Vec3.createVectorHelper(z, 0, -x);
            default -> Vec3.createVectorHelper(x, 0, z);
        };
    }

    public void inviteMaid(EntityPlayer player) {
        if (EntitySit.hasSeat(worldObj, xCoord, yCoord, zCoord, EntitySit.BOARD_GAME)) {
            return;
        }
        int dx = facing == 1 ? -2 : facing == 3 ? 2 : 0;
        int dz = facing == 0 ? -2 : facing == 2 ? 2 : 0;
        int seatX = xCoord + dx;
        int seatZ = zCoord + dz;
        if (!worldObj.blockExists(seatX, yCoord, seatZ) || !worldObj.isAirBlock(seatX, yCoord, seatZ)
            || !worldObj.isAirBlock(seatX, yCoord + 1, seatZ)) {
            return;
        }
        AxisAlignedBB room = AxisAlignedBB.getBoundingBox(seatX, yCoord, seatZ, seatX + 1, yCoord + 2, seatZ + 1);
        if (!worldObj.checkNoEntityCollision(room)) {
            return;
        }
        EntityMaid nearest = null;
        double bestDistance = 9.0D;
        for (Object entry : worldObj.getEntitiesWithinAABB(EntityMaid.class, room.expand(3, 1, 3))) {
            EntityMaid maid = (EntityMaid) entry;
            double distance = maid.getDistanceSq(seatX + 0.5D, yCoord, seatZ + 0.5D);
            if (distance < bestDistance && maid.isEntityAlive()
                && maid.isOwnedBy(player)
                && maid.ridingEntity == null
                && !maid.isSitting()
                && maid.getAttackTarget() == null) {
                nearest = maid;
                bestDistance = distance;
            }
        }
        if (nearest == null) {
            return;
        }
        trySeatMaid(nearest);
    }

    public Vec3 getMaidSeatPosition() {
        int dx = facing == 1 ? -2 : facing == 3 ? 2 : 0;
        int dz = facing == 0 ? -2 : facing == 2 ? 2 : 0;
        return Vec3.createVectorHelper(xCoord + dx + 0.5D, yCoord, zCoord + dz + 0.5D);
    }

    public boolean trySeatMaid(EntityMaid maid) {
        Vec3 position = getMaidSeatPosition();
        int seatX = MathHelper.floor_double(position.xCoord);
        int seatZ = MathHelper.floor_double(position.zCoord);
        AxisAlignedBB room = AxisAlignedBB.getBoundingBox(seatX, yCoord, seatZ, seatX + 1, yCoord + 2, seatZ + 1);
        if (worldObj.isRemote || !maid.isEntityAlive()
            || !maid.isTamed()
            || maid.isSitting()
            || maid.ridingEntity != null
            || !TaskBoardGames.ID.equals(maid.getTaskId())
            || maid.getBrain()
                .getActivity() != MaidActivity.WORK
            || !maid.isWithinHomeDistance(seatX, yCoord, seatZ)
            || maid.getDistanceSq(position.xCoord, position.yCoord, position.zCoord) > 9.0D
            || EntitySit.hasSeat(worldObj, xCoord, yCoord, zCoord, EntitySit.BOARD_GAME)
            || !worldObj.blockExists(seatX, yCoord, seatZ)
            || !worldObj.isAirBlock(seatX, yCoord, seatZ)
            || !worldObj.isAirBlock(seatX, yCoord + 1, seatZ)
            || !worldObj.checkNoEntityCollision(room, maid)) {
            return false;
        }
        EntitySit seat = new EntitySit(
            worldObj,
            seatX + 0.5D,
            yCoord + 0.25D,
            seatZ + 0.5D,
            EntitySit.BOARD_GAME,
            xCoord,
            yCoord,
            zCoord);
        seat.rotationYaw = -facing * 90.0F;
        if (worldObj.spawnEntityInWorld(seat)) {
            maid.getNavigator()
                .clearPathEntity();
            maid.mountEntity(seat);
            return true;
        }
        return false;
    }
}
