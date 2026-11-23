package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream MaidModelDetailsGui — detached preview with 1.7.10 inventory rendering. */
@SideOnly(Side.CLIENT)
public final class GuiMaidModelDetails extends GuiScreen {

    private static final int SIDEBAR = 132;
    private static final int BACK = 0;
    private static final int RESET = 1;
    private static final int WALK = 2;
    private static final int SIT = 3;
    private static final int EQUIPMENT = 4;
    private static final int[] SLOTS = { MaidInventory.HEAD, MaidInventory.CHEST, MaidInventory.LEGS,
        MaidInventory.FEET, MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND };
    private static final Item[] ITEMS = { Items.golden_helmet, Items.golden_chestplate, Items.golden_leggings,
        Items.golden_boots, Items.diamond_sword, Items.iron_sword };
    private static final String[] LABELS = { "helmet", "chest", "legs", "boots", "main_hand", "off_hand" };

    private final GuiMaidSkin parent;
    private final MaidModelEntry entry;
    private final EntityMaid preview;
    private boolean walking;
    private int scale = 80;
    private int panX;
    private int panY;
    private int lastX;
    private int lastY;
    private boolean dragging;
    private float yaw;
    private float pitch;

    public GuiMaidModelDetails(GuiMaidSkin parent, EntityMaid maid, MaidModelEntry entry) {
        this.parent = parent;
        this.entry = entry;
        this.preview = new EntityMaid(maid.worldObj);
        this.preview.onGround = true;
        this.preview.setSkinId(entry.id());
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(BACK, 4, 4, 60, 18, tr("back")));
        this.buttonList.add(new GuiButton(RESET, 68, 4, 60, 18, tr("reset")));
        this.buttonList.add(toggle(WALK, 0, tr("walk"), this.walking));
        this.buttonList.add(toggle(SIT, 1, tr("sit"), this.preview.isSitting()));
        for (int i = 0; i < SLOTS.length; i++) {
            this.buttonList.add(
                toggle(
                    EQUIPMENT + i,
                    i + 2,
                    tr(LABELS[i]),
                    this.preview.getMaidInventory()
                        .getStackInSlot(SLOTS[i]) != null));
        }
    }

    private GuiButton toggle(int id, int position, String label, boolean active) {
        return new GuiButton(
            id,
            4 + (position % 2) * 64,
            54 + (position / 2) * 20,
            60,
            18,
            active ? "\u00a7a" + label : label);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BACK -> this.mc.displayGuiScreen(this.parent);
            case RESET -> {
                this.scale = 80;
                this.panX = 0;
                this.panY = 0;
                this.yaw = 0;
                this.pitch = 0;
            }
            case WALK -> {
                this.walking = !this.walking;
                if (this.walking) {
                    this.preview.setSitting(false);
                }
                initGui();
            }
            case SIT -> {
                this.preview.setSitting(!this.preview.isSitting());
                if (this.preview.isSitting()) {
                    this.walking = false;
                }
                initGui();
            }
            default -> {
                int index = button.id - EQUIPMENT;
                MaidInventory inventory = this.preview.getMaidInventory();
                int slot = SLOTS[index];
                inventory.setInventorySlotContents(
                    slot,
                    inventory.getStackInSlot(slot) == null ? new ItemStack(ITEMS[index]) : null);
                initGui();
            }
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(this.parent);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        this.dragging = x >= SIDEBAR && y >= 18 && y < this.height - 16;
        this.lastX = x;
        this.lastY = y;
        super.mouseClicked(x, y, button);
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long held) {
        if (this.dragging) {
            int dx = x - this.lastX;
            int dy = y - this.lastY;
            if (button == 0) {
                this.yaw = (this.yaw + dx * 2.0F) % 360.0F;
                this.pitch = MathHelper.clamp_float(this.pitch - dy, -90, 90);
            } else if (button == 1) {
                this.panX = MathHelper.clamp_int(this.panX + dx, -this.width, this.width);
                this.panY = MathHelper.clamp_int(this.panY + dy, -this.height, this.height);
            }
        }
        this.lastX = x;
        this.lastY = y;
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta != 0 && Mouse.getEventX() * this.width / this.mc.displayWidth >= SIDEBAR) {
            this.scale = MathHelper.clamp_int(this.scale + (delta > 0 ? 8 : -8), 18, 240);
        }
    }

    @Override
    public void updateScreen() {
        this.preview.ticksExisted++;
        this.preview.prevLimbSwingAmount = this.preview.limbSwingAmount;
        this.preview.limbSwingAmount = this.walking ? 0.5F : 0.0F;
        this.preview.limbSwing += this.preview.limbSwingAmount;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0xFF17191D);
        drawModel();
        drawRect(0, 0, SIDEBAR, this.height, 0xFF21252B);
        drawRect(SIDEBAR, 0, this.width, 16, 0xFF282C34);
        drawRect(SIDEBAR, this.height - 16, this.width, this.height, 0xFF282C34);
        this.fontRendererObj.drawString(tr("model_details"), SIDEBAR + 6, 4, 0xAAAAAA);
        String caption = this.fontRendererObj.trimStringToWidth(this.entry.id(), this.width - SIDEBAR - 12);
        this.fontRendererObj.drawString(caption, SIDEBAR + 6, this.height - 12, 0xCACAD4);
        this.fontRendererObj
            .drawSplitString(tr("camera_controls"), SIDEBAR + 6, 21, this.width - SIDEBAR - 12, 0xAAAAAA);
        String name = MaidModelPacks.getDisplayName(this.entry.id());
        this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(name, 120), 6, 30, 0xFFFFFF);
        int y = 138;
        for (String description : this.entry.description()) {
            String line = MaidModelPacks.translate(description, "");
            for (String wrapped : this.fontRendererObj.listFormattedStringToWidth(line, 120)) {
                if (y + this.fontRendererObj.FONT_HEIGHT > this.height - 5) {
                    break;
                }
                this.fontRendererObj.drawString(wrapped, 6, y, 0xB8BAC0);
                y += this.fontRendererObj.FONT_HEIGHT + 2;
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawModel() {
        int guiScale = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(
                SIDEBAR * guiScale,
                16 * guiScale,
                (this.width - SIDEBAR) * guiScale,
                this.mc.displayHeight - 32 * guiScale);
            GL11.glTranslatef((this.width + SIDEBAR) / 2.0F + this.panX, this.height / 2.0F + 64 + this.panY, 50);
            GL11.glRotatef(this.pitch, 1, 0, 0);
            GL11.glRotatef(this.yaw, 0, 1, 0);
            GL11.glTranslatef(0, 0, -50);
            GuiInventory.func_147046_a(
                0,
                0,
                MathHelper.clamp_int(Math.round(this.scale * this.entry.itemScale()), 1, 360),
                0,
                0,
                this.preview);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static String tr(String key) {
        return GuiMaidSkin.translate(key);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
