package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.Collections;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
    private static final ResourceLocation BACK_SLOT = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/slot/empty_back_show_slot.png");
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

    @Override
    protected int getTabIndex() {
        return this.inventorySlots instanceof MaidBackpackContainer ? MaidGuiHandler.BACKPACK : MaidGuiHandler.MAIN;
    }

    @Override
    protected void initAdditionWidgets() {
        if (maid.getMaidBackpackType()
            .getItem() != null) {
            // The unused part of the sheet is transparent; the panel and icon render below/above the button.
            TextureButton backpack = new TextureButton(
                id(),
                this.guiLeft + 85,
                this.guiTop + 97,
                54,
                63,
                0,
                128,
                0,
                BACKPACK,
                () -> sendTab(getTabIndex() == MaidGuiHandler.MAIN ? MaidGuiHandler.BACKPACK : MaidGuiHandler.MAIN));
            backpack.tooltip(
                Collections.singletonList(
                    StatCollector.translateToLocal(
                        getTabIndex() == MaidGuiHandler.MAIN ? "gui.touhou_little_maid.backpack.title"
                            : "gui.touhou_little_maid.button.main")));
            addWidget(backpack);
        }
    }

    @Override
    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {
        this.mc.getTextureManager()
            .bindTexture(BACKPACK);
        GL11.glColor4f(1, 1, 1, 1);
        if (inventorySlots instanceof MaidBackpackContainer) {
            // Functional backpacks keep their existing server slot coordinates and machine controls.
            drawTexturedModalRect(this.guiLeft + 85, this.guiTop + 36, 0, 0, 54, 58);
        } else {
            // PORT: upstream EmptyBackpackContainerScreen — locked regions are visual, never clickable slots.
            drawTexturedModalRect(this.guiLeft + 85, this.guiTop + 36, 0, 0, 165, 128);
            drawLockedRegion(58, 18, 62);
            drawLockedRegion(81, 36, 92);
            drawLockedRegion(122, 36, 133);
        }
        int left = this.guiLeft + 85;
        int top = this.guiTop + 97;
        boolean hovered = maid.getMaidBackpackType()
            .getItem() != null && mouseX >= left
            && mouseX < left + 54
            && mouseY >= top
            && mouseY < top + 63;
        drawRect(left, top, left + 54, top + 63, 0xFF555555);
        drawRect(left + 1, top + 1, left + 54, top + 63, 0xFFFFFFFF);
        drawRect(left + 1, top + 1, left + 53, top + 62, hovered ? 0xFFDADADA : 0xFFC6C6C6);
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
            } else if (!(inventorySlots instanceof MaidBackpackContainer) && x == 233 && y == 37) {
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

    private void drawBackpackPreview() {
        Item item = maid.getMaidBackpackType()
            .getItem();
        if (item != null) {
            GL11.glPushMatrix();
            GL11.glTranslatef(96, 108, 0);
            GL11.glScalef(2, 2, 1);
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(
                this.fontRendererObj,
                this.mc.getTextureManager(),
                new ItemStack(item),
                0,
                0);
            RenderHelper.disableStandardItemLighting();
            GL11.glPopMatrix();
        } else {
            drawSlotTexture(BACK_SLOT, 104, 113);
        }
        String title = StatCollector.translateToLocal(
            getTabIndex() == MaidGuiHandler.MAIN ? "gui.touhou_little_maid.backpack.title"
                : "gui.touhou_little_maid.button.main");
        this.fontRendererObj.drawString(title, 112 - this.fontRendererObj.getStringWidth(title) / 2, 147, 0x555555);
        if (getTabIndex() == MaidGuiHandler.BACKPACK) {
            this.fontRendererObj.drawString("<", 89, 101, 0x555555);
        }
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        drawEmptySlotIcons();
        drawBackpackPreview();
        if (!(inventorySlots instanceof MaidBackpackContainer backpack)) {
            return;
        }
        switch (backpack.getBackpackId()) {
            case "crafting_table_backpack" -> this.fontRendererObj.drawString(">", 212, 123, 0x404040);
            case "furnace_backpack" -> {
                drawRect(164, 120, 174, 134, 0xFF605B58);
                drawRect(164, 134 - backpack.getFlame(), 174, 134, 0xFFFF9B31);
                drawRect(183, 125, 207, 132, 0xFF605B58);
                drawRect(183, 125, 183 + backpack.getCooking(), 132, 0xFFD6D69E);
            }
            case "tank_backpack" -> {
                this.fontRendererObj.drawString("+", 149, 105, 0x404040);
                this.fontRendererObj.drawString("-", 149, 144, 0x404040);
                int amount = maid.getBackpackFluidAmount();
                Fluid fluid = FluidRegistry.getFluid(maid.getBackpackFluidName());
                String name = fluid == null
                    ? StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid")
                    : fluid.getLocalizedName(new FluidStack(fluid, amount));
                int barFill = amount * 62 / BackpackTank.CAPACITY;
                drawRect(181, 117, 245, 126, 0xFF605B58);
                if (barFill > 0 && fluid != null) {
                    drawRect(182, 118, 182 + barFill, 125, 0xFF000000 | fluid.getColor());
                }
                this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(name, 64), 181, 105, 0x404040);
                this.fontRendererObj.drawString(amount + " mB", 181, 132, 0x404040);
            }
            default -> {}
        }
    }
}
