package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelDetailsFrame;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelDetailsToggle;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream client/gui/entity/detail/MaidModelDetailsGui — detached preview with a GL11 camera. */
@SideOnly(Side.CLIENT)
public final class GuiMaidModelDetails extends GuiScreen {

    private static final int SIDEBAR = 132;
    private static final int BACK = 0;
    private static final int RESET = 1;
    private static final int WALK = 2;
    private static final int SIT = 3;
    private static final int BEG = 4;
    private static final int RIDE = 5;
    private static final int FLOOR = 6;
    private static final int EQUIPMENT = 7;
    private static final int CLOSE = 13;
    private static final float DEFAULT_PITCH = 0.0F;
    private static final String STOOL_MODEL = "touhou_little_maid:low_stool";
    private static final ResourceLocation FLOOR_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/entity/debug_floor.png");
    private static final int[] SLOTS = { MaidInventory.HEAD, MaidInventory.CHEST, MaidInventory.LEGS,
        MaidInventory.FEET, MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND };
    private static final Item[] ITEMS = { Items.golden_helmet, Items.golden_chestplate, Items.golden_leggings,
        Items.golden_boots, Items.diamond_sword, Items.iron_sword };
    private static final String[] LABELS = { "helmet", "chest", "legs", "boots", "main_hand", "off_hand" };

    private final GuiMaidSkin parent;
    private MaidModelEntry entry;
    private long resourceRevision = MaidModelPacks.revision();
    private final EntityMaid preview;
    private final EntityChair stool;
    private boolean walking;
    private boolean showFloor = true;
    private float scale = 80;
    private int panX;
    private int panY = 25;
    private int lastX;
    private int lastY;
    private boolean dragging;
    private float yaw = 145.0F;
    private final ModelDetailsFrame frame = new ModelDetailsFrame();
    private float pitch = DEFAULT_PITCH;

    public GuiMaidModelDetails(GuiMaidSkin parent, World world, MaidModelEntry entry) {
        this.parent = parent;
        this.entry = entry;
        this.preview = new EntityMaid(world);
        this.preview.setHealth(this.preview.getMaxHealth());
        this.preview.onGround = true;
        this.preview.setSkinId(entry.id());
        this.stool = new EntityChair(world);
        this.stool.setModelId(STOOL_MODEL);
        this.stool.setMountedHeight(
            ChairModelLoader.getInfo(STOOL_MODEL)
                .getMountedHeight());
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.buttonList
            .add(new TextureButton(CLOSE, this.width - 15, 0, 15, 15, 0, 24, 15, ModelDetailsFrame.TEXTURE, null));
        this.buttonList
            .add(new TextureButton(FLOOR, this.width - 30, 0, 15, 15, 30, 24, 15, ModelDetailsFrame.TEXTURE, null));
        this.buttonList
            .add(new TextureButton(BACK, this.width - 45, 0, 15, 15, 15, 24, 15, ModelDetailsFrame.TEXTURE, null));
        this.buttonList.add(toggle(BEG, 0, "beg", this.preview.isBegging()));
        this.buttonList.add(toggle(WALK, 1, "walk", this.walking));
        this.buttonList.add(toggle(SIT, 2, "sit", this.preview.isSitting()));
        this.buttonList.add(toggle(RIDE, 3, "ride", this.preview.ridingEntity == this.stool));
        for (int i = 0; i < SLOTS.length; i++) {
            String label = switch (i) {
                case 1 -> "chest_plate";
                case 2 -> "leggings";
                default -> LABELS[i];
            };
            this.buttonList.add(
                toggle(
                    EQUIPMENT + i,
                    i + 4,
                    label,
                    this.preview.getMaidInventory()
                        .getStackInSlot(SLOTS[i]) != null));
        }
    }

