package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Statue;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseMessage;
import com.github.tartaricacid.touhoulittlemaid.network.GomokuRankUpMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockGomoku}. The 3x3 board uses metadata for
 * {@link GomokuPart} (0-8). X-axis corners also encode their axis (9-12)
 * so their boxes survive a missing center. Existing boards still read the center.
 *
 * <p>
 * Upstream requires a maid sitting next to the board. The client computes the
 * maid's move while the server validates it against the current board state.
 * </p>
 */
public class BlockGomoku extends BlockMaidBoard {

    private static final BlockCollisionShape[][] SHAPES = new BlockCollisionShape[2][GomokuPart.values().length];
    static {
        // PORT: upstream BlockGomoku#getShape — parts remain in world coordinates; facing chooses the box pair.
        for (int axis = 0; axis < SHAPES.length; axis++) {
            for (GomokuPart part : GomokuPart.values()) {
                double[] board = { part.getPosX() < 0 ? 8 : 0, 0, part.getPosY() < 0 ? 8 : 0,
                    part.getPosX() > 0 ? 8 : 16, 2, part.getPosY() > 0 ? 8 : 16 };
                double[] box = switch (part) {
                    case LEFT_UP -> axis == 1 ? new double[] { 11, 0, 2, 16, 4, 7 } : null;
                    case RIGHT_UP -> axis == 0 ? new double[] { 9, 0, 11, 14, 4, 16 } : null;
                    case LEFT_DOWN -> axis == 0 ? new double[] { 2, 0, 0, 7, 4, 5 } : null;
                    case RIGHT_DOWN -> axis == 1 ? new double[] { 0, 0, 9, 5, 4, 14 } : null;
                    default -> null;
                };
                SHAPES[axis][part.ordinal()] = box == null ? new BlockCollisionShape(board)
                    : new BlockCollisionShape(board, box);
            }
        }
    }

