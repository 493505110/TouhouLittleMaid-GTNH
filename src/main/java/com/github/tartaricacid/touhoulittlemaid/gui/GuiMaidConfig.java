package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.function.Consumer;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.MaidConfigButton;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code MaidConfigContainerGui}. The eight rows start at
 * (86,52) and advance 13px, exactly like upstream.
 */
@SideOnly(Side.CLIENT)
public class GuiMaidConfig extends AbstractMaidContainerGui {

    private static final ResourceLocation ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_config.png");

    public GuiMaidConfig(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new MaidConfigContainer(playerInventory, maid), maid);
    }

    @Override
    protected int getTabIndex() {
        return 2;
    }

    @Override
    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {
        this.mc.getTextureManager()
            .bindTexture(ICON);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + 80, this.guiTop + 28, 0, 0, this.xSize, this.ySize);
    }

    @Override
    protected void initAdditionWidgets() {
        int buttonLeft = this.guiLeft + 86;
        int buttonTop = this.guiTop + 52;

        addToggle(
            buttonLeft,
            buttonTop,
            "show_backpack",
            this.maid.isShowBackpack(),
            value -> this.maid.setShowBackpack(value));
        buttonTop += 13;
        addToggle(
            buttonLeft,
            buttonTop,
            "show_back_item",
            this.maid.isShowBackItem(),
            value -> this.maid.setShowBackItem(value));
        buttonTop += 13;
        addToggle(
            buttonLeft,
            buttonTop,
            "show_chat_bubble",
            this.maid.isChatBubbleShow(),
            value -> this.maid.setChatBubbleShow(value));
        buttonTop += 13;
        addSoundFreq(buttonLeft, buttonTop);
        buttonTop += 13;
        addPickType(buttonLeft, buttonTop);
        buttonTop += 13;
        addToggle(buttonLeft, buttonTop, "open_door", this.maid.isOpenDoor(), value -> this.maid.setOpenDoor(value));
        buttonTop += 13;
        addToggle(
            buttonLeft,
            buttonTop,
            "open_fence_gate",
            this.maid.isOpenFenceGate(),
            value -> this.maid.setOpenFenceGate(value));
        buttonTop += 13;
        addToggle(
            buttonLeft,
            buttonTop,
            "active_climbing",
            this.maid.isActiveClimbing(),
            value -> this.maid.setActiveClimbing(value));
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        String title = StatCollector.translateToLocal("gui.touhou_little_maid.button.maid_config");
        drawCenteredString(this.fontRendererObj, title, 167, 41, 0xFFFFFF);
    }

    private void addToggle(int x, int y, String key, boolean initial, Consumer<Boolean> apply) {
        boolean[] state = { initial };
        MaidConfigButton[] holder = new MaidConfigButton[1];
        Runnable toggle = () -> {
            state[0] = !state[0];
            holder[0].setValue(valueText(state[0]));
            apply.accept(state[0]);
            sendSubConfig();
        };
        holder[0] = new MaidConfigButton(
            id(),
            x,
            y,
            StatCollector.translateToLocal("gui.touhou_little_maid.maid_config." + key),
            valueText(state[0]),
            0x55FF55,
            toggle,
            toggle);
        addWidget(holder[0]);
    }

    private void addSoundFreq(int x, int y) {
        float[] freq = { this.maid.getSoundFreq() };
        MaidConfigButton[] holder = new MaidConfigButton[1];
        Runnable left = () -> {
            freq[0] = Math.max(0.0F, freq[0] - 0.1F);
            holder[0].setValue(Math.round(freq[0] * 100) + "%");
            this.maid.setSoundFreq(freq[0]);
            sendSubConfig();
        };
        Runnable right = () -> {
            freq[0] = Math.min(1.0F, freq[0] + 0.1F);
            holder[0].setValue(Math.round(freq[0] * 100) + "%");
            this.maid.setSoundFreq(freq[0]);
            sendSubConfig();
        };
        holder[0] = new MaidConfigButton(
            id(),
            x,
            y,
            StatCollector.translateToLocal("gui.touhou_little_maid.maid_config.sound_frequency"),
            Math.round(freq[0] * 100) + "%",
            0xFFFF55,
            left,
            right);
        addWidget(holder[0]);
    }

    private void addPickType(int x, int y) {
        PickType[] type = { this.maid.getPickupType() };
        MaidConfigButton[] holder = new MaidConfigButton[1];
        Runnable left = () -> {
            type[0] = type[0].previous();
            holder[0].setValue(pickTypeText(type[0]));
            this.maid.setPickupType(type[0]);
            sendSubConfig();
        };
        Runnable right = () -> {
            type[0] = type[0].next();
            holder[0].setValue(pickTypeText(type[0]));
            this.maid.setPickupType(type[0]);
            sendSubConfig();
        };
        holder[0] = new MaidConfigButton(
            id(),
            x,
            y,
            StatCollector.translateToLocal("gui.touhou_little_maid.maid_config.pick_type"),
            pickTypeText(type[0]),
            0xAA0000,
            left,
            right);
        addWidget(holder[0]);
    }

    private void sendSubConfig() {
        CommonProxy.NETWORK
            .sendToServer(MaidConfigMessage.subConfig(this.maid.getEntityId(), this.maid.getSubConfig()));
    }

    private static String valueText(boolean value) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.maid_config.value." + value);
    }

    private static String pickTypeText(PickType type) {
        return StatCollector.translateToLocal(PickType.getTransKey(type));
    }
}
