package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.Collections;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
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
        return this.inventorySlots instanceof MaidBackpackContainer ? MaidGuiHandler.BACKPACK : MaidGuiHandler.MAIN;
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

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        drawEmptySlotIcons();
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
