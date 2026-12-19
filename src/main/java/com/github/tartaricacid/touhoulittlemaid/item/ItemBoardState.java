package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

/**
 * PORT: upstream {@code item/ItemBoardState.java}. Board-state items are
 * loot-chest collectibles. The client adds their Shift preview through GTNHLib.
 */
public class ItemBoardState extends Item {

    public static final String DATA_TAG = "BoardStateData";
    public static final String DESC_TAG = "BoardStateDesc";
    public static final String AUTHOR_TAG = "BoardStateAuthor";

    public ItemBoardState(String name) {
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

    public static boolean apply(ItemStack stack, TileEntityBoard board, EntityPlayer player) {
        return apply(stack, board, player, board.xCoord, board.zCoord);
    }

    public static boolean apply(ItemStack stack, TileEntityBoard board, EntityPlayer player, int x, int z) {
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
        board.playResetSound(x, z);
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
        if (width == 8 && ((fields.length != 4 && fields.length != 6) || !fields[2].matches("-|K?Q?k?q?")
            || !fields[3].matches("-|[a-h]6")
            || fields.length == 6 && (!fields[4].matches("[0-9]{1,8}") || !fields[5].matches("[1-9][0-9]{0,7}")))) {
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
            // The upstream Xiangqi parser skips beyond column nine, including the stock "49" empty rank.
            if (squares != width && (width != 9 || !ranks[rank].matches("[1-9]+") || squares < width)) {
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
        list.add(
            EnumChatFormatting.DARK_GRAY + ""
                + EnumChatFormatting.ITALIC
                + StatCollector.translateToLocal("board_state.touhou_little_maid.show_picture"));
    }
}
