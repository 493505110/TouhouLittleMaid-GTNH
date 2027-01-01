package com.github.tartaricacid.touhoulittlemaid.client.event;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream client/tooltip/ClientBoardStateTooltip — GTNHLib supplies the 1.7.10 tooltip render hook.
public final class BoardStateTooltip {

    @SubscribeEvent
    public void onRenderTooltip(RenderTooltipEvent event) {
        if (event.alternativeRenderer != null || !GuiScreen.isShiftKeyDown()
            || event.itemStack == null
            || !(event.itemStack.getItem() instanceof ItemBoardState)) {
            return;
        }
        addPreview(event);
    }

    private static void addPreview(RenderTooltipEvent event) {
        String[] state = ItemBoardState.getState(event.itemStack);
        if (state != null && !state[0].isBlank() && state[0].length() <= 1024) {
            try {
                Preview preview = createPreview(
                    event.itemStack,
                    state[0].trim()
                        .replaceAll("\\s+", " "));
                event.alternativeRenderer = lines -> render(event, lines, preview);
            } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {
                // Leave the normal tooltip visible for unsupported or malformed puzzle data.
            }
        }
    }

    private static Preview createPreview(ItemStack stack, String data) {
        if (stack.getItem() == ModItems.GOMOKU_BOARD_STATE) {
            int[][] board = GomokuCodec.decode(data)
                .board();
            return new Preview("gomoku", 151, 151, 0.5F, () -> {
                for (int y = 0; y < 15; y++) {
                    for (int x = 0; x < 15; x++) {
                        int stone = board[x][y];
                        if (stone == Point.BLACK || stone == Point.WHITE) {
                            blit(1 + x * 10, 1 + y * 10, 0, stone == Point.BLACK ? 151 : 160, 9, 9);
                        }
                    }
                }
            });
        }
        if (stack.getItem() == ModItems.CCHESS_BOARD_STATE) {
            var position = new com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position();
            position.fromFen(data);
            return new Preview(
                "xiangqi",
                128,
                126,
                1.0F,
                () -> drawPieces(position.squares, 3, 3, 9, 10, -1, 13, 11, 126));
        }
        var position = new com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position();
        position.fromFen(data);
        return new Preview("chess", 204, 204, 0.5F, () -> drawPieces(position.squares, 4, 0, 8, 8, 6, 24, 24, 204));
    }

    private static void drawPieces(byte[] squares, int startX, int startY, int cols, int rows, int offset, int step,
        int size, int spriteY) {
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int piece = squares[(startY + y) * 16 + startX + x];
                if (piece >= 8) {
                    blit(
                        offset + x * step,
                        offset + y * step,
                        (piece & 7) * size,
                        spriteY + ((piece & 16) != 0 ? size : 0),
                        size,
                        size);
                }
            }
        }
    }

    private static void render(RenderTooltipEvent event, List<String> lines, Preview preview) {
        String hint = StatCollector.translateToLocal("board_state.touhou_little_maid.show_picture");
        List<String> text = lines.stream()
            .filter(line -> !line.endsWith(hint))
            .toList();
        int width = (int) Math.ceil(preview.width * preview.scale);
        for (String line : text) {
            width = Math.max(width, event.font.getStringWidth(line));
        }
        int textHeight = text.size() * 10 + 2;
        float scale = Math.min(preview.scale, Math.max(1, event.gui.height - textHeight - 12) / (float) preview.height);
        int height = textHeight + (int) Math.ceil(preview.height * scale) + 2;
        int x = event.x + 12;
        if (x + width + 5 > event.gui.width) {
            x = Math.max(5, event.x - width - 12);
        }
        int y = Math.max(5, Math.min(event.y - 12, event.gui.height - height - 5));
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 300);
            Gui.drawRect(-4, -4, width + 4, height + 4, event.borderStart);
            Gui.drawRect(-3, -3, width + 3, height + 3, event.backgroundStart);
            for (int i = 0; i < text.size(); i++) {
                event.font.drawStringWithShadow(text.get(i), 0, i * 10, 0xFFFFFF);
            }
            GL11.glTranslatef(1, textHeight, 0);
            GL11.glScalef(scale, scale, 1);
            GL11.glColor4f(1, 1, 1, 1);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/gui/" + preview.game + ".png"));
            blit(0, 0, 0, 0, preview.width, preview.height);
            preview.drawPieces.run();
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void blit(int x, int y, int u, int v, int width, int height) {
        Gui.func_146110_a(x, y, u, v, width, height, 256, 256);
    }

    private record Preview(String game, int width, int height, float scale, Runnable drawPieces) {}
}
