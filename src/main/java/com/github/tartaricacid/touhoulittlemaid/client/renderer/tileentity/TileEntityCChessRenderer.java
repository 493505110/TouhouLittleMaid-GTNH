package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.util.CChessUtil;

/**
 * PORT: upstream {@code TileEntityCChessRenderer}. Uses the bedrock board and
 * piece models; piece bones are looked up by the upstream piece index.
 */
public class TileEntityCChessRenderer extends TileEntitySpecialRenderer {

    private static final float CELL = 0.304F;
    private static final String[] BONES = new String[23];

    static {
        BONES[8] = "ShuaiRed";
        BONES[9] = "ShiRed";
        BONES[10] = "XiangRed";
        BONES[11] = "MaRed";
        BONES[12] = "JuRed";
        BONES[13] = "PaoRed";
        BONES[14] = "BingRed";
        BONES[16] = "JiangBlack";
        BONES[17] = "ShiBlack";
        BONES[18] = "XiangBlack";
        BONES[19] = "MaBlack";
        BONES[20] = "JuBlack";
        BONES[21] = "PaoBlack";
        BONES[22] = "ZuBlack";
    }

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityCChess)) {
            return;
        }
        TileEntityCChess chess = (TileEntityCChess) tile;
        GeoModel board = StaticGeoModelLoader.get("cchess");
        GeoModel pieces = StaticGeoModelLoader.get("cchess_pieces");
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
        // The top-face atlas runs opposite the logical grid and reset coordinates, independently of facing.
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        StaticGeoModelRenderer.render(board, StaticGeoModelLoader.texture("cchess"));
        GL11.glPopMatrix();

        if (pieces != null && BoardResultRenderer.inPieceRange(chess)) {
            byte[] squares = chess.getChessData().squares;
            for (int rank = Position.RANK_TOP; rank <= Position.RANK_BOTTOM; rank++) {
                for (int file = Position.FILE_LEFT; file <= Position.FILE_RIGHT; file++) {
                    int square = Position.COORD_XY(file, rank);
                    byte piece = squares[square];
                    if (CChessUtil.isRed(piece) || CChessUtil.isBlack(piece)) {
                        GL11.glPushMatrix();
                        try {
                            // Use the same local coordinates as CChessUtil#getClickPosition.
                            GL11.glTranslatef(
                                -0.865F + (file - Position.FILE_LEFT) * CELL,
                                0.125F,
                                -0.87F + (rank - Position.RANK_TOP) * CELL);
                            // Turn the glyph toward red around the piece's own center.
                            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                            StaticGeoModelRenderer
                                .renderBone(pieces, BONES[piece], StaticGeoModelLoader.texture("cchess_pieces"));
                            if (square == chess.getSelectChessPoint()) {
                                StaticGeoModelRenderer
                                    .renderBone(pieces, "Selected", StaticGeoModelLoader.texture("cchess_pieces"));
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

    private void renderPlaceholder(TileEntityCChess chess, double x, double y, double z) {
        GL11.glPushMatrix();
        BoardRenderTransform.apply(x, y + 0.13D, z, chess.getFacing());
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Tessellator tessellator = Tessellator.instance;
        float originX = -1.365F;
        float originZ = -1.370F;

        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(0.91F, 0.82F, 0.62F, 0.95F);
        tessellator.addVertex(originX - 0.06F, 0.0D, originZ - 0.06F);
        tessellator.addVertex(originX - 0.06F, 0.0D, originZ + 9 * CELL + 0.06F);
        tessellator.addVertex(originX + 8 * CELL + 0.06F, 0.0D, originZ + 9 * CELL + 0.06F);
        tessellator.addVertex(originX + 8 * CELL + 0.06F, 0.0D, originZ - 0.06F);
        tessellator.draw();

        tessellator.startDrawing(GL11.GL_LINES);
        tessellator.setColorRGBA_F(0.35F, 0.25F, 0.15F, 1.0F);
        for (int i = 0; i < 9; i++) {
            float px = originX + i * CELL;
            tessellator.addVertex(px, 0.001D, originZ);
            tessellator.addVertex(px, 0.001D, originZ + 9 * CELL);
        }
        for (int j = 0; j < 10; j++) {
            float pz = originZ + j * CELL;
            tessellator.addVertex(originX, 0.001D, pz);
            tessellator.addVertex(originX + 8 * CELL, 0.001D, pz);
        }
        tessellator.draw();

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

    private void drawPieces(Tessellator tessellator, byte[] squares, boolean red) {
        tessellator.startDrawingQuads();
        if (red) {
            tessellator.setColorRGBA_F(0.75F, 0.10F, 0.10F, 1.0F);
        } else {
            tessellator.setColorRGBA_F(0.10F, 0.10F, 0.10F, 1.0F);
        }
        float radius = 0.11F;
        for (int file = Position.FILE_LEFT; file <= Position.FILE_RIGHT; file++) {
            for (int rank = Position.RANK_TOP; rank <= Position.RANK_BOTTOM; rank++) {
                byte piece = squares[Position.COORD_XY(file, rank)];
                if (piece == 0 || CChessUtil.isRed(piece) != red) {
                    continue;
                }
                float px = -1.365F + (file - Position.FILE_LEFT) * CELL;
                float pz = -1.370F + (rank - Position.RANK_TOP) * CELL;
                tessellator.addVertex(px - radius, 0.002D, pz - radius);
                tessellator.addVertex(px - radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz - radius);
            }
        }
        tessellator.draw();
    }
}
