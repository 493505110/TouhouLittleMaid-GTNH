package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code MaidSoundPackGui}. Built-in and custom packs use
 * 1.7.10 string sound events. This page applies the selected pack through
 * {@link MaidSoundPackMessage}, and previews each voice through the vanilla
 * sound engine.
 */
@SideOnly(Side.CLIENT)
public class GuiMaidSound extends GuiScreen {

    /** Voices offered on the preview side, as {category, event}. */
    private static final String[][] PREVIEWS = { { "mode", "idle" }, { "mode", "attack" }, { "mode", "farm" },
        { "ai", "hurt" }, { "ai", "tamed" }, { "ai", "death" }, { "ai", "find_target" }, { "environment", "morning" },
        { "environment", "night" }, { "environment", "rain" }, { "mode", "torch" }, { "other", "credit" } };

    private static final int PACK_ROW_HEIGHT = 40;
    private static final int PACK_ROW_GAP = 4;
    private static final int PREVIEW_WIDTH = 74;
    private static final int PREVIEW_HALF_HEIGHT = 8;

    private final EntityMaid maid;
    private List<String> packs = MaidSoundPacks.getAll();
    private int packOffset;
    private int startX;
    private int startY;

    public GuiMaidSound(EntityMaid maid) {
        this.maid = maid;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.startX = (this.width - 400) / 2;
        this.startY = (this.height - 220) / 2;
        this.packs = MaidSoundPacks.getAll();
        this.packOffset = Math.min(this.packOffset, (Math.max(0, this.packs.size() - 1) / 4) * 4);
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, this.startX + 5, this.startY + 199, 20, 18, "<"));
        this.buttonList.add(new GuiButton(1, this.startX + 215, this.startY + 199, 20, 18, ">"));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        drawRect(this.startX, this.startY, this.startX + 240, this.startY + 220, 0xFF2A2A2A);
        drawRect(this.startX + 242, this.startY, this.startX + 400, this.startY + 220, 0xFF2A2A2A);

        this.drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocal("gui.touhou_little_maid.custom_sound.pack.title"),
            this.startX + 120,
            this.startY + 6,
            0xFFFFFF);
        this.drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocal("gui.touhou_little_maid.custom_sound.sounds.preview"),
            this.startX + 321,
            this.startY + 6,
            0xFFFFFF);

        String selected = this.maid.getSoundPackId();
        for (int i = this.packOffset; i < Math.min(this.packs.size(), this.packOffset + 4); i++) {
            String pack = this.packs.get(i);
            int rowY = this.packRowY(i - this.packOffset);
            boolean hovered = isInside(mouseX, mouseY, this.startX + 5, rowY, 230, PACK_ROW_HEIGHT);
            int background = pack.equals(selected) ? 0xFF5A5A5A : hovered ? 0xFF4A4A4A : 0xFF3A3A3A;
            drawRect(this.startX + 5, rowY, this.startX + 235, rowY + PACK_ROW_HEIGHT, background);
            var info = MaidSoundResourcePack.info(pack);
            String name = info == null
                ? StatCollector.translateToLocal("gui.touhou_little_maid.sound.pack_name." + pack)
                : MaidModelPacks.translate(info.name(), pack);
            this.fontRendererObj.drawString(
                this.fontRendererObj.trimStringToWidth(name, 220),
                this.startX + 10,
                rowY + 6,
                0xFFFFFF,
                false);
            this.fontRendererObj.drawString(pack, this.startX + 10, rowY + 20, 0xAAAAAA, false);
        }

        for (int i = 0; i < PREVIEWS.length; i++) {
            int x = this.previewX(i);
            int y = this.previewY(i);
            boolean hovered = isInside(mouseX, mouseY, x, y, PREVIEW_WIDTH, PREVIEW_HALF_HEIGHT * 2);
            if (hovered) {
                drawRect(x - 1, y - 1, x + PREVIEW_WIDTH, y + PREVIEW_HALF_HEIGHT * 2 - 1, 0xFF555555);
            }
            this.fontRendererObj.drawString(
                StatCollector.translateToLocal("gui.touhou_little_maid.sound.preview." + PREVIEWS[i][1]),
                x,
                y,
                0xDDDDDD,
                false);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.packOffset = Math.max(0, this.packOffset - 4);
        } else if (button.id == 1 && this.packOffset + 4 < this.packs.size()) {
            this.packOffset += 4;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            for (int i = this.packOffset; i < Math.min(this.packs.size(), this.packOffset + 4); i++) {
                if (isInside(
                    mouseX,
                    mouseY,
                    this.startX + 5,
                    this.packRowY(i - this.packOffset),
                    230,
                    PACK_ROW_HEIGHT)) {
                    selectPack(this.packs.get(i));
                    return;
                }
            }
            for (int i = 0; i < PREVIEWS.length; i++) {
                if (isInside(
                    mouseX,
                    mouseY,
                    this.previewX(i),
                    this.previewY(i),
                    PREVIEW_WIDTH,
                    PREVIEW_HALF_HEIGHT * 2)) {
                    preview(PREVIEWS[i][0], PREVIEWS[i][1]);
                    return;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private int packRowY(int index) {
        return this.startY + 20 + index * (PACK_ROW_HEIGHT + PACK_ROW_GAP);
    }

    private int previewX(int index) {
        return this.startX + 250 + (index % 2) * (PREVIEW_WIDTH + 8);
    }

    private int previewY(int index) {
        return this.startY + 24 + (index / 2) * (PREVIEW_HALF_HEIGHT * 2 + 2);
    }

    private static boolean isInside(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private void selectPack(String pack) {
        this.maid.setSoundPackId(pack);
        CommonProxy.NETWORK.sendToServer(new MaidSoundPackMessage(this.maid.getEntityId(), pack));
    }

    private void preview(String category, String event) {
        String name = MaidSoundPacks.soundName(this.maid.getSoundPackId(), category, event);
        this.mc.thePlayer.playSound(name, 1.0F, 1.0F);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
