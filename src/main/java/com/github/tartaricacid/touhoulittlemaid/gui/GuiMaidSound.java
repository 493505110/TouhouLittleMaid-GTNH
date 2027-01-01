package com.github.tartaricacid.touhoulittlemaid.gui;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiConfirmOpenLink;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack.Info;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidSoundInstance;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/gui/sound/MaidSoundPackGui.java — native 1.7.10 controls and sound events.
@SideOnly(Side.CLIENT)
public class GuiMaidSound extends GuiScreen {

    private static final ResourceLocation ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_custom_sound.png");
    private static final int PACKS_PER_PAGE = 4;
    private static final int SOUNDS_PER_PAGE = 13;
    private final EntityMaid maid;
    private List<String> packs = MaidSoundPacks.getAll();
    private String selectedPack;
    private int packOffset;
    private int soundOffset;
    private int startX;
    private int startY;
    private long catalogRevision = -1;

    public GuiMaidSound(EntityMaid maid) {
        this.maid = maid;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.startX = (this.width - 400) / 2;
        this.startY = (this.height - 220) / 2;
        this.packs = MaidSoundPacks.getAll();
        this.catalogRevision = MaidSoundResourcePack.revision();
        this.packOffset = Math
            .min(this.packOffset, (Math.max(0, this.packs.size() - 1) / PACKS_PER_PAGE) * PACKS_PER_PAGE);
        if (this.selectedPack != null && !this.packs.contains(this.selectedPack)) {
            this.selectedPack = null;
            this.soundOffset = 0;
        }
        this.soundOffset = Math.min(
            this.soundOffset,
            (Math.max(
                0,
                MaidSoundResourcePack.events()
                    .size() - 1)
                / SOUNDS_PER_PAGE) * SOUNDS_PER_PAGE);
        this.buttonList.clear();
        add(0, 5, 201, 32, 16, "<", false, false);
        add(1, 203, 201, 32, 16, ">", false, false);
        for (int row = 0; row < PACKS_PER_PAGE && this.packOffset + row < this.packs.size(); row++) {
            String id = this.packs.get(this.packOffset + row);
            add(100 + row, 5, 19 + row * 45, 230, 43, "", false, id.equals(this.selectedPack));
        }
        if (this.selectedPack != null) {
            add(2, 245, 19, 110, 18, tr("gui.touhou_little_maid.custom_sound.pack.apply"), false, false);
            add(3, 358, 19, 18, 18, "", false, false).enabled = selectedUrl() != null && this.mc.gameSettings.chatLinks;
            add(4, 379, 19, 18, 18, "", false, false);
            add(5, 245, 201, 16, 16, "<", false, false);
            add(6, 381, 201, 16, 16, ">", false, false);
            for (int row = 0; row < SOUNDS_PER_PAGE && this.soundOffset + row < MaidSoundResourcePack.events()
                .size(); row++) {
                add(200 + row, 245, 41 + row * 12, 152, 12, "", row % 2 == 1, false);
            }
        }
    }

    private GuiButton add(int id, int x, int y, int width, int height, String text, boolean alternate,
        boolean selected) {
        GuiButton button = new FlatButton(
            id,
            this.startX + x,
            this.startY + y,
            width,
            height,
            text,
            alternate,
            selected);
        this.buttonList.add(button);
        return button;
    }

