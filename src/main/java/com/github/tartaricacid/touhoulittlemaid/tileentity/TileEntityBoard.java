package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiRequestMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.TaskBoardGames;

public abstract class TileEntityBoard extends TileEntity {

    private int facing;
    // Transient so a saved game awaiting a disconnected client can be resumed immediately.
    private long retryAfter;

    public boolean requestMove(EntityPlayer player, byte game, int wins, String position, boolean retry) {
        if (!(player instanceof EntityPlayerMP serverPlayer)) return false;
        long now = worldObj.getTotalWorldTime();
        if (retry && now < retryAfter) return false;
        retryAfter = now + 100;
        CommonProxy.NETWORK
            .sendTo(new BoardGameAiRequestMessage(game, xCoord, yCoord, zCoord, wins, position), serverPlayer);
        return true;
    }

    public void onMaidMove(boolean won) {
        EntitySit seat = EntitySit.findSeat(worldObj, xCoord, yCoord, zCoord, EntitySit.BOARD_GAME);
        if (seat != null && seat.riddenByEntity instanceof EntityMaid maid) {
            maid.swingHand(MaidInventory.MAIN_HAND);
            if (won) maid.markGameStatue(true);
        }
        playMoveSound();
    }

    public abstract void syncToClients();

    public void playMoveSound() {
        playMoveSound(xCoord, zCoord);
    }

    public void playMoveSound(int x, int z) {
        playBoardSound(x, z, InitSounds.GOMOKU, 0.8F + worldObj.rand.nextFloat() * 0.4F);
    }

    public void playResetSound() {
        playResetSound(xCoord, zCoord);
    }

    public void playResetSound(int x, int z) {
        playBoardSound(x, z, InitSounds.GOMOKU_RESET, 1.0F);
    }

    private void playBoardSound(int x, int z, String name, float pitch) {
        if (!worldObj.isRemote) {
            worldObj.playSoundEffect(x + 0.5D, yCoord + 0.5D, z + 0.5D, name, 1.0F, pitch);
        }
    }

    public void setFacingFromYaw(float yaw) {
        facing = placementFacing(MathHelper.floor_double(yaw / 90.0F + 0.5D)) & 3;
        markDirty();
    }

    protected int placementFacing(int yawQuarterTurns) {
        return yawQuarterTurns + 2; // White/red occupies local +Z, nearest the placer.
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
            case 1 -> Vec3.createVectorHelper(z, 0, -x);
            case 2 -> Vec3.createVectorHelper(-x, 0, -z);
            case 3 -> Vec3.createVectorHelper(-z, 0, x);
            default -> Vec3.createVectorHelper(x, 0, z);
        };
    }

    public boolean canPlay(EntityPlayer player) {
        EntitySit seat = EntitySit.findSeat(worldObj, xCoord, yCoord, zCoord, EntitySit.BOARD_GAME);
        if (seat == null || !(seat.riddenByEntity instanceof EntityMaid maid)
            || !maid.isEntityAlive()
            || maid.ridingEntity != seat) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.no_maid"));
            return false;
        }
        if (GeneralConfig.maidGomokuOwnerLimit && !maid.isOwnedBy(player)) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.not_owner"));
            return false;
        }
        return true;
    }

    // World sides in order: east, north, west, south.
    protected int maidSeatSide() {
        return (1 - facing) & 3; // Black occupies local -Z.
    }

    public Vec3 getMaidSeatPosition() {
        return seatPosition(maidSeatDistance());
    }

    protected double maidSeatDistance() {
        return 2.0D;
    }

    // The outer cell stays clear of the board even when the seat lies on its edge.
    public Vec3 getSeatClearanceCell() {
        return seatPosition(2.0D);
    }

    public boolean canReachBoard(EntityMaid maid) {
        return maid.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) < 4.0D;
    }

    private Vec3 seatPosition(double offset) {
        int side = maidSeatSide();
        double dx = side == 0 ? offset : side == 2 ? -offset : 0;
        double dz = side == 1 ? -offset : side == 3 ? offset : 0;
        return Vec3.createVectorHelper(xCoord + dx + 0.5D, yCoord + 0.1D, zCoord + dz + 0.5D);
    }

    public boolean trySeatMaid(EntityMaid maid) {
        Vec3 position = getMaidSeatPosition();
        Vec3 cell = getSeatClearanceCell();
        int seatX = MathHelper.floor_double(cell.xCoord);
        int seatZ = MathHelper.floor_double(cell.zCoord);
        AxisAlignedBB room = AxisAlignedBB.getBoundingBox(
            position.xCoord - 0.5D,
            yCoord,
            position.zCoord - 0.5D,
            position.xCoord + 0.5D,
            yCoord + 2,
            position.zCoord + 0.5D);
        if (worldObj.isRemote || !maid.isEntityAlive()
            || !maid.isTamed()
            || maid.isSitting()
            || maid.isBoardingOnCooldown()
            || maid.ridingEntity != null
            || !TaskBoardGames.ID.equals(maid.getTaskId())
            || maid.getBrain()
                .getActivity() != MaidActivity.WORK
            || !maid.isWithinHomeDistance(seatX, yCoord, seatZ)
            || !canReachBoard(maid)
            || EntitySit.hasSeat(worldObj, xCoord, yCoord, zCoord, EntitySit.BOARD_GAME)
            || !worldObj.blockExists(seatX, yCoord, seatZ)
            || !worldObj.isAirBlock(seatX, yCoord, seatZ)
            || !worldObj.isAirBlock(seatX, yCoord + 1, seatZ)
            || !worldObj.checkNoEntityCollision(room, maid)) {
            return false;
        }
        EntitySit seat = new EntitySit(
            worldObj,
            position.xCoord,
            position.yCoord,
            position.zCoord,
            EntitySit.BOARD_GAME,
            xCoord,
            yCoord,
            zCoord);
        seat.rotationYaw = 90.0F - maidSeatSide() * 90.0F;
        if (worldObj.spawnEntityInWorld(seat)) {
            maid.getNavigator()
                .clearPathEntity();
            maid.mountEntity(seat);
            if (maid.ridingEntity == seat) {
                MaidAchievements.MAID_SIT_JOY.award(maid.getOwner());
            }
            return true;
        }
        return false;
    }
}
