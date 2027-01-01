package com.github.tartaricacid.touhoulittlemaid.gui;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.util.StringUtils;
import net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.client.MaidContainerGuiEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.client.OpenPatchouliBookEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask.Condition;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.compat.cloth.MenuIntegration;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ITooltipButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.MaidSideTabButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.MaidTabButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ScheduleButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.StateButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TaskButton;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage.Effect;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage.TaskStatus;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code client/gui/entity/maid/AbstractMaidContainerGui}.
 * Everything visible here (background sheet, tab strip, four status bars, maid
 * preview, task switcher, task list, home/pick/ride toggles, schedule button,
 * tabs) mirrors the 1.20 GUI. The ModularUI2 layer is gone.
 */
@SideOnly(Side.CLIENT)
public abstract class AbstractMaidContainerGui extends GuiContainer {

    protected static final ResourceLocation BG = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_main.png");
    protected static final ResourceLocation SIDE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_side.png");
    protected static final ResourceLocation BUTTON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_button.png");
    protected static final ResourceLocation TASK = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_gui_task.png");
    private static final ResourceLocation SLOT_BG = new ResourceLocation("textures/gui/container/generic_54.png");

    private static final int TASK_COUNT_PER_PAGE = 12;
    private static int TASK_PAGE = 0;
    private static boolean TASK_LIST_OPEN = false;
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("00");

    protected final EntityMaid maid;
    protected final List<IMaidTask> notHiddenTasks;
    private final List<ITooltipButton> tooltipButtons = new ArrayList<>();
    private final LinkedHashMap<String, GuiButton> eventButtons = new LinkedHashMap<>();
    private final Map<GuiButton, Runnable> eventButtonActions = new IdentityHashMap<>();

    private StateButton home;
    private StateButton pick;
    private StateButton ride;
    private TextureButton taskSwitch;
    private TextureButton pageUp;
    private TextureButton pageDown;
    private TextureButton pageClose;
    private ScheduleButton scheduleButton;
    private int nextButtonId;
    private MaidStatusMessage status;
    private GuiButton keyboardFocusedButton;
    private boolean keyboardFocusVisible;

    protected AbstractMaidContainerGui(Container container, EntityMaid maid) {
        super(container);
        this.maid = maid;
        this.notHiddenTasks = MaidTaskManager.getNotHiddenTaskList(maid);
        this.xSize = 256;
        this.ySize = 256;
    }

    /** 0 = main inventory, 1 = task config, 2 = maid config. */
    protected abstract int getTabIndex();

