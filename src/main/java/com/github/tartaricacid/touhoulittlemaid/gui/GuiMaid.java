package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code MaidContainerGui} (the {@code main} tab). */
@SideOnly(Side.CLIENT)
public class GuiMaid extends AbstractMaidContainerGui {

    private static final ResourceLocation BACKPACK = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_backpack.png");
    private static final ResourceLocation CRAFTING = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_crafting_table.png");
    private static final ResourceLocation FURNACE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_furnace.png");
    private static final ResourceLocation TANK = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_tank.png");
    private static final ResourceLocation ENDER = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_ender_chest.png");
    private static final ResourceLocation TANK_INPUT = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/slot/tank_input_slot.png");
    private static final ResourceLocation TANK_OUTPUT = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/slot/tank_output_slot.png");
    private static final ResourceLocation BACK_SLOT = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/slot/empty_back_show_slot.png");
    private static final ResourceLocation BAUBLE_BUTTON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/bauble_button.png");
    private static final ResourceLocation BAUBLE_BG = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_bauble.png");
    private static final ResourceLocation[] ARMOR_ICONS = {
        new ResourceLocation("textures/items/empty_armor_slot_helmet.png"),
        new ResourceLocation("textures/items/empty_armor_slot_chestplate.png"),
        new ResourceLocation("textures/items/empty_armor_slot_leggings.png"),
        new ResourceLocation("textures/items/empty_armor_slot_boots.png") };
    // PORT: 1.7.10 has no sword/shield empty-slot sprites. Original pixel outlines, drawn in GUI space.
    private static final String[] SWORD = { "           ####", "          #   #", "         #   # ", "        #   #  ",
        "       #   #   ", "      #   #    ", "  #  #   #     ", " # ##   #      ", "  #    #       ",
        "   #  #        ", "  # ## #       ", " # #  #        ", "# #            ", " #             " };
    private static final String[] SHIELD = { "  ##########  ", " #          # ", "#            #", "#            #",
        "#            #", "#            #", "#            #", " #          # ", " #          # ", "  #        #  ",
        "   #      #   ", "    #    #    ", "     #  #     ", "      ##      " };

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new MaidContainer(playerInventory, maid), maid);
    }

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid, IMaidBackpack backpack) {
        super(new MaidBackpackContainer(playerInventory, maid, backpack), maid);
    }

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid, int unlockedSlots) {
        super(new MaidBaubleContainer(playerInventory, maid, unlockedSlots), maid);
    }

    @Override
    protected int getTabIndex() {
        if (this.inventorySlots instanceof MaidBaubleContainer) {
            return MaidGuiHandler.BAUBLE;
        }
        return MaidGuiHandler.MAIN;
    }

    @Override
    protected void initAdditionWidgets() {
        // PORT: upstream client/gui/widget/button/BaubleButton.
        boolean open = getTabIndex() == MaidGuiHandler.BAUBLE;
        TextureButton bauble = new TextureButton(
            id(),
            this.guiLeft + 85,
            this.guiTop + 97,
            54,
            63,
            0,
            open ? 63 : 0,
            0,
            BAUBLE_BUTTON,
            () -> sendTab(open ? MaidGuiHandler.MAIN : MaidGuiHandler.BAUBLE));
        bauble.tooltip(
            Collections.singletonList(
                StatCollector
                    .translateToLocal("gui.touhou_little_maid.bauble_button." + (open ? "close" : "open") + ".desc")));
        addWidget(bauble);
    }

    @Override
    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {
        if (inventorySlots instanceof MaidBaubleContainer bauble) {
            renderBaubleBackground(bauble.getUnlockedSlots());
            return;
        }
        String id = inventorySlots instanceof MaidBackpackContainer backpack ? backpack.getBackpackId() : "empty";
        ResourceLocation texture = getBackpackTexture(id);
        this.mc.getTextureManager()
            .bindTexture(texture == null ? BACKPACK : texture);
        GL11.glColor4f(1, 1, 1, 1);
        if (texture == null) {
            // Extension backpacks retain their generic slot frames and existing container coordinates.
            drawTexturedModalRect(this.guiLeft + 85, this.guiTop + 36, 0, 0, 54, 58);
        } else {
            drawTexturedModalRect(this.guiLeft + 85, this.guiTop + 36, 0, 0, 165, 128);
        }
        if ("empty".equals(id)) {
            drawLockedRegion(58, 18, 62);
        }
        if ("empty".equals(id) || "small_backpack".equals(id)) {
            drawLockedRegion(81, 36, 92);
        }
        if ("empty".equals(id) || "small_backpack".equals(id) || "middle_backpack".equals(id)) {
            drawLockedRegion(122, 36, 133);
        }
        if ("furnace_backpack".equals(id) && inventorySlots instanceof MaidBackpackContainer backpack) {
            // PORT: upstream FurnaceBackpackContainerScreen — animated atlas flame and cooking arrow.
            int flame = backpack.getFlame();
            if (flame > 0) {
                drawTexturedModalRect(this.guiLeft + 161, this.guiTop + 135 - flame, 165, 13 - flame, 14, flame);
            }
            drawTexturedModalRect(this.guiLeft + 184, this.guiTop + 120, 165, 14, backpack.getCooking() + 1, 16);
        } else if ("tank_backpack".equals(id)) {
            drawTankFluid();
            this.mc.getTextureManager()
                .bindTexture(TANK);
            drawTexturedModalRect(this.guiLeft + 197, this.guiTop + 104, 165, 0, 34, 50);
        }
    }

    private static ResourceLocation getBackpackTexture(String id) {
        return switch (id) {
            case "empty", "small_backpack", "middle_backpack", "big_backpack" -> BACKPACK;
            case "crafting_table_backpack" -> CRAFTING;
            case "furnace_backpack" -> FURNACE;
            case "tank_backpack" -> TANK;
            case "ender_chest_backpack" -> ENDER;
            default -> null;
        };
    }

    @Override
    protected void drawMaidSlots() {
        // Built-in atlases already contain the slot borders, including the ender chest decoration.
        if (inventorySlots instanceof MaidBackpackContainer backpack
            && getBackpackTexture(backpack.getBackpackId()) == null) {
            super.drawMaidSlots();
        }
    }

    /** PORT: upstream client/gui/entity/maid/backpack/BaubleContainerScreen. */
    private void renderBaubleBackground(int unlockedSlots) {
        bindBaubleBackground();
        drawTexturedModalRect(this.guiLeft + 85, this.guiTop + 36, 0, 0, 165, 128);
        for (int level = unlockedSlots / 10 + 1; level <= 3; level++) {
            int y = 81 + (level - 2) * 36;
            drawRect(this.guiLeft + 152, this.guiTop + y, this.guiLeft + 240, this.guiTop + y + 34, 0xAA222222);
            bindBaubleBackground();
            drawTexturedModalRect(this.guiLeft + 190, this.guiTop + y + 10, 165, 0, 11, 11);
        }
    }

    private void bindBaubleBackground() {
        this.mc.getTextureManager()
            .bindTexture(BAUBLE_BG);
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        int x = mouseX - this.guiLeft;
        int y = mouseY - this.guiTop;
        if (inventorySlots instanceof MaidBackpackContainer backpack && "tank_backpack".equals(backpack.getBackpackId())
            && x >= 196
            && x < 229
            && y >= 108
            && y < 158) {
            int amount = maid.getBackpackFluidAmount();
            Fluid fluid = FluidRegistry.getFluid(maid.getBackpackFluidName());
            String name = amount <= 0 || fluid == null
                ? StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid")
                : fluid.getLocalizedName(new FluidStack(fluid, amount));
            drawHoveringText(
                Arrays.asList(
                    EnumChatFormatting.GRAY + StatCollector
                        .translateToLocalFormatted("tooltips.touhou_little_maid.tank_backpack.fluid", name, amount),
                    EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                        "tooltips.touhou_little_maid.tank_backpack.capacity",
                        BackpackTank.CAPACITY)),
                mouseX,
                mouseY,
                this.fontRendererObj);
        }
        if (inventorySlots instanceof MaidBaubleContainer bauble && x >= 152 && x < 240 && y >= 81 && y < 151) {
            int level = 2 + (y - 81) / 36;
            if (bauble.getUnlockedSlots() < level * 10 && (y - 81) % 36 < 34) {
                drawHoveringText(
                    Collections.singletonList(
                        StatCollector.translateToLocalFormatted(
                            "gui.touhou_little_maid.bauble_button.need_favorability_level",
                            level)),
                    mouseX,
                    mouseY,
                    this.fontRendererObj);
            }
        }
    }

    private void drawLockedRegion(int y, int height, int lockY) {
        drawRect(this.guiLeft + 142, this.guiTop + y, this.guiLeft + 250, this.guiTop + y + height, 0xAA222222);
        this.mc.getTextureManager()
            .bindTexture(BACKPACK);
        GL11.glColor4f(1, 1, 1, 1);
        drawTexturedModalRect(this.guiLeft + 190, this.guiTop + lockY, 165, 0, 11, 11);
    }

    private void drawEmptySlotIcons() {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        for (int i = AbstractMaidContainer.PLAYER_INVENTORY_SIZE; i < inventorySlots.inventorySlots.size(); i++) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(i);
            if (slot.getHasStack() || slot.inventory != maid.getMaidInventory()) {
                continue;
            }
            int index = slot.getSlotIndex();
            int x = slot.xDisplayPosition;
            int y = slot.yDisplayPosition;
            if (index >= MaidInventory.HEAD && index <= MaidInventory.FEET) {
                drawSlotTexture(ARMOR_ICONS[index - MaidInventory.HEAD], x, y);
            } else if (index == MaidInventory.MAIN_HAND || index == MaidInventory.OFF_HAND) {
                String[] outline = index == MaidInventory.MAIN_HAND ? SWORD : SHIELD;
                for (int row = 0; row < outline.length; row++) {
                    for (int col = 0; col < outline[row].length(); col++) {
                        if (outline[row].charAt(col) == '#') {
                            drawRect(x + col + 1, y + row + 1, x + col + 2, y + row + 2, 0xFF666666);
                        }
                    }
                }
            } else if (index == MaidInventory.BACK_ITEM_SLOT) {
                drawSlotTexture(BACK_SLOT, x, y);
            }
        }
        GL11.glDisable(GL11.GL_BLEND);
    }

    private void drawSlotTexture(ResourceLocation texture, int x, int y) {
        this.mc.getTextureManager()
            .bindTexture(texture);
        GL11.glColor4f(1, 1, 1, 1);
        func_146110_a(x, y, 0, 0, 16, 16, 16, 16);
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        drawEmptySlotIcons();
        if (inventorySlots instanceof MaidBackpackContainer backpack
            && "tank_backpack".equals(backpack.getBackpackId())) {
            for (Object entry : inventorySlots.inventorySlots) {
                Slot slot = (Slot) entry;
                if (!slot.getHasStack() && slot.inventory == maid.getBackpackTank()) {
                    drawSlotTexture(
                        slot.getSlotIndex() == 0 ? TANK_INPUT : TANK_OUTPUT,
                        slot.xDisplayPosition,
                        slot.yDisplayPosition);
                }
            }
        }
    }

    /** MIT. 1.7.10 atlas tiles cropped from the bottom, in the upstream tank's 29 by 50 pixel viewport. */
    private void drawTankFluid() {
        int amount = maid.getBackpackFluidAmount();
        Fluid fluid = FluidRegistry.getFluid(maid.getBackpackFluidName());
        if (amount <= 0 || fluid == null) return;
        FluidStack stack = new FluidStack(fluid, amount);
        IIcon icon = fluid.getIcon(stack);
        if (icon == null) return;
        int height = (int) Math.clamp((long) amount * 50 / BackpackTank.CAPACITY, 1, 50);
        int color = fluid.getColor(stack);
        this.mc.getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int x = 0; x < 29; x += 16) {
            int width = Math.min(16, 29 - x);
            for (int y = 0; y < height; y += 16) {
                int tileHeight = Math.min(16, height - y);
                int left = this.guiLeft + 200 + x;
                int bottom = this.guiTop + 158 - y;
                double u = icon.getInterpolatedU(width);
                double v = icon.getInterpolatedV(16 - tileHeight);
                tessellator.addVertexWithUV(left, bottom, zLevel, icon.getMinU(), icon.getMaxV());
                tessellator.addVertexWithUV(left + width, bottom, zLevel, u, icon.getMaxV());
                tessellator.addVertexWithUV(left + width, bottom - tileHeight, zLevel, u, v);
                tessellator.addVertexWithUV(left, bottom - tileHeight, zLevel, icon.getMinU(), v);
            }
        }
        tessellator.draw();
        GL11.glPopAttrib();
    }
}