    private void refreshCatalog() {
        if (this.catalogRevision != MaidSoundResourcePack.revision()) {
            initGui();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        refreshCatalog();
        this.drawDefaultBackground();
        drawRect(this.startX, this.startY, this.startX + 240, this.startY + 220, 0xFF2A2A2A);
        drawRect(this.startX + 242, this.startY, this.startX + 400, this.startY + 220, 0xFF2A2A2A);
        this.drawCenteredString(
            this.fontRendererObj,
            tr("gui.touhou_little_maid.custom_sound.pack.title"),
            this.startX + 120,
            this.startY + 6,
            0xFFFFFF);
        this.drawCenteredString(
            this.fontRendererObj,
            tr("gui.touhou_little_maid.custom_sound.sounds.preview"),
            this.startX + 321,
            this.startY + 6,
            0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (int row = 0; row < PACKS_PER_PAGE && this.packOffset + row < this.packs.size(); row++) {
            drawPack(this.packs.get(this.packOffset + row), this.startX + 5, this.startY + 19 + row * 45);
        }
        drawPages(this.packOffset, this.packs.size(), PACKS_PER_PAGE, this.startX + 120);
        if (this.selectedPack != null) {
            for (int row = 0; row < SOUNDS_PER_PAGE && this.soundOffset + row < MaidSoundResourcePack.events()
                .size(); row++) {
                drawVoice(
                    MaidSoundResourcePack.events()
                        .get(this.soundOffset + row),
                    this.startX + 245,
                    this.startY + 41 + row * 12);
            }
            drawPages(
                this.soundOffset,
                MaidSoundResourcePack.events()
                    .size(),
                SOUNDS_PER_PAGE,
                this.startX + 321);
            this.mc.getTextureManager()
                .bindTexture(ICON);
            GL11.glColor4f(1, 1, 1, 1);
            drawTexturedModalRect(this.startX + 359, this.startY + 20, 0, 0, 16, 16);
            drawTexturedModalRect(this.startX + 380, this.startY + 20, 16, 0, 16, 16);
        }
        drawTooltips(mouseX, mouseY);
    }

    private void drawPack(String id, int x, int y) {
        Info info = MaidSoundResourcePack.info(id);
        if (info == null) {
            return;
        }
        GL11.glColor4f(1, 1, 1, 1);
        if (info.icon() == null) {
            this.mc.getTextureManager()
                .bindTexture(ICON);
            drawTexturedModalRect(x + 4, y + 5, 0, 16, 32, 32);
        } else {
            this.mc.getTextureManager()
                .bindTexture(info.icon());
            int frame = info.frame(System.currentTimeMillis() / 50L);
            func_146110_a(x + 4, y + 5, 0, frame * 32, 32, 32, 32, 32 * info.iconFrames());
        }
        boolean inUse = id.equals(this.maid.getSoundPackId());
        int available = inUse ? 163 : 181;
        String version = info.version()
            .isEmpty() ? "" : this.fontRendererObj.trimStringToWidth("\u00a7nv" + info.version(), 65);
        int versionWidth = this.fontRendererObj.getStringWidth(version);
        String title = this.fontRendererObj.trimStringToWidth(
            MaidSoundResourcePack.translate(info.name(), id)
                .replace("\n", " "),
            Math.max(18, available - (version.isEmpty() ? 0 : versionWidth + 5)));
        this.fontRendererObj.drawString(title, x + 42, y + 7, 0xFFFFFF, false);
        if (!version.isEmpty()) {
            this.fontRendererObj
                .drawString(version, x + 47 + this.fontRendererObj.getStringWidth(title), y + 7, 0x55FFFF, false);
        }
        int textY = y + 7;
        if (!info.authors()
            .isEmpty()) {
            textY += 10;
            String authors = String
                .join(tr("gui.touhou_little_maid.resources_download.author.delimiter"), info.authors());
            drawTrimmed(
                StatCollector.translateToLocalFormatted("gui.touhou_little_maid.resources_download.author", authors),
                x + 42,
                textY,
                available,
                0xFFAA00);
        }
        if (!info.date()
            .isEmpty()) {
            textY += 10;
            drawTrimmed(
                StatCollector.translateToLocalFormatted("gui.touhou_little_maid.skin.text.date", info.date()),
                x + 42,
                textY,
                available,
                0x55FF55);
        }
        if (inUse) {
            this.mc.getTextureManager()
                .bindTexture(ICON);
            GL11.glColor4f(1, 1, 1, 1);
            drawTexturedModalRect(x + 210, y + 13, 32, 0, 16, 16);
        }
    }

    private void drawVoice(String event, int x, int y) {
        String key = "button." + TouhouLittleMaid.MOD_ID + ".maid." + ("other.credit".equals(event) ? "credit" : event);
        String amount = MaidSoundResourcePack.soundCount(this.selectedPack, event) + "\u266b";
        int amountWidth = this.fontRendererObj.getStringWidth(amount);
        this.fontRendererObj.drawString("\u25b7", x + 5, y + 2, 0xE0E0E0, false);
        drawTrimmed(tr(key), x + 15, y + 2, 127 - amountWidth - 5, 0xFAFAFA);
        this.fontRendererObj.drawString(amount, x + 147 - amountWidth, y + 2, 0xCCCCCC, false);
    }

    private void drawTrimmed(String text, int x, int y, int width, int color) {
        this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(text, width), x, y, color, false);
    }

    private void drawPages(int offset, int count, int perPage, int x) {
        this.drawCenteredString(
            this.fontRendererObj,
            (offset / perPage + 1) + "/" + Math.max(1, (count + perPage - 1) / perPage),
            x,
            this.startY + 206,
            0xBBBBBB);
    }

    private void drawTooltips(int mouseX, int mouseY) {
        for (Object entry : this.buttonList) {
            GuiButton button = (GuiButton) entry;
            if (!contains(button, mouseX, mouseY)) {
                continue;
            }
            String tooltip = "";
            if (button.id >= 100 && button.id < 104) {
                int index = this.packOffset + button.id - 100;
                Info info = index < this.packs.size() ? MaidSoundResourcePack.info(this.packs.get(index)) : null;
                if (info != null) {
                    tooltip = MaidSoundResourcePack.translate(info.description(), "");
                }
            } else if (button.id == 3) {
                tooltip = tr("tooltips.touhou_little_maid.custom_sound.open_url");
            } else if (button.id == 4) {
                tooltip = tr("tooltips.touhou_little_maid.custom_sound.credit");
            } else if (button.id >= 200 && button.id < 213) {
                tooltip = tr("tooltips.touhou_little_maid.custom_sound.play_sound");
            }
            if (!tooltip.isEmpty()) {
                this.drawHoveringText(
                    this.fontRendererObj.listFormattedStringToWidth(
                        tooltip.replace("\\n", "\n"),
                        Math.min(280, Math.max(100, this.width - 24))),
                    mouseX,
                    mouseY,
                    this.fontRendererObj);
            }
            return;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        refreshCatalog();
        if (button.id == 0) {
            this.packOffset = Math.max(0, this.packOffset - PACKS_PER_PAGE);
        } else if (button.id == 1) {
            if (this.packOffset + PACKS_PER_PAGE < this.packs.size()) {
                this.packOffset += PACKS_PER_PAGE;
            }
        } else if (button.id >= 100 && button.id < 104) {
            int index = this.packOffset + button.id - 100;
            if (index < this.packs.size()) {
                this.selectedPack = this.packs.get(index);
                this.soundOffset = 0;
            }
        } else if (this.selectedPack != null) {
            if (button.id == 2 && MaidSoundPacks.exists(this.selectedPack)) {
                this.maid.setSoundPackId(this.selectedPack);
                CommonProxy.NETWORK.sendToServer(new MaidSoundPackMessage(this.maid.getEntityId(), this.selectedPack));
            } else if (button.id == 3) {
                openSelectedUrl();
                return;
            } else if (button.id == 4) {
                preview("other.credit");
            } else if (button.id == 5) {
                this.soundOffset = Math.max(0, this.soundOffset - SOUNDS_PER_PAGE);
            } else if (button.id == 6 && this.soundOffset + SOUNDS_PER_PAGE < MaidSoundResourcePack.events()
                .size()) {
                    this.soundOffset += SOUNDS_PER_PAGE;
                } else if (button.id >= 200 && button.id < 213) {
                    int index = this.soundOffset + button.id - 200;
                    if (index < MaidSoundResourcePack.events()
                        .size()) {
                        preview(
                            MaidSoundResourcePack.events()
                                .get(index));
                    }
                }
        }
        initGui();
    }

    private void preview(String event) {
        if (this.selectedPack == null || !MaidSoundPacks.exists(this.selectedPack)) {
            return;
        }
        String[] parts = event.split("\\.", 2);
        if (parts.length == 2) {
            MaidSoundInstance.play(MaidSoundPacks.soundName(this.selectedPack, parts[0], parts[1]), this.maid, true);
        }
    }

    private URI selectedUrl() {
        if (this.selectedPack == null) {
            return null;
        }
        Info info = MaidSoundResourcePack.info(this.selectedPack);
        if (info == null || info.url()
            .isEmpty()) {
            return null;
        }
        try {
            URI uri = URI.create(info.url());
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                && uri.getRawAuthority() != null ? uri : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void openSelectedUrl() {
        URI uri = selectedUrl();
        if (uri == null || !this.mc.gameSettings.chatLinks) {
            return;
        }
        this.mc.displayGuiScreen(new GuiConfirmOpenLink((accepted, id) -> {
            if (accepted) {
                try {
                    Desktop.getDesktop()
                        .browse(uri);
                } catch (IOException | RuntimeException error) {
                    TouhouLittleMaid.LOGGER.warn("Failed to open voice pack link {}", uri, error);
                }
            }
            this.mc.displayGuiScreen(this);
        }, uri.toString(), 0, false));
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static boolean contains(GuiButton button, int x, int y) {
        return button.visible && x >= button.xPosition
            && y >= button.yPosition
            && x < button.xPosition + button.width
            && y < button.yPosition + button.height;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static final class FlatButton extends GuiButton {

        private final boolean alternate;
        private final boolean selected;

        private FlatButton(int id, int x, int y, int width, int height, String text, boolean alternate,
            boolean selected) {
            super(id, x, y, width, height, text);
            this.alternate = alternate;
            this.selected = selected;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!this.visible) {
                return;
            }
            drawRect(
                this.xPosition,
                this.yPosition,
                this.xPosition + this.width,
                this.yPosition + this.height,
                this.alternate ? 0x5F9E9E9E : 0xFF434242);
            if (this.selected || contains(this, mouseX, mouseY)) {
                int right = this.xPosition + this.width, bottom = this.yPosition + this.height;
                drawRect(this.xPosition, this.yPosition, right, this.yPosition + 1, 0xFFF3EFE0);
                drawRect(this.xPosition, bottom - 1, right, bottom, 0xFFF3EFE0);
                drawRect(this.xPosition, this.yPosition + 1, this.xPosition + 1, bottom - 1, 0xFFF3EFE0);
                drawRect(right - 1, this.yPosition + 1, right, bottom - 1, 0xFFF3EFE0);
            }
            this.drawCenteredString(
                mc.fontRenderer,
                this.displayString,
                this.xPosition + this.width / 2,
                this.yPosition + (this.height - 8) / 2,
                this.enabled ? 0xE0E0E0 : 0x777777);
        }
    }
}
