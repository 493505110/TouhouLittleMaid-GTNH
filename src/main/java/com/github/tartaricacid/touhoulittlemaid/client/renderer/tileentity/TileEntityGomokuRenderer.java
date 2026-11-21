package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;

/**
 * PORT: upstream {@code TileEntityGomokuRenderer}. Uses the bedrock board and
 * piece models through the vendored GeckoLib 4 parser. Falls back to the flat
 * placeholder if the models cannot be loaded.
 */
public class TileEntityGomokuRenderer extends TileEntitySpecialRenderer {

    private static final float CELL = 0.1316F;
    private static final float ORIGIN = 0.115F;
    private static final float BOARD_MIN = ORIGIN - 4 * CELL - 0.05F;
    private static final float BOARD_MAX = ORIGIN + 10 * CELL + 0.05F;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityGomoku)) {
            return;
        }
        TileEntityGomoku gomoku = (TileEntityGomoku) tile;
        GeoModel board = StaticGeoModelLoader.get("gomoku");
        GeoModel piece = StaticGeoModelLoader.get("gomoku_piece");
        if (board == null) {
            renderPlaceholder(gomoku, x, y, z);
            return;
        }

        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        GL11.glPushMatrix();
        GL11.glTranslated(0.5D, 1.5D, 0.5D);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        StaticGeoModelRenderer.render(board, StaticGeoModelLoader.texture("gomoku"));
        GL11.glPopMatrix();

        if (piece != null) {
            GL11.glPushMatrix();
            GL11.glTranslated(0.5D, 1.5D, 0.5D);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glTranslated(0.92D, -0.1D, -1.055D);
            int[][] data = gomoku.getChessData();
            for (int[] row : data) {
                for (int j = 0; j < data[0].length; j++) {
                    GL11.glTranslatef(0.0F, 0.0F, CELL);
                    int type = row[j];
                    if (type == Point.BLACK) {
                        StaticGeoModelRenderer.render(piece, StaticGeoModelLoader.texture("gomoku_black_piece"));
                    } else if (type == Point.WHITE) {
                        StaticGeoModelRenderer.render(piece, StaticGeoModelLoader.texture("gomoku_white_piece"));
                    }
                }
                GL11.glTranslatef(-CELL, 0.0F, -1.974F);
            }
            GL11.glPopMatrix();
        }

        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    private void renderPlaceholder(TileEntityGomoku gomoku, double x, double y, double z) {
        GL11.glPushMatrix();
        GL11.glTranslated(x, y + 0.13D, z);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Tessellator tessellator = Tessellator.instance;

        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(0.88F, 0.78F, 0.57F, 0.95F);
        tessellator.addVertex(BOARD_MIN, 0.0D, BOARD_MIN);
        tessellator.addVertex(BOARD_MIN, 0.0D, BOARD_MAX);
        tessellator.addVertex(BOARD_MAX, 0.0D, BOARD_MAX);
        tessellator.addVertex(BOARD_MAX, 0.0D, BOARD_MIN);
        tessellator.draw();

        tessellator.startDrawing(GL11.GL_LINES);
        tessellator.setColorRGBA_F(0.35F, 0.25F, 0.15F, 1.0F);
        for (int i = 0; i < 15; i++) {
            float p = ORIGIN + (i - 4) * CELL;
            tessellator.addVertex(BOARD_MIN + 0.05D, 0.001D, p);
            tessellator.addVertex(BOARD_MAX - 0.05D, 0.001D, p);
            tessellator.addVertex(p, 0.001D, BOARD_MIN + 0.05D);
            tessellator.addVertex(p, 0.001D, BOARD_MAX - 0.05D);
        }
        tessellator.draw();

        int[][] data = gomoku.getChessData();
        drawPieces(tessellator, data, Point.BLACK, 0.05F, 0.05F, 0.05F);
        drawPieces(tessellator, data, Point.WHITE, 0.95F, 0.95F, 0.95F);

        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    private void drawPieces(Tessellator tessellator, int[][] data, int type, float r, float g, float b) {
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(r, g, b, 1.0F);
        float radius = 0.045F;
        for (int i = 0; i < 15; i++) {
            for (int j = 0; j < 15; j++) {
                if (data[i][j] != type) {
                    continue;
                }
                float px = ORIGIN + (i - 4) * CELL;
                float pz = ORIGIN + (j - 4) * CELL;
                tessellator.addVertex(px - radius, 0.002D, pz - radius);
                tessellator.addVertex(px - radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz + radius);
                tessellator.addVertex(px + radius, 0.002D, pz - radius);
            }
        }
        tessellator.draw();
    }
}
