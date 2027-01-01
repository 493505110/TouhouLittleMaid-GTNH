package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;
import com.github.tartaricacid.touhoulittlemaid.util.WChessUtil;

/**
 * PORT: upstream {@code TileEntityWChessRenderer}. Uses the bedrock board and
 * piece models; piece bones are looked up by the upstream piece index.
 */
public class TileEntityWChessRenderer extends TileEntitySpecialRenderer {

    private static final float CELL = 0.25F;
    private static final String[] BONES = new String[23];

    static {
        BONES[8] = "KING_W";
        BONES[9] = "QUEEN_W";
        BONES[10] = "ROOK_W";
        BONES[11] = "BISHOP_W";
        BONES[12] = "KNIGHT_W";
        BONES[13] = "PAWN_W";
        BONES[16] = "KING_B";
        BONES[17] = "QUEEN_B";
        BONES[18] = "ROOK_B";
        BONES[19] = "BISHOP_B";
        BONES[20] = "KNIGHT_B";
        BONES[21] = "PAWN_B";
    }

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityWChess)) {
            return;
        }
        TileEntityWChess chess = (TileEntityWChess) tile;
        GeoModel board = StaticGeoModelLoader.get("wchess");
        GeoModel pieces = StaticGeoModelLoader.get("wchess_pieces");
        if (board == null) {
            renderPlaceholder(chess, x, y, z);
            BoardResultRenderer.render(chess, x, y, z);
            return;
        }

        GL11.glPushMatrix();
        BoardRenderTransform.apply(x, y, z, chess.getFacing());
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        GL11.glPushMatrix();
        GL11.glTranslated(0.5D, 0, 0.5D);
        StaticGeoModelRenderer.render(board, StaticGeoModelLoader.texture("wchess"));
        GL11.glPopMatrix();

        if (pieces != null && BoardResultRenderer.inPieceRange(chess)) {
            byte[] squares = chess.getChessData().squares;
            for (int rank = Position.RANK_TOP; rank <= Position.RANK_BOTTOM; rank++) {
                for (int file = Position.FILE_LEFT; file <= Position.FILE_RIGHT; file++) {
                    int square = Position.COORD_XY(file, rank);
                    byte piece = squares[square];
                    if (WChessUtil.isWhite(piece) || WChessUtil.isBlack(piece)) {
                        GL11.glPushMatrix();
                        try {
                            // Use the same local coordinates as WChessUtil#getClickPosition.
                            GL11.glTranslatef(
                                -0.375F + (file - Position.FILE_LEFT) * CELL,
                                0.125F,
                                -0.375F + (rank - Position.RANK_TOP) * CELL);
                            GL11.glScalef(0.9F, 0.9F, 0.9F);
                            StaticGeoModelRenderer
                                .renderBone(pieces, BONES[piece], StaticGeoModelLoader.texture("wchess_pieces"));
                            if (square == chess.getSelectChessPoint()) {
                                StaticGeoModelRenderer
                                    .renderBone(pieces, "SELECT", StaticGeoModelLoader.texture("wchess_pieces"));
                            }
                        } finally {
                            GL11.glPopMatrix();
                        }
                    }
                }
            }
        }

        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
        BoardResultRenderer.render(chess, x, y, z);
    }

    private void renderPlaceholder(TileEntityWChess chess, double x, double y, double z) {
        GL11.glPushMatrix();
        BoardRenderTransform.apply(x, y + 0.13D, z, chess.getFacing());
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Tessellator tessellator = Tessellator.instance;
        float originX = -1.0F;
        float originZ = -1.0F;

        for (int file = Position.FILE_LEFT; file <= Position.FILE_RIGHT; file++) {
            for (int rank = Position.RANK_TOP; rank <= Position.RANK_BOTTOM; rank++) {
                float px = originX + (file - Position.FILE_LEFT) * CELL;
                float pz = originZ + (rank - Position.RANK_TOP) * CELL;
                boolean light = (file + rank) % 2 == 0;
                tessellator.startDrawingQuads();
                if (light) {
                    tessellator.setColorRGBA_F(0.93F, 0.87F, 0.74F, 0.98F);
                } else {
                    tessellator.setColorRGBA_F(0.45F, 0.32F, 0.20F, 0.98F);
                }
                tessellator.addVertex(px, 0.0D, pz);
                tessellator.addVertex(px, 0.0D, pz + CELL);
                tessellator.addVertex(px + CELL, 0.0D, pz + CELL);
                tessellator.addVertex(px + CELL, 0.0D, pz);
                tessellator.draw();
            }
        }

        if (BoardResultRenderer.inPieceRange(chess)) {
            byte[] squares = chess.getChessData().squares;
            drawPieces(tessellator, squares, true);
            drawPieces(tessellator, squares, false);
        }

        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    private void drawPieces(Tessellator tessellator, byte[] squares, boolean white) {
        tessellator.startDrawingQuads();
        if (white) {
            tessellator.setColorRGBA_F(0.97F, 0.97F, 0.97F, 1.0F);
        } else {
            tessellator.setColorRGBA_F(0.08F, 0.08F, 0.08F, 1.0F);
        }
        float radius = 0.09F;
        for (int file = Position.FILE_LEFT; file <= Position.FILE_RIGHT; file++) {
            for (int rank = Position.RANK_TOP; rank <= Position.RANK_BOTTOM; rank++) {
                byte piece = squares[Position.COORD_XY(file, rank)];
                if (piece == 0 || WChessUtil.isWhite(piece) != white) {
                    continue;
                }
                float px = -1.0F + (file - Position.FILE_LEFT) * CELL + CELL / 2.0F;
                float pz = -1.0F + (rank - Position.RANK_TOP) * CELL + CELL / 2.0F;
                tessellator.addVertex(px - radius, 0.002D, pz - radius);
                tessellator.addVertex(px - radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz - radius);
            }
        }
        tessellator.draw();
    }
}
