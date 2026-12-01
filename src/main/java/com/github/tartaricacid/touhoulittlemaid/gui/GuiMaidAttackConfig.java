package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.data.inner.AttackListData;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.MonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.network.EditMaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.EditMaidAttackListMessage.Edit;
import com.github.tartaricacid.touhoulittlemaid.network.MaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream AttackTaskConfigGui / MonsterListButton — 1.7.10 text entry and atlas rendering. */
@SideOnly(Side.CLIENT)
public final class GuiMaidAttackConfig extends AbstractMaidContainerGui {

    private static final String LABEL = "gui.touhou_little_maid.monster_type.";
    private static final ResourceLocation BACKGROUND = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/attack_task_config.png");
    private static final int ROW_X = 86;
    private static final int ROW_Y = 67;
    private static final int ROW_HEIGHT = 13;
    private static final int ROWS = 7;

    private Map<String, MonsterType> entries = Map.of();
    private final List<String> orderedTypes = new ArrayList<>();
    private GuiTextField input;
    private GuiButton add;
    private GuiButton previousPage;
    private GuiButton nextPage;
    private int page;
    private boolean synchronizedList;
    private boolean invalidId;

    public GuiMaidAttackConfig(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new AttackTaskConfigContainer(playerInventory, maid), maid);
    }

    @Override
    protected int getTabIndex() {
        return MaidGuiHandler.TASK_CONFIG;
    }

    public void applyAttackList(MaidAttackListMessage message) {
        if (!message.matches(this.inventorySlots.windowId, this.maid.getEntityId())) {
            return;
        }
        this.synchronizedList = true;
        this.entries = message.entries();
        this.orderedTypes.clear();
        this.orderedTypes.addAll(this.entries.keySet());
        this.orderedTypes.sort(
            Comparator.<String, MonsterType>comparing(this.entries::get)
                .reversed()
                .thenComparing(Comparator.naturalOrder()));
        setPage(this.page);
    }

    @Override
    protected void initAdditionWidgets() {
        String text = this.input == null ? "" : this.input.getText();
        boolean focused = this.input != null && this.input.isFocused();
        this.input = new GuiTextField(this.fontRendererObj, this.guiLeft + 87, this.guiTop + 36, 117, 16);
        this.input.setMaxStringLength(AttackListData.MAX_ID_LENGTH);
        this.input.setText(text);
        this.input.setFocused(focused);
        this.add = new GuiButton(id(), this.guiLeft + 206, this.guiTop + 35, 44, 18, translate("add"));
        this.previousPage = new TextureButton(
            id(),
            this.guiLeft + 208,
            this.guiTop + 56,
            5,
            9,
            0,
            176,
            9,
            BACKGROUND,
            () -> setPage(this.page - 1));
        this.nextPage = new TextureButton(
            id(),
            this.guiLeft + 243,
            this.guiTop + 56,
            5,
            9,
            5,
            176,
            9,
            BACKGROUND,
            () -> setPage(this.page + 1));
        addWidget(this.add);
        addWidget(this.previousPage);
        addWidget(this.nextPage);
        setPage(this.page);
    }

    private int pageCount() {
        return Math.max(1, (this.orderedTypes.size() + ROWS - 1) / ROWS);
    }

    private void setPage(int page) {
        this.page = MathHelper.clamp_int(page, 0, pageCount() - 1);
        this.previousPage.enabled = this.page > 0;
        this.nextPage.enabled = this.page + 1 < pageCount();
        this.add.enabled = this.synchronizedList;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        this.input.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        super.actionPerformed(button);
        if (button == this.add) {
            addEntity();
        }
    }

    private void addEntity() {
        if (!this.synchronizedList) {
            return;
        }
        String id = this.input.getText()
            .trim();
        this.invalidId = !AttackListData.isSelectableType(id);
        if (!this.invalidId) {
            sendEdit(id, Edit.ADD);
            this.input.setText("");
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (this.input.isFocused() && key == Keyboard.KEY_TAB) {
            this.input.setFocused(false);
            super.keyTyped(character, key);
            return;
        }
        if (this.input.isFocused() && key != Keyboard.KEY_ESCAPE) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                addEntity();
            } else if (this.input.textboxKeyTyped(character, key)) {
                this.invalidId = false;
            }
            return;
        }
        super.keyTyped(character, key);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        this.input.mouseClicked(mouseX, mouseY, button);
        int x = mouseX - this.guiLeft - ROW_X;
        int y = mouseY - this.guiTop - ROW_Y;
        if (button == 0 && y >= 0 && y < ROW_HEIGHT * ROWS) {
            int index = this.page * ROWS + y / ROW_HEIGHT;
            Edit edit = rowEdit(x);
            if (edit != null && index < this.orderedTypes.size()) {
                clearKeyboardFocus();
                sendEdit(this.orderedTypes.get(index), edit);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private static Edit rowEdit(int x) {
        if (x >= 107 && x < 120) {
            return Edit.REMOVE;
        }
        if (x >= 120 && x < 130) {
            return Edit.PREVIOUS;
        }
        return x >= 154 && x < 164 ? Edit.NEXT : null;
    }

    private void sendEdit(String id, Edit edit) {
        CommonProxy.NETWORK.sendToServer(
            new EditMaidAttackListMessage(this.inventorySlots.windowId, this.maid.getEntityId(), id, edit));
    }

    @Override
    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {
        bindBackground();
        drawTexturedModalRect(this.guiLeft + 80, this.guiTop + 28, 0, 0, 176, 137);
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        String title = this.invalidId ? translate("invalid_id") : translate("title");
        this.drawCenteredString(this.fontRendererObj, title, 147, 57, this.invalidId ? 0xFF7777 : 0xFFFFFF);
        this.drawCenteredString(this.fontRendererObj, (this.page + 1) + "/" + pageCount(), 228, 57, 0xFFFFFF);
        int hoverX = mouseX - this.guiLeft - ROW_X;
        int hoverY = mouseY - this.guiTop;
        int start = this.page * ROWS;
        for (int index = start; index < Math.min(start + ROWS, this.orderedTypes.size()); index++) {
            String type = this.orderedTypes.get(index);
            int rowY = ROW_Y + (index - start) * ROW_HEIGHT;
            Edit hover = hoverY >= rowY && hoverY < rowY + ROW_HEIGHT ? rowEdit(hoverX) : null;
            int textureY = hover == Edit.REMOVE ? 163 : hover == null ? 137 : 150;
            bindBackground();
            drawTexturedModalRect(ROW_X, rowY, 0, textureY, 164, ROW_HEIGHT);
            String key = "entity." + type + ".name";
            String name = StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : type;
            String trimmed = this.fontRendererObj.trimStringToWidth(name, 99);
            this.fontRendererObj.drawString(trimmed, ROW_X + 5, rowY + 3, 0x444444);
            drawDisposition(this.entries.get(type), rowY, hover == Edit.PREVIOUS || hover == Edit.NEXT);
        }
    }

    private void drawDisposition(MonsterType type, int rowY, boolean highlighted) {
        String label = translate(type.id());
        int width = this.fontRendererObj.getStringWidth(label);
        float scale = Math.min(1.0F, 32.0F / Math.max(1, width));
        int color = switch (type) {
            case FRIENDLY -> highlighted ? 0xAAFFAA : 0x145529;
            case NEUTRAL -> highlighted ? 0xFFFFFF : 0x303030;
            case HOSTILE -> highlighted ? 0xFFC0B0 : 0x801B19;
        };
        GL11.glPushMatrix();
        GL11.glTranslatef(ROW_X + 142, rowY + 3, 0);
        GL11.glScalef(scale, scale, 1);
        this.fontRendererObj.drawString(label, -width / 2, 0, color);
        GL11.glPopMatrix();
    }

    @Override
    protected void renderAdditionTooltip(int mouseX, int mouseY) {
        this.input.drawTextBox();
        if (this.input.getText()
            .isEmpty() && !this.input.isFocused()) {
            this.fontRendererObj.drawString(translate("entity_id"), this.guiLeft + 91, this.guiTop + 40, 0xA0A0A0);
        }
        int x = mouseX - this.guiLeft - ROW_X;
        int y = mouseY - this.guiTop - ROW_Y;
        if (x >= 0 && x < 107 && y >= 0 && y < ROW_HEIGHT * ROWS) {
            int index = this.page * ROWS + y / ROW_HEIGHT;
            if (index < this.orderedTypes.size()) {
                drawHoveringText(List.of(this.orderedTypes.get(index)), mouseX, mouseY, this.fontRendererObj);
            }
        }
    }

    private void bindBackground() {
        this.mc.getTextureManager()
            .bindTexture(BACKGROUND);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private static String translate(String key) {
        return StatCollector.translateToLocal(LABEL + key);
    }
}
