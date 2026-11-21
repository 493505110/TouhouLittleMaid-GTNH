package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

/**
 * PORT: upstream {@code item/ItemBoardState.java}. Board-state items are
 * loot-chest collectibles; upstream draws the board in a tooltip image when
 * Shift is held. 1.7.10 has no tooltip image component, so the port shows the
 * description and author lines only.
 */
public class ItemBoardState extends Item {

    public static final String DATA_TAG = "BoardStateData";
    public static final String DESC_TAG = "BoardStateDesc";
    public static final String AUTHOR_TAG = "BoardStateAuthor";

    public ItemBoardState(String name) {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    public static void setState(ItemStack stack, String data, String desc, String author) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound tag = stack.getTagCompound();
        tag.setString(DATA_TAG, data);
        tag.setString(DESC_TAG, desc);
        tag.setString(AUTHOR_TAG, author);
    }

    /** Returns {@code {data, desc, author}} or {@code null} when empty. */
    public static String[] getState(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey(DATA_TAG, 8)) {
            return null;
        }
        return new String[] { tag.getString(DATA_TAG), tag.getString(DESC_TAG), tag.getString(AUTHOR_TAG) };
    }

    public static void registerLoot() {
        ChestGenHooks.addItem(
            ChestGenHooks.DUNGEON_CHEST,
            new WeightedRandomChestContent(
                new ItemStack(com.github.tartaricacid.touhoulittlemaid.block.ModBlocks.SHRINE),
                1,
                1,
                2));
        int[][] stones = new int[15][15];
        stones[5][7] = stones[6][7] = stones[7][7] = stones[8][7] = Point.BLACK;
        stones[5][8] = stones[6][8] = stones[7][8] = stones[4][7] = Point.WHITE;
        addLoot(
            ChestGenHooks.MINESHAFT_CORRIDOR,
            ModItems.GOMOKU_BOARD_STATE,
            GomokuCodec.encode(new GomokuCodec.StateData(stones, 8, new Point(4, 7, Point.WHITE))));
        addLoot(ChestGenHooks.PYRAMID_JUNGLE_CHEST, ModItems.CCHESS_BOARD_STATE, "4k4/9/3R5/9/9/4P4/9/9/9/4K4 w");
        addLoot(ChestGenHooks.STRONGHOLD_LIBRARY, ModItems.WCHESS_BOARD_STATE, "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1");
    }

    private static void addLoot(String category, Item item, String data) {
        ItemStack stack = new ItemStack(item);
        setState(stack, data, "", "");
        ChestGenHooks.addItem(category, new WeightedRandomChestContent(stack, 1, 1, 3));
    }

    public static boolean apply(ItemStack stack, TileEntityBoard board, EntityPlayer player) {
        String[] state = getState(stack);
        if (state == null || state[0].length() > 1024) {
            return invalid(player);
        }
        String data = state[0].trim()
            .replaceAll("\\s+", " ");
        try {
            if (board instanceof TileEntityGomoku gomoku && stack.getItem() == ModItems.GOMOKU_BOARD_STATE) {
                GomokuCodec.StateData position = GomokuCodec.decode(data);
                if (!isPlayable(position)) {
                    return invalid(player);
                }
                gomoku.setStateData(position);
            } else if (board instanceof TileEntityCChess chess && stack.getItem() == ModItems.CCHESS_BOARD_STATE
                && isFen(data, 9, 10, "KABNRCPkabnrcp")) {
                    var position = new com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position();
                    position.fromFen(data);
                    chess.setEndgame(position);
                } else if (board instanceof TileEntityWChess chess && stack.getItem() == ModItems.WCHESS_BOARD_STATE
                    && isFen(data, 8, 8, "KQRBNPkqrbnp")) {
                        var position = new com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position();
                        position.fromFen(data);
                        chess.setEndgame(position);
                    } else {
                        return invalid(player);
                    }
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            return invalid(player);
        }
        board.syncToClients();
        board.getWorldObj()
            .playSoundEffect(board.xCoord + 0.5D, board.yCoord + 0.5D, board.zCoord + 0.5D, "random.click", 0.8F, 0.8F);
        return true;
    }

    private static boolean invalid(EntityPlayer player) {
        player.addChatComponentMessage(new ChatComponentTranslation("message.touhou_little_maid.board_state.invalid"));
        return true;
    }

    private static boolean isPlayable(GomokuCodec.StateData state) {
        int black = 0;
        int white = 0;
        for (int[] row : state.board()) {
            for (int stone : row) {
                if (stone == Point.BLACK) {
                    black++;
                } else if (stone == Point.WHITE) {
                    white++;
                }
            }
        }
        return black == white && black + white == state.turnCount() && state.latestPoint().type == Point.WHITE;
    }

    private static boolean isFen(String data, int width, int height, String pieces) {
        String[] fields = data.split(" ");
        // In this port the player always uses the white/red pieces and moves first.
        if (fields.length < 2 || !fields[1].equals("w")) {
            return false;
        }
        if (width == 8 && (fields.length != 6 || !fields[2].matches("-|K?Q?k?q?")
            || !fields[3].matches("-|[a-h]6")
            || !fields[4].matches("[0-9]{1,8}")
            || !fields[5].matches("[1-9][0-9]{0,7}"))) {
            return false;
        }
        String[] ranks = fields[0].split("/", -1);
        if (ranks.length != height) {
            return false;
        }
        int whiteKings = 0;
        int blackKings = 0;
        for (int rank = 0; rank < height; rank++) {
            int squares = 0;
            for (int i = 0; i < ranks[rank].length(); i++) {
                char piece = ranks[rank].charAt(i);
                if (piece >= '1' && piece <= '0' + width) {
                    squares += piece - '0';
                } else if (pieces.indexOf(piece) >= 0) {
                    if (width == 8 && (rank == 0 || rank == height - 1) && (piece == 'P' || piece == 'p')) {
                        return false;
                    }
                    squares++;
                    whiteKings += piece == 'K' ? 1 : 0;
                    blackKings += piece == 'k' ? 1 : 0;
                } else {
                    return false;
                }
            }
            if (squares != width) {
                return false;
            }
        }
        return whiteKings == 1 && blackKings == 1;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String[] state = getState(stack);
        if (state == null) {
            list.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.board_state.empty"));
            return;
        }
        if (!state[1].isEmpty()) {
            list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(state[1]));
        }
        if (!state[2].isEmpty()) {
            list.add(
                EnumChatFormatting.GRAY + StatCollector
                    .translateToLocalFormatted("tooltips.touhou_little_maid.board_state.author", state[2]));
        }
        list.add(
            EnumChatFormatting.DARK_GRAY + ""
                + EnumChatFormatting.ITALIC
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.board_state.apply"));
    }
}
