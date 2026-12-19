package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/renderer/tileentity/TileEntity{Gomoku,CChess,WChess}Renderer#renderTipsText
// — share the camera-facing result, round count and reset instructions through the 1.7.10 font/GL11 APIs.
@SideOnly(Side.CLIENT)
public final class BoardResultRenderer {

    private static final String MESSAGE = "message.touhou_little_maid.";
    private static final int RENDER_DISTANCE = 16;

    private BoardResultRenderer() {}

    public static String getResultKey(TileEntityBoard board) {
        if (board instanceof TileEntityGomoku gomoku) {
            return switch (gomoku.getStatue()) {
                case WIN -> MESSAGE + (gomoku.isPlayerTurn() ? "gomoku.win" : "gomoku.lose");
                case DRAW -> MESSAGE + "gomoku.draw";
                default -> null;
            };
        }
        if (board instanceof TileEntityCChess chess) {
            if (chess.isCheckmate()) {
                return MESSAGE + (chess.isPlayerTurn() ? "gomoku.lose" : "gomoku.win");
            }
            if (chess.isMoveNumberLimit()) {
                return MESSAGE + "cchess.move_limit";
            }
            return chess.isRepeat() ? MESSAGE + "cchess.repeat" : null;
        }
        if (board instanceof TileEntityWChess chess) {
            if (chess.isCheckmate()) {
                return MESSAGE + (chess.isPlayerTurn() ? "gomoku.lose" : "gomoku.win");
            }
            if (chess.isStalemate()) {
                return MESSAGE + "wchess.stalemate";
            }
            if (chess.isMoveNumberLimit()) {
                return MESSAGE + "wchess.move_limit";
            }
            return chess.isRepeat() ? MESSAGE + "cchess.repeat" : null;
        }
        return null;
    }

    public static String[] getLines(TileEntityBoard board) {
        String result = getResultKey(board);
        if (result == null) {
            return new String[0];
        }
        int rounds;
        String reset;
        if (board instanceof TileEntityGomoku gomoku) {
            rounds = gomoku.getChessCounter();
            reset = "gomoku.reset";
        } else if (board instanceof TileEntityCChess chess) {
            rounds = chess.getChessCounter();
            reset = "cchess.reset";
        } else {
            rounds = ((TileEntityWChess) board).getChessCounter();
            reset = "wchess.reset";
        }
        return new String[] {
            EnumChatFormatting.DARK_PURPLE.toString() + EnumChatFormatting.BOLD
                + StatCollector.translateToLocal(result),
            EnumChatFormatting.GREEN + "⏹ "
                + EnumChatFormatting.WHITE
                + StatCollector.translateToLocalFormatted(MESSAGE + "gomoku.round", rounds)
                + EnumChatFormatting.GREEN
                + " ⏹",
            EnumChatFormatting.AQUA.toString() + EnumChatFormatting.UNDERLINE
                + StatCollector.translateToLocal(MESSAGE + reset) };
    }

    static boolean inPieceRange(TileEntityBoard board) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.renderViewEntity != null
            && mc.renderViewEntity.getDistanceSq(board.xCoord, board.yCoord, board.zCoord) < 24 * 24;
    }

    public static void render(TileEntityBoard board, double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.renderViewEntity == null || mc.renderViewEntity.getDistanceSq(board.xCoord, board.yCoord, board.zCoord)
            >= RENDER_DISTANCE * RENDER_DISTANCE) {
            return;
        }
        String[] lines = getLines(board);
        if (lines.length == 0) {
            return;
        }
        FontRenderer font = mc.fontRenderer;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_POLYGON_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x + 0.5D, y + 0.75D, z + 0.5D);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0, 1, 0);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1, 0, 0);
            GL11.glScalef(-0.03F, -0.03F, 0.03F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(-1.0F, -10.0F);
            drawCentered(font, lines[0], -10);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            drawCentered(font, lines[1], -30);
            drawCentered(font, lines[2], 0);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawCentered(FontRenderer font, String text, int y) {
        font.drawStringWithShadow(text, -font.getStringWidth(text) / 2, y, 0xFFFFFF);
    }
}
