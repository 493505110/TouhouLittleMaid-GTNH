package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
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
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiRequestMessage;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseMessage;
import com.github.tartaricacid.touhoulittlemaid.network.GomokuRankUpMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockGomoku}. The 3x3 board uses metadata for
 * {@link GomokuPart} (0-8). Facing is stored in the center tile entity and
 * applied to both rendering and hit testing.
 *
 * <p>
 * Upstream requires a maid sitting next to the board. The client computes the
 * maid's move while the server validates it against the current board state.
 * </p>
 */
public class BlockGomoku extends Block {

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
        getShape(world, x, y, z).setBounds(this);
    }

    private BlockCollisionShape getShape(IBlockAccess world, int x, int y, int z) {
        GomokuPart part = GomokuPart.byOrdinal(world.getBlockMetadata(x, y, z));
        TileEntity tile = world.getTileEntity(x - part.getPosX(), y, z - part.getPosY());
        int axis = tile instanceof TileEntityGomoku board ? board.getFacing() & 1 : 0;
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
            EntitySit seat = EntitySit.findSeat(world, centerX, y, centerZ, EntitySit.BOARD_GAME);
            if (!(seat != null && seat.riddenByEntity instanceof EntityMaid maid)) {
                return false;
            }
            gomoku.setPlayerTurn(false);
            String position = GomokuCodec.encode(gomoku.getStateData());
            gomoku.syncToClients();
            CommonProxy.NETWORK.sendTo(
                new BoardGameAiRequestMessage((byte) 0, centerX, y, centerZ, maid.getGomokuWinCount(), position),
                (net.minecraft.entity.player.EntityPlayerMP) player);
        } else {
            gomoku.syncToClients();
        }

        return true;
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
            EntitySit seat = EntitySit
                .findSeat(gomoku.getWorldObj(), gomoku.xCoord, gomoku.yCoord, gomoku.zCoord, EntitySit.BOARD_GAME);
            if (seat != null && seat.riddenByEntity instanceof EntityMaid maid) {
                maid.markGameStatue(true);
                maid.swingHand(MaidInventory.MAIN_HAND);
            }
        } else if (gomoku.getStatue() == Statue.DRAW) {
            player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.gomoku.draw"));
        }
        gomoku.playMoveSound();
        gomoku.syncToClients();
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
