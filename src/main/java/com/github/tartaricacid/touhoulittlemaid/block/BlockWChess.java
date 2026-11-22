package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position;
import com.github.tartaricacid.touhoulittlemaid.api.game.chess.Search;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;
import com.github.tartaricacid.touhoulittlemaid.util.WChessUtil;

/**
 * PORT: upstream {@code block/BlockWChess}. Same 3x3 board pattern as the
 * gomoku/xiangqi boards; the chess engine runs on the server after the
 * player's move with a 300 ms budget.
 */
public class BlockWChess extends Block {

    public BlockWChess() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(3.0F);
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.wchess");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":wchess");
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
    public boolean hasTileEntity(int metadata) {
        return GomokuPart.byOrdinal(metadata)
            .isCenter();
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityWChess();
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
        if (world.getTileEntity(x, y, z) instanceof TileEntityWChess board) {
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
        if (!(tile instanceof TileEntityWChess)) {
            return false;
        }
        TileEntityWChess chess = (TileEntityWChess) tile;
        ItemStack held = player.getHeldItem();
        net.minecraft.util.Vec3 local = chess.localHit(hitX + part.getPosX() - 0.5D, hitZ + part.getPosY() - 0.5D);
        if (held != null && held.getItem() == ModItems.WCHESS_BOARD_STATE) {
            return ItemBoardState.apply(held, chess, player);
        }

        if (player.isSneaking()) {
            chess.reset();
            chess.playResetSound();
            chess.syncToClients();
            return true;
        }
        if (held != null) {
            return false;
        }

        double localX = local.xCoord;
        double localZ = local.zCoord;

        if (WChessUtil.isClickResetArea(localX, localZ)) {
            chess.reset();
            chess.playResetSound();
            chess.syncToClients();
            return true;
        }

        if (!chess.canPlay(player)) {
            return false;
        }
        int nowClick = WChessUtil.getClickPosition(localX, localZ);
        if (nowClick < 0 || !Position.IN_BOARD(nowClick)) {
            return false;
        }
        if (chess.isCheckmate() || chess.isStalemate() || chess.isMoveNumberLimit() || chess.isRepeat()) {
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

        if (prePiece <= 0 || WChessUtil.isBlack(prePiece)) {
            if (WChessUtil.isWhite(nowPiece)) {
                chess.setSelectChessPoint(nowClick);
                chess.syncToClients();
                chess.playMoveSound();
            }
            return true;
        }
        if (WChessUtil.isWhite(prePiece) && WChessUtil.isWhite(nowPiece)) {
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
        int pcSrc = chessData.squares[Position.SRC(move)];
        if (chessData.captured() || Position.PIECE_TYPE(pcSrc) == Position.PIECE_PAWN) {
            chessData.setIrrev();
        }
        chess.addChessCounter();
        chess.setSelectChessPoint(nowClick);
        chess.playMoveSound();

        if (finishIfNoLegalMove(chess, player)) {
            return true;
        }

        Position searchPosition = new Position();
        searchPosition.fromFen(chessData.toFen());
        int aiMove = new Search(searchPosition, 12).searchMain(300);
        if (aiMove != 0 && chessData.legalMove(aiMove)) {
            if (chessData.makeMove(aiMove)) {
                int aiSrc = chessData.squares[Position.SRC(aiMove)];
                if (chessData.captured() || Position.PIECE_TYPE(aiSrc) == Position.PIECE_PAWN) {
                    chessData.setIrrev();
                }
                chess.setSelectChessPoint(Position.DST(aiMove));
            }
        }

        if (finishIfNoLegalMove(chess, player)) {
            return true;
        }
        if (WChessUtil.reachMoveLimit(chessData)) {
            chess.setMoveNumberLimit(true);
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        } else if (WChessUtil.isRepeat(chessData)) {
            chess.setRepeat(true);
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        }

        chess.syncToClients();
        return true;
    }

    private static boolean finishIfNoLegalMove(TileEntityWChess chess, EntityPlayer player) {
        Position position = chess.getChessData();
        if (!position.isMate()) {
            return false;
        }
        String result;
        if (position.inCheck()) {
            chess.setCheckmate(true);
            result = chess.isPlayerTurn() ? "message.touhou_little_maid.cchess.lose"
                : "message.touhou_little_maid.cchess.win";
        } else {
            chess.setStalemate(true);
            result = "message.touhou_little_maid.gomoku.draw";
        }
        player.addChatComponentMessage(new ChatComponentTranslation(result));
        chess.syncToClients();
        return true;
    }
}