    public void applyMaidStatus(MaidStatusMessage message) {
        if (this.maid != null && message.matches(this.inventorySlots.windowId, this.maid.getEntityId())) {
            this.status = message;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        this.tooltipButtons.clear();
        this.eventButtons.clear();
        this.eventButtonActions.clear();
        this.nextButtonId = 0;
        this.keyboardFocusedButton = null;
        this.keyboardFocusVisible = false;
        if (this.maid == null) {
            return;
        }
        initBaseData();
        initAdditionData();
        initBaseWidgets();
        initAdditionWidgets();
        MinecraftForge.EVENT_BUS
            .post(new MaidContainerGuiEvent.Init(this, this.guiLeft, this.guiTop, this.eventButtons));
        for (GuiButton button : this.eventButtons.values()) {
            addWidget(button);
        }
    }

    protected void initBaseData() {}

    protected void initAdditionData() {}

    protected void initAdditionWidgets() {}

    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {}

    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {}

    protected void renderAdditionTooltip(int mouseX, int mouseY) {}

    protected int id() {
        return this.nextButtonId++;
    }

    protected void addWidget(GuiButton button) {
        this.buttonList.add(button);
        if (button instanceof ITooltipButton) {
            this.tooltipButtons.add((ITooltipButton) button);
        }
    }

    /** Buttons supplied by client extensions during {@link MaidContainerGuiEvent.Init}. */
    public Map<String, GuiButton> getEventAddButtons() {
        return this.eventButtons;
    }

    /** Assigns a unique 1.7.10 GuiButton ID after all built-in widgets. */
    public int nextEventButtonId() {
        return id();
    }

    /** Registers the click action associated with a button added by a GUI extension. */
    public void setEventButtonAction(GuiButton button, Runnable onPress) {
        if (button != null && onPress != null) {
            this.eventButtonActions.put(button, onPress);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        Runnable onPress = this.eventButtonActions.get(button);
        if (onPress != null) {
            onPress.run();
        }
    }

    private void initBaseWidgets() {
        addHomeButton();
        addPickButton();
        addRideButton();
        addStateButtons();
        addTaskSwitchButton();
        addTaskControlButtons();
        addTaskListButtons();
        addScheduleButton();
        addTabs();
        addGuideBookButton();
        addGlobalConfigButton();
    }

    private void addHomeButton() {
        this.home = new StateButton(
            id(),
            this.guiLeft + 9,
            this.guiTop + 206,
            0,
            0,
            this.maid.isHomeMode(),
            BUTTON,
            () -> {
                this.maid.setHomeMode(!this.maid.isHomeMode());
                sendFlags();
            }) {

            @Override
            public List<String> getTooltip() {
                return stateTooltip("home", AbstractMaidContainerGui.this.maid.isHomeMode());
            }
        };
        addWidget(this.home);
    }

    private void addPickButton() {
        this.pick = new StateButton(
            id(),
            this.guiLeft + 30,
            this.guiTop + 206,
            42,
            0,
            this.maid.isPickupEnabled(),
            BUTTON,
            () -> {
                this.maid.setPickupEnabled(!this.maid.isPickupEnabled());
                sendFlags();
            }) {

            @Override
            public List<String> getTooltip() {
                return stateTooltip("pickup", AbstractMaidContainerGui.this.maid.isPickupEnabled());
            }
        };
        addWidget(this.pick);
    }

    private void addRideButton() {
        this.ride = new StateButton(
            id(),
            this.guiLeft + 51,
            this.guiTop + 206,
            84,
            0,
            this.maid.isRideable(),
            BUTTON,
            () -> {
                this.maid.setRideable(!this.maid.isRideable());
                sendFlags();
            }) {

            @Override
            public List<String> getTooltip() {
                return stateTooltip("maid_riding_set", AbstractMaidContainerGui.this.maid.isRideable());
            }
        };
        addWidget(this.ride);
    }

    private void addStateButtons() {
        TextureButton info = new TextureButton(
            id(),
            this.guiLeft + 8,
            this.guiTop + 14,
            9,
            9,
            72,
            65,
            10,
            BUTTON,
            null) {

            @Override
            public List<String> getTooltip() {
                return maidInfoTooltip();
            }
        };
        TextureButton skin = new TextureButton(
            id(),
            this.guiLeft + 62,
            this.guiTop + 14,
            9,
            9,
            72,
            43,
            10,
            BUTTON,
            () -> this.mc.displayGuiScreen(new GuiMaidSkin(this.maid)));
        skin.tooltip(Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.button.skin")));
        TextureButton sound = new TextureButton(
            id(),
            this.guiLeft + 52,
            this.guiTop + 14,
            9,
            9,
            144,
            43,
            10,
            BUTTON,
            () -> this.mc.displayGuiScreen(new GuiMaidSound(this.maid)));
        sound.tooltip(Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.button.sound")));
        addWidget(info);
        addWidget(skin);
        addWidget(sound);
    }

    private void addTaskSwitchButton() {
        this.taskSwitch = new TextureButton(
            id(),
            this.guiLeft + 4,
            this.guiTop + 159,
            71,
            21,
            0,
            42,
            22,
            BUTTON,
            () -> {
                TASK_LIST_OPEN = !TASK_LIST_OPEN;
                initGui();
            });
        this.taskSwitch
            .tooltip(Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.task.switch")));
        addWidget(this.taskSwitch);
    }

    private void addTaskControlButtons() {
        this.pageUp = new TextureButton(id(), this.guiLeft - 89, this.guiTop + 9, 16, 13, 110, 0, 14, TASK, () -> {
            if (TASK_PAGE > 0) {
                TASK_PAGE--;
                initGui();
            }
        });
        this.pageDown = new TextureButton(id(), this.guiLeft - 72, this.guiTop + 9, 16, 13, 93, 0, 14, TASK, () -> {
            if (TASK_PAGE * TASK_COUNT_PER_PAGE + TASK_COUNT_PER_PAGE < this.notHiddenTasks.size()) {
                TASK_PAGE++;
                initGui();
            }
        });
        this.pageClose = new TextureButton(id(), this.guiLeft - 19, this.guiTop + 9, 13, 13, 127, 0, 14, TASK, () -> {
            TASK_LIST_OPEN = false;
            initGui();
        });
        this.pageUp.tooltip(
            Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.task.previous_page")));
        this.pageDown.tooltip(
            Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.task.next_page")));
        this.pageClose
            .tooltip(Collections.singletonList(StatCollector.translateToLocal("gui.touhou_little_maid.task.close")));
        this.pageUp.enabled = TASK_PAGE > 0;
        this.pageDown.enabled = (TASK_PAGE + 1) * TASK_COUNT_PER_PAGE < this.notHiddenTasks.size();
        this.pageUp.visible = TASK_LIST_OPEN;
        this.pageDown.visible = TASK_LIST_OPEN;
        this.pageClose.visible = TASK_LIST_OPEN;
        addWidget(this.pageUp);
        addWidget(this.pageDown);
        addWidget(this.pageClose);
    }

    private void addTaskListButtons() {
        if (TASK_PAGE * TASK_COUNT_PER_PAGE >= this.notHiddenTasks.size()) {
            TASK_PAGE = 0;
        }
        for (int count = 0; count < TASK_COUNT_PER_PAGE; count++) {
            int index = TASK_PAGE * TASK_COUNT_PER_PAGE + count;
            if (index >= this.notHiddenTasks.size()) {
                break;
            }
            final IMaidTask task = this.notHiddenTasks.get(index);
            TaskButton button = new TaskButton(
                id(),
                this.guiLeft - 89,
                this.guiTop + 23 + 19 * count,
                task,
                () -> isTaskEnabled(task),
                TASK,
                () -> switchTask(task),
                () -> taskTooltip(task));
            button.visible = TASK_LIST_OPEN;
            addWidget(button);
        }
    }

    private void addScheduleButton() {
        this.scheduleButton = new ScheduleButton(id(), this.guiLeft + 9, this.guiTop + 187, this.maid, () -> {
            MaidSchedule next = this.maid.getSchedule()
                .next();
            this.maid.setSchedule(next);
            CommonProxy.NETWORK
                .sendToServer(MaidConfigMessage.schedule(this.maid.getEntityId(), (byte) next.ordinal()));
        });
        addWidget(this.scheduleButton);
    }

    private void addTabs() {
        int tab = getTabIndex();
        MaidTabButton main = new MaidTabButton(
            id(),
            this.guiLeft + 94,
            this.guiTop + 5,
            107,
            "main",
            SIDE,
            () -> sendTab(0));
        main.enabled = tab != 0;
        MaidTabButton taskConfig = new MaidTabButton(
            id(),
            this.guiLeft + 119,
            this.guiTop + 5,
            132,
            "task_config",
            SIDE,
            () -> sendTab(1));
        taskConfig.enabled = tab != 1;
        MaidTabButton maidConfig = new MaidTabButton(
            id(),
            this.guiLeft + 144,
            this.guiTop + 5,
            157,
            "maid_config",
            SIDE,
            () -> sendTab(2));
        maidConfig.enabled = tab != 2;
        addWidget(main);
        addWidget(taskConfig);
        addWidget(maidConfig);
    }

    // PORT: upstream client/gui/entity/maid/MaidSideTabs.java — open the built-in task entry.
    private void addGuideBookButton() {
        addWidget(
            new MaidSideTabButton(id(), this.guiLeft + 251, this.guiTop + 37, 0, SIDE, this::openGuideBook).tooltip(
                Arrays.asList(
                    StatCollector.translateToLocal("gui.touhou_little_maid.button.task_book"),
                    StatCollector.translateToLocal("gui.touhou_little_maid.button.task_book.desc"))));
    }

    private void openGuideBook() {
        IMaidTask task = this.maid.getTask();
        MinecraftForge.EVENT_BUS.post(new OpenPatchouliBookEvent(this.maid, task));
        // PORT: upstream compat/patchouli/OpenDefaultBook — leave other namespaces to their task providers.
        if (Minecraft.getMinecraft().currentScreen == this && task.getId()
            .startsWith(TouhouLittleMaid.MOD_ID + ":")) {
            GuiBook.open(false);
        }
    }

    // PORT: upstream client/gui/entity/maid/MaidSideTabs.java — open the embedded global config screen.
    private void addGlobalConfigButton() {
        addWidget(new MaidSideTabButton(id(), this.guiLeft + 251, this.guiTop + 62, 1, SIDE, () -> {
            var config = MenuIntegration.getConfigBuilder(null)
                .build();
            this.mc.thePlayer.closeScreen();
            this.mc.displayGuiScreen(config);
        }).tooltip(
            Arrays.asList(
                StatCollector.translateToLocal("gui.touhou_little_maid.button.global_config"),
                StatCollector.translateToLocal("gui.touhou_little_maid.button.global_config.desc"))));
    }

    protected final void sendTab(int tab) {
        CommonProxy.NETWORK.sendToServer(new MaidToggleTabMessage(this.maid.getEntityId(), tab));
    }

    private void sendFlags() {
        CommonProxy.NETWORK.sendToServer(MaidConfigMessage.flags(this.maid.getEntityId(), this.maid.getFlags()));
    }

    private void switchTask(IMaidTask task) {
        CommonProxy.NETWORK.sendToServer(new MaidTaskMessage(this.maid.getEntityId(), task.getId()));
    }

    private static List<String> stateTooltip(String key, boolean value) {
        return Arrays.asList(
            StatCollector.translateToLocal("gui.touhou_little_maid.button." + key + "." + value),
            StatCollector.translateToLocal("gui.touhou_little_maid.button." + key + ".desc"));
    }

    private List<String> maidInfoTooltip() {
        List<String> list = new ArrayList<>();
        String title = "§6§n" + StatCollector.translateToLocal("tooltips.touhou_little_maid.info.title");
        if (this.maid.isStruckByLightning()) {
            title += "§r §4❀";
        }
        if (this.status != null && this.status.isInvulnerable()) {
            title += "§r §9✟";
        }
        list.add(title);
        EntityLivingBase owner = this.maid.getOwner();
        if (owner != null) {
            String ownerName = owner.func_145748_c_()
                .getFormattedText();
            list.add(maidInfoLine("owner", ownerName));
        }
        list.add(maidInfoLine("model_name", MaidModelPacks.getDisplayName(this.maid.getSkinId())));
        list.add(maidInfoLine("experience", this.maid.getExperience()));
        list.add(maidInfoLine("favorability", this.maid.getFavorability()));
        int gomokuWins = this.status == null ? this.maid.getGomokuWinCount() : this.status.getGomokuWinCount();
        list.add(
            "§a█ §b" + ModBlocks.GOMOKU.getLocalizedName()
                + ": §r"
                + StatCollector.translateToLocalFormatted(
                    "tooltips.touhou_little_maid.info.game_skill.gomoku",
                    gomokuWins,
                    MaidGomokuAI.getRank(gomokuWins)));
        return list;
    }

    private static String maidInfoLine(String key, Object value) {
        return "§a█ §b" + StatCollector.translateToLocal("tooltips.touhou_little_maid.info." + key) + ": §r" + value;
    }

    private boolean isTaskEnabled(IMaidTask task) {
        TaskStatus taskStatus = this.status == null ? null : this.status.getTaskStatus(task.getId());
        return taskStatus == null || taskStatus.enabled();
    }

    private List<String> taskTooltip(IMaidTask task) {
        List<String> list = new ArrayList<>();
        String prefix = taskKey(task.getId());
        String key = prefix + ".desc";
        String desc = StatCollector.translateToLocal(key);
        if (!desc.equals(key)) {
            list.add("§6" + StatCollector.translateToLocal("task.touhou_little_maid.desc.title"));
            for (String line : desc.split("\\n")) {
                list.add("§7" + line);
            }
        }
        TaskStatus taskStatus = this.status == null ? null : this.status.getTaskStatus(task.getId());
        if (taskStatus != null) {
            if (!taskStatus.enabled()) {
                addConditionTooltips(list, prefix, "enable_condition", taskStatus.enableConditions());
            }
            if (!taskStatus.conditions()
                .isEmpty()) {
                addConditionTooltips(list, prefix, "condition", taskStatus.conditions());
            }
        }
        if (this.mc.gameSettings.advancedItemTooltips) {
            String id = task.getId();
            list.add(" ");
            list.add(
                "§8" + StatCollector.translateToLocalFormatted(
                    "task.touhou_little_maid.advanced.id",
                    id.substring(id.indexOf(':') + 1)));
        }
        return list;
    }

    private static void addConditionTooltips(List<String> lines, String prefix, String section,
        List<Condition> conditions) {
        lines.add(" ");
        lines.add("§6" + StatCollector.translateToLocal("task.touhou_little_maid.desc." + section));
        for (Condition condition : conditions) {
            String description = StatCollector.translateToLocal(prefix + "." + section + "." + condition.key());
            lines.add("- " + (condition.met() ? "§a" : "§c") + description);
        }
    }

    private static String taskKey(String id) {
        int index = id.indexOf(':');
        return index < 0 ? "task." + id : "task." + id.substring(0, index) + "." + id.substring(index + 1);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawModInfo();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BG);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, 256, 256);

        renderAdditionBackground(partialTicks, mouseX, mouseY);
        drawMaidSlots();
        drawMaidCharacter(mouseX, mouseY);
        drawBaseInfo();
        drawTaskListBackground();
        drawSideTabBackground();
    }

    private void drawSideTabBackground() {
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + 256, this.guiTop + 37, 235, 107, 21, 50);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        drawNumberScale(this.maid.getHealth(), 63, 114);
        drawNumberScale(this.maid.getTotalArmorValue(), 63, 125);
        drawNumberScale(this.maid.getExperience() / 120, 63, 136);
        drawNumberScale(this.maid.getFavorabilityLevel(), 63, 147);
        drawTaskPageCount();
        drawCurrentTaskText();
        renderAddition(0.0F, mouseX, mouseY);
        drawEffectInfo();
    }

    private void drawEffectInfo() {
        if (TASK_LIST_OPEN || this.status == null) {
            return;
        }
        int y = 10;
        for (Effect effect : this.status.getEffects()) {
            int id = effect.id();
            if (id < 0 || id >= Potion.potionTypes.length || Potion.potionTypes[id] == null) {
                continue;
            }
            Potion potion = Potion.potionTypes[id];
            String name = StatCollector.translateToLocal(potion.getName());
            if (effect.amplifier() >= 1 && effect.amplifier() <= 9) {
                name += " " + StatCollector.translateToLocal("enchantment.level." + (effect.amplifier() + 1));
            }
            String duration = StringUtils.ticksToElapsedTime(effect.duration());
            String text = name + " " + duration;
            this.fontRendererObj.drawStringWithShadow(
                text,
                -this.fontRendererObj.getStringWidth(text) - 3,
                y,
                potion.isBadEffect() ? 0xFF5555 : 0x55FF55);
            y += 10;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        MinecraftForge.EVENT_BUS.post(
            new MaidContainerGuiEvent.Render(
                this,
                this.guiLeft,
                this.guiTop,
                this.eventButtons,
                mouseX,
                mouseY,
                partialTicks));
        drawButtonTooltips(mouseX, mouseY);
        renderAdditionTooltip(mouseX, mouseY);
        MinecraftForge.EVENT_BUS.post(
            new MaidContainerGuiEvent.Tooltip(
                this,
                this.guiLeft,
                this.guiTop,
                this.eventButtons,
                mouseX,
                mouseY,
                partialTicks));
        drawKeyboardFocus();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (this.mc.currentScreen != this) {
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            focusNextButton(isShiftKeyDown());
            return;
        } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER
            || keyCode == Keyboard.KEY_SPACE) {
                activateFocusedButton();
                return;
            }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        this.keyboardFocusVisible = false;
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 || this.mc.currentScreen != this) {
            return;
        }
        this.keyboardFocusedButton = null;
        for (GuiButton button : this.buttonList) {
            if (isKeyboardFocusable(button) && mouseX >= button.xPosition
                && mouseY >= button.yPosition
                && mouseX < button.xPosition + button.width
                && mouseY < button.yPosition + button.height) {
                this.keyboardFocusedButton = button;
                break;
            }
        }
    }

    /** Exposed for native GUI regression checks; focus remains local to this screen. */
    public GuiButton getKeyboardFocusedButton() {
        return this.keyboardFocusedButton;
    }

    /** Clears keyboard focus when a child GUI consumes a click outside its buttons. */
    protected final void clearKeyboardFocus() {
        this.keyboardFocusedButton = null;
        this.keyboardFocusVisible = false;
    }

    private void focusNextButton(boolean backwards) {
        List<GuiButton> focusable = new ArrayList<>();
        for (GuiButton button : this.buttonList) {
            if (isKeyboardFocusable(button)) {
                focusable.add(button);
            }
        }
        if (focusable.isEmpty()) {
            this.keyboardFocusedButton = null;
            return;
        }
        int current = focusable.indexOf(this.keyboardFocusedButton);
        if (current < 0) {
            current = backwards ? 0 : -1;
        }
        int next = Math.floorMod(current + (backwards ? -1 : 1), focusable.size());
        this.keyboardFocusedButton = focusable.get(next);
        this.keyboardFocusVisible = true;
    }

    private boolean isKeyboardFocusable(GuiButton button) {
        return button != null && button.visible
            && button.enabled
            && button.width > 0
            && button.height > 0
            && button.xPosition < this.width
            && button.yPosition < this.height
            && button.xPosition + button.width > 0
            && button.yPosition + button.height > 0;
    }

    private void activateFocusedButton() {
        GuiButton button = this.keyboardFocusedButton;
        if (!isKeyboardFocusable(button)) {
            this.keyboardFocusedButton = null;
            return;
        }
        int mouseX = Math.max(0, button.xPosition)
            + (Math.min(this.width, button.xPosition + button.width) - Math.max(0, button.xPosition)) / 2;
        int mouseY = Math.max(0, button.yPosition)
            + (Math.min(this.height, button.yPosition + button.height) - Math.max(0, button.yPosition)) / 2;
        if (!button.mousePressed(this.mc, mouseX, mouseY)) {
            return;
        }
        ActionPerformedEvent.Pre event = new ActionPerformedEvent.Pre(this, button, this.buttonList);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return;
        }
        event.button.func_146113_a(this.mc.getSoundHandler());
        actionPerformed(event.button);
        if (this.equals(this.mc.currentScreen)) {
            MinecraftForge.EVENT_BUS.post(new ActionPerformedEvent.Post(this, event.button, this.buttonList));
        }
        if (this.mc.currentScreen != this) {
            this.keyboardFocusedButton = null;
        }
    }

    private void drawKeyboardFocus() {
        GuiButton button = this.keyboardFocusedButton;
        if (!this.keyboardFocusVisible || !isKeyboardFocusable(button)) {
            return;
        }
        int left = Math.max(0, button.xPosition - 2);
        int top = Math.max(0, button.yPosition - 2);
        int right = Math.min(this.width, button.xPosition + button.width + 2);
        int bottom = Math.min(this.height, button.yPosition + button.height + 2);
        boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 0.83F, 0.29F, 1.0F);
        drawKeyboardFocusQuad(left, top, right, top + 1);
        drawKeyboardFocusQuad(left, bottom - 1, right, bottom);
        drawKeyboardFocusQuad(left, top + 1, left + 1, bottom - 1);
        drawKeyboardFocusQuad(right - 1, top + 1, right, bottom - 1);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (depthEnabled) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
        if (textureEnabled) {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
        if (lightingEnabled) {
            GL11.glEnable(GL11.GL_LIGHTING);
        }
        if (blendEnabled) {
            GL11.glEnable(GL11.GL_BLEND);
        }
    }

    private static void drawKeyboardFocusQuad(int left, int top, int right, int bottom) {
        // Match vanilla GUI winding so face culling does not hide the outline.
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(left, bottom);
        GL11.glVertex2f(right, bottom);
        GL11.glVertex2f(right, top);
        GL11.glVertex2f(left, top);
        GL11.glEnd();
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (!TASK_LIST_OPEN) {
            return;
        }
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (mouseX >= this.guiLeft - 93 && mouseX < this.guiLeft + 1
            && mouseY >= this.guiTop + 5
            && mouseY < this.guiTop + 256) {
            if (wheel > 0) {
                if (TASK_PAGE > 0) {
                    TASK_PAGE--;
                    initGui();
                }
            } else if (TASK_PAGE * TASK_COUNT_PER_PAGE + TASK_COUNT_PER_PAGE < this.notHiddenTasks.size()) {
                TASK_PAGE++;
                initGui();
            }
        }
    }

    private void drawButtonTooltips(int mouseX, int mouseY) {
        for (ITooltipButton tooltipButton : this.tooltipButtons) {
            GuiButton button = (GuiButton) tooltipButton;
            if (!button.visible) {
                continue;
            }
            if (mouseX >= button.xPosition && mouseY >= button.yPosition
                && mouseX < button.xPosition + button.width
                && mouseY < button.yPosition + button.height) {
                List<String> lines = tooltipButton.getTooltip();
                if (lines != null && !lines.isEmpty()) {
                    drawHoveringText(lines, mouseX, mouseY, this.fontRendererObj);
                }
            }
        }
    }

    private void drawModInfo() {
        this.drawCenteredString(
            this.fontRendererObj,
            "1.7.10-" + Tags.VERSION,
            this.guiLeft + 40,
            this.guiTop - 10,
            0x808080);
    }

    private void drawTaskPageCount() {
        if (!TASK_LIST_OPEN) {
            return;
        }
        String text = String.format("%d/%d", TASK_PAGE + 1, (this.notHiddenTasks.size() - 1) / TASK_COUNT_PER_PAGE + 1);
        this.fontRendererObj.drawString(text, -48, 12, 0x333333, false);
    }

    private void drawCurrentTaskText() {
        IMaidTask task = MaidTaskManager.get(this.maid.getTaskId());
        if (task == null) {
            return;
        }
        ItemStack icon = task.getIcon();
        if (icon != null) {
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), icon, 6, 161);
            RenderHelper.disableStandardItemLighting();
        }
        List<?> lines = this.fontRendererObj.listFormattedStringToWidth(task.getName(), 42);
        if (!lines.isEmpty()) {
            this.fontRendererObj.drawString(String.valueOf(lines.get(0)), 28, 165, 0x333333, false);
        }
    }

