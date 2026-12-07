package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiRequestMessage;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.util.CChessUtil;

/**
 * PORT: upstream {@code block/BlockCChess}. The 3x3 board uses
 * {@link GomokuPart} in metadata. The client computes AI moves asynchronously
 * and the server validates them against the board position.
 */
public class BlockCChess extends Block {

    public BlockCChess() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(3.0F);
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.cchess");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":cchess");
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 2.0F / 16.0F, 1.0F);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        // PORT: upstream BlockCChess#getShape — independent of the last render or selection query.
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2.0D / 16.0D, z + 1);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return GomokuPart.byOrdinal(metadata)
            .isCenter();
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityCChess();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, net.minecraft.entity.EntityLivingBase placer,
        ItemStack stack) {
        if (world.isRemote) {
            return;
        }
        for (int dx = -1; dx < 2; dx++) {
            for (int dz = -1; dz < 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                if (!world.getBlock(x + dx, y, z + dz)
                    .isReplaceable(world, x + dx, y, z + dz)) {
                    world.setBlockToAir(x, y, z);
                    dropBlockAsItem(world, x, y, z, new ItemStack(this));
                    return;
                }
            }
        }
        world.setBlockMetadataWithNotify(x, y, z, GomokuPart.CENTER.ordinal(), 3);
        if (world.getTileEntity(x, y, z) instanceof TileEntityCChess board) {
            board.setFacingFromYaw(placer.rotationYaw);
            board.syncToClients();
        }
        for (int dx = -1; dx < 2; dx++) {
            for (int dz = -1; dz < 2; dz++) {
                GomokuPart part = GomokuPart.getPartByPos(dx, dz);
                if (part != null && !part.isCenter()) {
                    world.setBlock(x + dx, y, z + dz, this, part.ordinal(), 3);
                }
            }
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (world.isRemote) {
            super.breakBlock(world, x, y, z, block, meta);
            return;
        }
        GomokuPart part = GomokuPart.byOrdinal(meta);
        int centerX = x - part.getPosX();
        int centerZ = z - part.getPosY();
        for (int dx = -1; dx < 2; dx++) {
            for (int dz = -1; dz < 2; dz++) {
                int px = centerX + dx;
                int pz = centerZ + dz;
                if (world.getBlock(px, y, pz) == this) {
                    world.setBlockToAir(px, y, pz);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (world.isRemote) {
            return;
        }
        GomokuPart part = GomokuPart.byOrdinal(meta);
        dropBlockAsItem(world, x - part.getPosX(), y, z - part.getPosY(), new ItemStack(this));
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        GomokuPart part = GomokuPart.byOrdinal(world.getBlockMetadata(x, y, z));
        int centerX = x - part.getPosX();
        int centerZ = z - part.getPosY();
        TileEntity tile = world.getTileEntity(centerX, y, centerZ);
        if (!(tile instanceof TileEntityCChess)) {
            return false;
        }
        TileEntityCChess chess = (TileEntityCChess) tile;
        if (!chess.isPlayerTurn() && !chess.isCheckmate()) {
            return false;
        }
        ItemStack held = player.getHeldItem();
        net.minecraft.util.Vec3 local = chess.localHit(hitX + part.getPosX() - 0.5D, hitZ + part.getPosY() - 0.5D);
        if (held != null && held.getItem() == ModItems.CCHESS_BOARD_STATE) {
            return ItemBoardState.apply(held, chess, player);
        }

        if (held != null) {
            return false;
        }

        double localX = local.xCoord;
        double localZ = local.zCoord;

        if (CChessUtil.isClickResetArea(localX, localZ)) {
            chess.reset();
            EntitySit seat = EntitySit.findSeat(world, centerX, y, centerZ, EntitySit.BOARD_GAME);
            if (seat != null && seat.riddenByEntity instanceof EntityMaid maid) {
                maid.resetGameStatue();
            }
            chess.playResetSound();
            chess.syncToClients();
            return true;
        }

        if (!chess.canPlay(player)) {
            return false;
        }
        int nowClick = CChessUtil.getClickPosition(localX, localZ);
        if (nowClick < 0 || !Position.IN_BOARD(nowClick)) {
            return false;
        }
        if (chess.isCheckmate() || chess.isMoveNumberLimit() || chess.isRepeat()) {
            return false;
        }
        if (!chess.isPlayerTurn()) {
            return false;
        }

        Position chessData = chess.getChessData();
        byte[] squares = chessData.squares;
        int preClick = chess.getSelectChessPoint();
        if (preClick < 0 || preClick >= squares.length) {
            preClick = 0;
        }
        byte prePiece = squares[preClick];
        byte nowPiece = squares[nowClick];

        if (prePiece <= 0 || CChessUtil.isBlack(prePiece)) {
            if (CChessUtil.isRed(nowPiece)) {
                chess.setSelectChessPoint(nowClick);
                chess.syncToClients();
                chess.playMoveSound();
            }
            return true;
        }
        if (CChessUtil.isRed(prePiece) && CChessUtil.isRed(nowPiece)) {
            chess.setSelectChessPoint(nowClick);
            chess.syncToClients();
            chess.playMoveSound();
            return true;
        }

        int move = Position.MOVE(preClick, nowClick);
        if (!chessData.legalMove(move)) {
            return false;
        }
        if (!chessData.makeMove(move)) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.cchess.check"));
            return false;
        }
        if (chessData.captured()) {
            chessData.setIrrev();
        }
        chess.addChessCounter();
        chess.setSelectChessPoint(nowClick);
        chess.playMoveSound();

        String position = chessData.toFen();
        chess.syncToClients();
        CommonProxy.NETWORK.sendTo(
            new BoardGameAiRequestMessage((byte) 1, chess.xCoord, chess.yCoord, chess.zCoord, 0, position),
            (net.minecraft.entity.player.EntityPlayerMP) player);
        return true;
    }

    public static void applyAiMove(TileEntityCChess chess, EntityPlayer player, BoardGameAiResponseMessage message) {
        if (chess.isInvalid() || chess.isPlayerTurn()
            || !chess.getChessData()
                .toFen()
                .equals(message.position)
            || !chess.canPlay(player)) {
            return;
        }
        Position position = chess.getChessData();
        if (message.maidLost) {
            if (!CChessUtil.isMaid(position) || !position.isMate()) {
                return;
            }
            chess.setCheckmate(true);
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.cchess.win"));
            EntitySit seat = EntitySit
                .findSeat(chess.getWorldObj(), chess.xCoord, chess.yCoord, chess.zCoord, EntitySit.BOARD_GAME);
            if (seat != null && seat.riddenByEntity instanceof EntityMaid maid && maid.isOwnedBy(player)) {
                maid.applyGameWinFavorability("CChessWin", 4, 18000);
                maid.markGameStatue(false);
                MaidAchievements.WIN_CCHESS.award(player);
            }
        } else {
            if (message.move == 0 || !position.legalMove(message.move) || !position.makeMove(message.move)) {
                return;
            }
            if (position.captured()) {
                position.setIrrev();
            }
            chess.setSelectChessPoint(Position.DST(message.move));
            if (position.isMate() && CChessUtil.isPlayer(position)) {
                chess.setCheckmate(true);
                player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.cchess.lose"));
                EntitySit seat = EntitySit
                    .findSeat(chess.getWorldObj(), chess.xCoord, chess.yCoord, chess.zCoord, EntitySit.BOARD_GAME);
                if (seat != null && seat.riddenByEntity instanceof EntityMaid maid) {
                    maid.markGameStatue(true);
                    maid.swingHand(MaidInventory.MAIN_HAND);
                }
            } else if (CChessUtil.reachMoveLimit(position) || CChessUtil.isRepeat(position)) {
                chess.setMoveNumberLimit(CChessUtil.reachMoveLimit(position));
                chess.setRepeat(CChessUtil.isRepeat(position));
                player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.cchess.draw"));
            }
            chess.playMoveSound();
        }
        chess.syncToClients();
    }
}
