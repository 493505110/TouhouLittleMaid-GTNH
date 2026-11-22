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
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Statue;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;

/**
 * PORT: upstream {@code block/BlockGomoku}. The 3x3 board uses metadata for
 * {@link GomokuPart} (0-8). Horizontal facing is not modelled in metadata yet,
 * so the board always uses the upstream NORTH layout.
 *
 * <p>
 * Upstream requires a maid sitting next to the board and computes the AI move
 * on the client. This slice lets the player play black and runs a fixed NORMAL
 * AI on the server right after each move; the maid board-game task is not
 * ported yet.
 * </p>
 */
public class BlockGomoku extends Block {

    public BlockGomoku() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(3.0F);
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.gomoku");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":gomoku");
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
        return new TileEntityGomoku();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, net.minecraft.entity.EntityLivingBase placer,
        ItemStack stack) {
        if (world.isRemote) {
            return;
        }
        for (int dx = -1; dx < 2; dx++) {
            for (int dz = -1; dz < 2; dz++) {
                // Skip the block that was just placed; it is not replaceable.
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
        if (world.getTileEntity(x, y, z) instanceof TileEntityGomoku board) {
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
        int centerX = x - part.getPosX();
        int centerZ = z - part.getPosY();
        dropBlockAsItem(world, centerX, y, centerZ, new ItemStack(this));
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
        if (!(tile instanceof TileEntityGomoku)) {
            return false;
        }
        TileEntityGomoku gomoku = (TileEntityGomoku) tile;

        ItemStack held = player.getHeldItem();
        net.minecraft.util.Vec3 local = gomoku.localHit(hitX + part.getPosX() - 0.5D, hitZ + part.getPosY() - 0.5D);
        if (held != null && held.getItem() == ModItems.GOMOKU_BOARD_STATE) {
            return ItemBoardState.apply(held, gomoku, player);
        }

        // Creative debug: fill the board with the gohei.
        if (held != null && held.getItem() == ModItems.HAKUREI_GOHEI && player.capabilities.isCreativeMode) {
            gomoku.clickWithDebug();
            gomoku.playResetSound();
            gomoku.syncToClients();
            return true;
        }

        // Creative setup: preset a position with a stick, alternating colours.
        if (held != null && held.getItem() == net.minecraft.init.Items.stick && player.capabilities.isCreativeMode) {
            int[] click = getChessPos(local.xCoord, local.zCoord);
            if (click != null) {
                int type = gomoku.isPlayerTurn() ? Point.BLACK : Point.WHITE;
                gomoku.setChessData(click[0], click[1], type);
                gomoku.setPlayerTurn(!gomoku.isPlayerTurn());
                gomoku.playMoveSound();
                gomoku.syncToClients();
            }
            return true;
        }

        if (held != null) {
            return false;
        }

        // Shift right click: reset.
        if (player.isSneaking()) {
            gomoku.reset();
            gomoku.playResetSound();
            gomoku.syncToClients();
            return true;
        }

        if (!gomoku.canPlay(player) || !gomoku.isPlayerTurn()) {
            return false;
        }
        int[] click = getChessPos(local.xCoord, local.zCoord);
        if (click == null) {
            return false;
        }
        Point playerPoint = new Point(click[0], click[1], Point.BLACK);
        int[][] chessData = gomoku.getChessData();
        if (gomoku.getStatue() != Statue.IN_PROGRESS || chessData[playerPoint.x][playerPoint.y] != Point.EMPTY) {
            return false;
        }

        gomoku.setChessData(playerPoint.x, playerPoint.y, Point.BLACK);
        gomoku.setStatue(MaidGomokuAI.getStatue(chessData, playerPoint));
        gomoku.playMoveSound();

        if (gomoku.getStatue() == Statue.IN_PROGRESS) {
            // The AI mutates the board while searching; give it a copy.
            int[][] searchBoard = new int[15][15];
            for (int i = 0; i < 15; i++) {
                System.arraycopy(chessData[i], 0, searchBoard[i], 0, 15);
            }
            Point aiPoint = MaidGomokuAI.NORMAL.getPoint(searchBoard, playerPoint);
            if (aiPoint != null && aiPoint.x >= 0
                && aiPoint.x < 15
                && aiPoint.y >= 0
                && aiPoint.y < 15
                && chessData[aiPoint.x][aiPoint.y] == Point.EMPTY) {
                gomoku.setChessData(aiPoint.x, aiPoint.y, Point.WHITE);
                gomoku.setStatue(MaidGomokuAI.getStatue(chessData, new Point(aiPoint.x, aiPoint.y, Point.WHITE)));
            }
        }
        gomoku.syncToClients();

        Statue statue = gomoku.getStatue();
        if (statue == Statue.WIN) {
            String result = gomoku.getLatestChessPoint().type == Point.BLACK ? "message.touhou_little_maid.gomoku.win"
                : "message.touhou_little_maid.gomoku.lose";
            player.addChatComponentMessage(new ChatComponentTranslation(result));
        } else if (statue == Statue.DRAW) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        }
        return true;
    }

    /** Upstream {@code getChessPos}: converts a local hit position to a board point. */
    private static int[] getChessPos(double x, double z) {
        int dx = (int) Math.floor(x + 0.5D);
        int dz = (int) Math.floor(z + 0.5D);
        GomokuPart part = GomokuPart.getPartByPos(dx, dz);
        return part == null ? null : getChessPos(x + 0.5D - dx, z + 0.5D - dz, part);
    }

    private static int[] getChessPos(double x, double y, GomokuPart part) {
        switch (part) {
            case LEFT_UP:
                return getData(x, y, 0.505, 0.505, 0.54, 0.54, 0, 0);
            case UP:
                return getData(x, y, 0.037, 0.505, 0.08, 0.54, 4, 0);
            case RIGHT_UP:
                return getData(x, y, -0.037, 0.505, -0.01, 0.54, 11, 0);
            case LEFT_CENTER:
                return getData(x, y, 0.505, 0.037, 0.54, 0.07, 0, 4);
            case CENTER:
                return getData(x, y, 0.037, 0.037, 0.08, 0.07, 4, 4);
            case RIGHT_CENTER:
                return getData(x, y, -0.037, 0.037, -0.01, 0.07, 11, 4);
            case LEFT_DOWN:
                return getData(x, y, 0.505, 0, 0.54, 0, 0, 11);
            case DOWN:
                return getData(x, y, 0.037, 0, 0.08, 0, 4, 11);
            case RIGHT_DOWN:
                return getData(x, y, -0.037, 0, -0.01, 0, 11, 11);
            default:
                return null;
        }
    }

    private static int[] getData(double x, double y, double xOffset, double yOffset, double xStartOffset,
        double yStartOffset, int xIndexOffset, int yIndexOffset) {
        int xIndex = (int) ((x - xOffset) / 0.1316);
        int yIndex = (int) ((y - yOffset) / 0.1316);
        double xStart = xStartOffset + xIndex * 0.1316;
        double xEnd = xStart + 0.07;
        double yStart = yStartOffset + yIndex * 0.1316;
        double yEnd = yStart + 0.07;
        xIndex += xIndexOffset;
        yIndex += yIndexOffset;
        boolean checkIndex = 0 <= xIndex && xIndex <= 14 && 0 <= yIndex && yIndex <= 14;
        boolean checkClick = xStart < x && x < xEnd && yStart < y && y < yEnd;
        if (checkIndex && checkClick) {
            return new int[] { xIndex, yIndex };
        }
        return null;
    }

    /** Exposed for the encode/decode helper item. */
    public static String encodeBoard(TileEntityGomoku gomoku) {
        return GomokuCodec.encode(gomoku.getStateData());
    }
}