    public BlockGomoku() {
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(3.0F));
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
        getShape(world, x, y, z).setBounds(this);
    }

    private static final GomokuPart[] X_CORNERS = { GomokuPart.LEFT_UP, GomokuPart.RIGHT_UP, GomokuPart.LEFT_DOWN,
        GomokuPart.RIGHT_DOWN };

    @Override
    protected int partMetadata(GomokuPart part, int facing) {
        if ((facing & 1) != 0) {
            for (int i = 0; i < X_CORNERS.length; i++) {
                if (X_CORNERS[i] == part) return 9 + i;
            }
        }
        return part.ordinal();
    }

    @Override
    protected GomokuPart partFromMetadata(int meta) {
        return isXCorner(meta) ? X_CORNERS[meta - 9] : super.partFromMetadata(meta);
    }

    private static boolean isXCorner(int meta) {
        return meta >= 9 && meta < 9 + X_CORNERS.length;
    }

    private BlockCollisionShape getShape(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        GomokuPart part = partFromMetadata(meta);
        TileEntity tile = world.getTileEntity(x - part.getPosX(), y, z - part.getPosY());
        int axis = tile instanceof TileEntityGomoku board ? board.getFacing() & 1 : isXCorner(meta) ? 1 : 0;
        return SHAPES[axis][part.ordinal()];
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return getShape(world, x, y, z).bounds(x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask,
        List<AxisAlignedBB> result, Entity entity) {
        getShape(world, x, y, z).addCollisionBoxes(x, y, z, mask, result);
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        return getShape(world, x, y, z).rayTrace(x, y, z, start, end);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getShape(world, x, y, z).bounds(x, y, z);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return partFromMetadata(metadata).isCenter();
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityGomoku();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        GomokuPart part = partFromMetadata(world.getBlockMetadata(x, y, z));
        int centerX = x - part.getPosX();
        int centerZ = z - part.getPosY();
        TileEntity tile = world.getTileEntity(centerX, y, centerZ);
        if (!(tile instanceof TileEntityGomoku)) {
            return false;
        }
        TileEntityGomoku gomoku = (TileEntityGomoku) tile;

        ItemStack held = player.getHeldItem();
        boolean setup = player.capabilities.isCreativeMode && held != null
            && held.getItem() == net.minecraft.init.Items.stick;
        if (setup && isClickChessBox(hitX, hitZ, part, gomoku.getFacing())) {
            String data = encodeBoard(gomoku);
            if (world.isRemote) TouhouLittleMaid.PROXY.copyToClipboard(data);
            else player.addChatComponentMessage(new ChatComponentText(data));
            return true;
        }
        if (world.isRemote) return true;
        if (held != null && held.getItem() == ModItems.GOMOKU_BOARD_STATE) {
            return ItemBoardState.apply(held, gomoku, player, x, z);
        }

        // Creative debug: fill the board with the gohei.
        if (held != null && held.getItem() == ModItems.HAKUREI_GOHEI && player.capabilities.isCreativeMode) {
            gomoku.clickWithDebug();
            gomoku.playResetSound();
            gomoku.syncToClients();
            return true;
        }

        // Creative setup: preset a position with a stick, alternating colours.
        if (setup) {
            int[] click = getChessPos(hitX, hitZ, part);
            if (click != null) {
                int type = gomoku.isPlayerTurn() ? Point.BLACK : Point.WHITE;
                gomoku.setChessData(click[0], click[1], type);
                gomoku.setPlayerTurn(!gomoku.isPlayerTurn());
                gomoku.playMoveSound(x, z);
                gomoku.syncToClients();
            }
            return true;
        }

        if (held != null) {
            return false;
        }

        if (isClickChessBox(hitX, hitZ, part, gomoku.getFacing())) {
            gomoku.reset();
            EntitySit seat = EntitySit.findSeat(world, centerX, y, centerZ, EntitySit.BOARD_GAME);
            if (seat != null && seat.riddenByEntity instanceof EntityMaid maid) {
                maid.resetGameStatue();
            }
            gomoku.playResetSound();
            gomoku.syncToClients();
            return true;
        }

        if (!gomoku.canPlay(player) || gomoku.getStatue() != Statue.IN_PROGRESS) return false;
        if (!gomoku.isPlayerTurn()) return requestMove(gomoku, player, true);
        int[] click = getChessPos(hitX, hitZ, part);
        if (click == null) {
            return false;
        }
        Point playerPoint = new Point(click[0], click[1], Point.BLACK);
        int[][] chessData = gomoku.getChessData();
        if (chessData[playerPoint.x][playerPoint.y] != Point.EMPTY) {
            return false;
        }

        gomoku.setChessData(playerPoint.x, playerPoint.y, Point.BLACK);
        gomoku.setStatue(MaidGomokuAI.getStatue(chessData, playerPoint));
        gomoku.playMoveSound(x, z);

        Statue statue = gomoku.getStatue();
        if (statue == Statue.WIN && playerPoint.type == Point.BLACK) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.win"));
            EntitySit seat = EntitySit.findSeat(world, centerX, y, centerZ, EntitySit.BOARD_GAME);
            if (seat != null && seat.riddenByEntity instanceof EntityMaid maid && maid.isOwnedBy(player)) {
                int previousRank = MaidGomokuAI.getRank(maid.getGomokuWinCount());
                maid.addGomokuWinCount();
                if (MaidGomokuAI.getRank(maid.getGomokuWinCount()) > previousRank
                    && player instanceof EntityPlayerMP serverPlayer) {
                    CommonProxy.NETWORK.sendTo(new GomokuRankUpMessage(maid.getEntityId()), serverPlayer);
                }
                maid.applyGameWinFavorability("GomokuWin", 8, 12000);
                maid.markGameStatue(false);
                MaidAchievements.WIN_GOMOKU.award(player);
            }
        } else if (statue == Statue.DRAW) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        }

        if (statue == Statue.IN_PROGRESS) {
            gomoku.setPlayerTurn(false);
            gomoku.syncToClients();
            return requestMove(gomoku, player, false);
        }
        gomoku.syncToClients();
        return true;
    }

    private static boolean requestMove(TileEntityGomoku board, EntityPlayer player, boolean retry) {
        EntitySit seat = EntitySit
            .findSeat(board.getWorldObj(), board.xCoord, board.yCoord, board.zCoord, EntitySit.BOARD_GAME);
        return seat != null && seat.riddenByEntity instanceof EntityMaid maid
            && board.requestMove(player, (byte) 0, maid.getGomokuWinCount(), encodeBoard(board), retry);
    }

    private static boolean isClickChessBox(double x, double z, GomokuPart part, int facing) {
        if ((facing & 1) == 0) {
            if (part == GomokuPart.RIGHT_UP) {
                return 0.5625D <= x && x <= 0.875D && 0.6875D <= z && z <= 1.0D;
            }
            if (part == GomokuPart.LEFT_DOWN) {
                return 0.125D <= x && x <= 0.4375D && 0.0D <= z && z <= 0.3125D;
            }
        } else {
            if (part == GomokuPart.LEFT_UP) {
                return 0.6875D <= x && x <= 1.0D && 0.125D <= z && z <= 0.4375D;
            }
            if (part == GomokuPart.RIGHT_DOWN) {
                return 0.0D <= x && x <= 0.3125D && 0.5625D <= z && z <= 0.875D;
            }
        }
        return false;
    }

    public static void applyAiMove(TileEntityGomoku gomoku, EntityPlayer player, BoardGameAiResponseMessage message) {
        if (gomoku.isInvalid() || gomoku.isPlayerTurn()
            || gomoku.getStatue() != Statue.IN_PROGRESS
            || gomoku.getChessCounter() <= 0
            || !GomokuCodec.encode(gomoku.getStateData())
                .equals(message.position)
            || !gomoku.canPlay(player)
            || message.pointType != Point.WHITE
            || message.pointX < 0
            || message.pointX >= 15
            || message.pointY < 0
            || message.pointY >= 15) {
            return;
        }
        int[][] board = gomoku.getChessData();
        if (board[message.pointX][message.pointY] != Point.EMPTY) {
            return;
        }
        Point maidPoint = new Point(message.pointX, message.pointY, message.pointType);
        gomoku.setChessData(maidPoint.x, maidPoint.y, maidPoint.type);
        gomoku.setStatue(MaidGomokuAI.getStatue(board, maidPoint));
        if (gomoku.getStatue() == Statue.IN_PROGRESS) {
            gomoku.setPlayerTurn(true);
        } else if (gomoku.getStatue() == Statue.WIN) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.lose"));
        } else if (gomoku.getStatue() == Statue.DRAW) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        }
        gomoku.onMaidMove(gomoku.getStatue() == Statue.WIN);
        gomoku.syncToClients();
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