    /** Slot frames use the vanilla sheet; empty equipment icons are drawn by the main page. */
    protected void drawMaidSlots() {
        if (!(this.inventorySlots instanceof MaidContainer)) {
            return;
        }
        int firstMaidSlot = AbstractMaidContainer.PLAYER_INVENTORY_SIZE;
        this.mc.getTextureManager()
            .bindTexture(SLOT_BG);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int slotEnd = this.inventorySlots.inventorySlots.size();
        if (this.inventorySlots instanceof MaidBaubleContainer bauble) {
            slotEnd -= bauble.getUnlockedSlots();
        }
        for (int i = firstMaidSlot; i < slotEnd; i++) {
            Slot slot = (Slot) this.inventorySlots.inventorySlots.get(i);
            drawTexturedModalRect(
                this.guiLeft + slot.xDisplayPosition - 1,
                this.guiTop + slot.yDisplayPosition - 1,
                7,
                17,
                18,
                18);
        }
    }

    private void drawMaidCharacter(int mouseX, int mouseY) {
        ScaledResolution resolution = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight);
        int scale = resolution.getScaleFactor();
        int x = (this.guiLeft + 6) * scale;
        // Upstream scissor rect starts at topPos+12 and is 95 high; its bottom
        // edge is topPos+107 in GUI space.
        int y = this.mc.displayHeight - (this.guiTop + 107) * scale;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x, y, 67 * scale, 95 * scale);
        GuiInventory.func_147046_a(
            this.guiLeft + 40,
            this.guiTop + 100,
            40,
            this.guiLeft + 40 - mouseX,
            this.guiTop + 70 - 20 - mouseY,
            this.maid);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private void drawBaseInfo() {
        // Health.
        drawBarIcon(53, 113, 0, 0);
        drawBarFrame(5, 113);
        double health = this.maid.getHealth() / (double) this.maid.getMaxHealth();
        drawBarFill(7, 115, 18, health);

        // Armour.
        drawBarIcon(53, 124, 9, 0);
        drawBarFrame(5, 124);
        double armor = Math.min(this.maid.getTotalArmorValue() / 20.0D, 1.0D);
        drawBarFill(7, 126, 23, armor);

        // Experience: upstream shows the level count and the remainder percent.
        drawBarIcon(53, 135, 18, 0);
        drawBarFrame(5, 135);
        int experience = this.maid.getExperience();
        double percent = (experience % 120) / 120.0D;
        drawBarFill(7, 137, 28, percent);

        // Favorability.
        drawBarIcon(53, 146, 27, 0);
        drawBarFrame(5, 146);
        drawBarFill(7, 148, 33, this.maid.getFavorabilityLevelPercent());

        // Tab strip and the decorative bottom-left plate.
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + 94, this.guiTop + 7, 107, 0, 149, 21);
        drawTexturedModalRect(this.guiLeft + 6, this.guiTop + 178, 0, 47, 67, 25);
    }

    private void drawBarIcon(int x, int y, int u, int v) {
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + x, this.guiTop + y, u, v, 9, 9);
    }

    private void drawBarFrame(int x, int y) {
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + x, this.guiTop + y, 0, 9, 47, 9);
    }

    private void drawBarFill(int x, int y, int v, double percent) {
        double clamped = Math.max(0.0D, Math.min(1.0D, percent));
        int width = (int) (43.0D * clamped);
        if (width <= 0) {
            return;
        }
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + x, this.guiTop + y, 2, v, width, 5);
    }

    private void drawNumberScale(double value, int x, int y) {
        String text = formatScale((long) value);
        GL11.glPushMatrix();
        GL11.glScalef(0.5F, 0.5F, 1.0F);
        this.fontRendererObj.drawString(text, x * 2, y * 2 + this.fontRendererObj.FONT_HEIGHT / 2, 0x555555, false);
        GL11.glPopMatrix();
    }

    private void drawTaskListBackground() {
        if (!TASK_LIST_OPEN) {
            return;
        }
        this.mc.getTextureManager()
            .bindTexture(TASK);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft - 93, this.guiTop + 5, 0, 0, 92, 251);
    }

    /**
     * PORT: upstream {@code formatScale} — compact 4 character numbers
     * (00..999, 1.0K..999K, 1.0M..).
     */
    private static String formatScale(long value) {
        if (value >= 1000000000L) {
            long unit = value / 1000000000L;
            return unit < 10 ? unit + "." + (value % 1000000000L / 100000000L) + "G" : unit + "G";
        } else if (value >= 1000000L) {
            long unit = value / 1000000L;
            return unit < 10 ? unit + "." + (value % 1000000L / 100000L) + "M" : unit + "M";
        } else if (value >= 1000L) {
            long unit = value / 1000L;
            return unit < 10 ? unit + "." + (value % 1000L / 100L) + "K" : unit + "K";
        }
        return DECIMAL_FORMAT.format(value);
    }
}