    private GuiButton toggle(int id, int position, String label, boolean active) {
        return new ModelDetailsToggle(id, 2, 17 + 13 * position, label, active);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BACK -> this.mc.displayGuiScreen(this.parent);
            case CLOSE -> this.mc.thePlayer.closeScreen();
            case RESET -> {
                this.scale = 80;
                this.panX = 0;
                this.panY = 25;
                this.yaw = 145.0F;
                this.pitch = DEFAULT_PITCH;
            }
            case WALK -> {
                this.walking = !this.walking;
                if (this.walking) {
                    this.preview.setSitting(false);
                    setRiding(false);
                }
                initGui();
            }
            case SIT -> {
                this.preview.setSitting(!this.preview.isSitting());
                if (this.preview.isSitting()) {
                    this.walking = false;
                    this.preview.setBegging(false);
                    setRiding(false);
                }
                initGui();
            }
            case BEG -> {
                boolean begging = !this.preview.isBegging();
                this.preview.setBegging(begging);
                if (begging) {
                    this.preview.setSitting(false);
                    setRiding(false);
                }
                initGui();
            }
            case RIDE -> {
                boolean riding = this.preview.ridingEntity == null;
                setRiding(riding);
                if (riding) {
                    this.walking = false;
                    this.preview.setBegging(false);
                    this.preview.setSitting(false);
                }
                initGui();
            }
            case FLOOR -> {
                this.showFloor = !this.showFloor;
                initGui();
            }
            default -> {
                int index = button.id - EQUIPMENT;
                if (index < 0 || index >= SLOTS.length) return;
                MaidInventory inventory = this.preview.getMaidInventory();
                int slot = SLOTS[index];
                inventory.setInventorySlotContents(
                    slot,
                    inventory.getStackInSlot(slot) == null ? new ItemStack(ITEMS[index]) : null);
                initGui();
            }
        }
    }

    private void setRiding(boolean riding) {
        // These preview entities are detached. Mounting in the world would trigger dismount logic and events.
        this.preview.ridingEntity = riding ? this.stool : null;
        this.stool.riddenByEntity = riding ? this.preview : null;
    }

    @Override
    public void onGuiClosed() {
        setRiding(false);
        super.onGuiClosed();
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(this.parent);
        } else if (key == Keyboard.KEY_R) {
            actionPerformed(new GuiButton(RESET, 0, 0, ""));
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        this.dragging = (button == 0 || button == 1) && ModelDetailsFrame.inView(this.width, this.height, x, y);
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
                this.yaw = (this.yaw + dx) % 360.0F;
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
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0 || button == 1) this.dragging = false;
        super.mouseMovedOrUp(x, y, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (delta != 0 && ModelDetailsFrame.inView(this.width, this.height, x, y)) {
            this.scale = MathHelper.clamp_float(this.scale * (delta > 0 ? 1.07F : 0.93F), 18, 360);
        }
    }

    private boolean refreshResources() {
        if (this.resourceRevision == MaidModelPacks.revision()) return true;
        this.resourceRevision = MaidModelPacks.revision();
        if (!MaidModelPacks.exists(this.entry.id())) {
            if (this.mc.currentScreen == this) this.mc.displayGuiScreen(this.parent);
            return false;
        }
        this.entry = MaidModelPacks.get(this.entry.id());
        this.stool.setMountedHeight(
            ChairModelLoader.getInfo(STOOL_MODEL)
                .getMountedHeight());
        return true;
    }

    @Override
    public void updateScreen() {
        if (!refreshResources()) return;
        this.preview.ticksExisted++;
        this.preview.prevLimbSwingAmount = this.preview.limbSwingAmount;
        this.preview.limbSwingAmount = this.walking ? 0.5F : 0.0F;
        this.preview.limbSwing += this.preview.limbSwingAmount;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (!refreshResources()) return;
        this.frame.drawBackground(this.mc, this.width, this.height);
        drawModel(partialTicks);
        this.frame.drawOverlay(
            this.mc,
            this.width,
            this.height,
            MaidModelPacks.getDisplayName(this.entry.id()),
            this.scale,
            this.yaw,
            this.pitch);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawModel(float partialTicks) {
        int guiScale = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight).getScaleFactor();
        RenderManager renderer = RenderManager.instance;
        float brightnessX = OpenGlHelper.lastBrightnessX;
        float brightnessY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(
                SIDEBAR * guiScale,
                16 * guiScale,
                (this.width - SIDEBAR) * guiScale,
                this.mc.displayHeight - 32 * guiScale);
            GL11.glTranslatef((this.width + SIDEBAR) / 2.0F + this.panX, this.height / 2.0F + 50 + this.panY, 50);
            GL11.glRotatef(this.pitch, 1, 0, 0);
            GL11.glRotatef(this.yaw, 0, 1, 0);
            float modelScale = MathHelper.clamp_float(this.scale, 18, 360);
            GL11.glScalef(modelScale, -modelScale, modelScale);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            if (this.showFloor) {
                drawPreviewFloor(this.mc);
            }
            RenderHelper.enableStandardItemLighting();
            if (this.preview.ridingEntity == this.stool) {
                renderer.getEntityRenderObject(this.stool)
                    .doRender(this.stool, 0, 0, 0, 0, partialTicks);
                GL11.glTranslatef(0, this.stool.getMountedHeight(), 0);
            }
            renderer.getEntityRenderObject(this.preview)
                .doRender(this.preview, 0, 0, 0, 0, partialTicks);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightnessX, brightnessY);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static void drawPreviewFloor(net.minecraft.client.Minecraft minecraft) {
        // PORT: upstream client/model/DebugFloorModel.java — upper face of its 16 × 19 plane.
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1, 1, 1, 1);
        minecraft.getTextureManager()
            .bindTexture(FLOOR_TEXTURE);
        Tessellator floor = Tessellator.instance;
        floor.startDrawingQuads();
        floor.addVertexWithUV(-0.5, -0.01, -0.5, 19.0 / 64, 0);
        floor.addVertexWithUV(-0.5, -0.01, 11.0 / 16, 19.0 / 64, 19.0 / 32);
        floor.addVertexWithUV(0.5, -0.01, 11.0 / 16, 35.0 / 64, 19.0 / 32);
        floor.addVertexWithUV(0.5, -0.01, -0.5, 35.0 / 64, 0);
        floor.draw();
    }

    private static String tr(String key) {
        return GuiMaidSkin.translate(key);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
