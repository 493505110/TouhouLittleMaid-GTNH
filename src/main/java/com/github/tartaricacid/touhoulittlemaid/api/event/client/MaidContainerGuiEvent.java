package com.github.tartaricacid.touhoulittlemaid.api.event.client;

import java.util.Map;

import net.minecraft.client.gui.GuiButton;

import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainerGui;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream api/event/client/MaidContainerGuiEvent — replace modern
 * widgets and GuiGraphics with Forge 1.7.10 GuiButton and immediate drawing.
 *
 * <p>
 * These events are client-only extension points for the maid main GUI. The
 * same button map is shared by all three phases, so a button added during
 * {@link Init} can be inspected by later render and tooltip listeners.
 * </p>
 */
@SideOnly(Side.CLIENT)
public abstract class MaidContainerGuiEvent extends Event {

    protected final AbstractMaidContainerGui gui;
    protected final int leftPos;
    protected final int topPos;
    protected final Map<String, GuiButton> buttons;

    protected MaidContainerGuiEvent(AbstractMaidContainerGui gui, int leftPos, int topPos,
        Map<String, GuiButton> buttons) {
        this.gui = gui;
        this.leftPos = leftPos;
        this.topPos = topPos;
        this.buttons = buttons;
    }

    public AbstractMaidContainerGui getGui() {
        return this.gui;
    }

    public int getLeftPos() {
        return this.leftPos;
    }

    public int getTopPos() {
        return this.topPos;
    }

    public GuiButton getButton(String name) {
        return this.buttons.get(name);
    }

    public boolean hasButton(String name) {
        return this.buttons.containsKey(name);
    }

    public static final class Init extends MaidContainerGuiEvent {

        public Init(AbstractMaidContainerGui gui, int leftPos, int topPos, Map<String, GuiButton> buttons) {
            super(gui, leftPos, topPos, buttons);
        }

        /** Adds a named button when the name is not already claimed. */
        public void addButton(String name, GuiButton button) {
            if (name != null && button != null && !this.buttons.containsKey(name)) {
                button.id = this.gui.nextEventButtonId();
                this.buttons.put(name, button);
            }
        }

        /** Adds a button and a click callback, since 1.7.10 GuiButton has no embedded press action. */
        public void addButton(String name, GuiButton button, Runnable onPress) {
            addButton(name, button);
            if (button != null && this.buttons.get(name) == button && onPress != null) {
                this.gui.setEventButtonAction(button, onPress);
            }
        }

        public void removeButton(String name) {
            this.buttons.remove(name);
        }
    }

    public static final class Render extends MaidContainerGuiEvent {

        private final int mouseX;
        private final int mouseY;
        private final float partialTicks;

        public Render(AbstractMaidContainerGui gui, int leftPos, int topPos, Map<String, GuiButton> buttons, int mouseX,
            int mouseY, float partialTicks) {
            super(gui, leftPos, topPos, buttons);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTicks = partialTicks;
        }

        public int getMouseX() {
            return this.mouseX;
        }

        public int getMouseY() {
            return this.mouseY;
        }

        public float getPartialTicks() {
            return this.partialTicks;
        }
    }

    public static final class Tooltip extends MaidContainerGuiEvent {

        private final int mouseX;
        private final int mouseY;
        private final float partialTicks;

        public Tooltip(AbstractMaidContainerGui gui, int leftPos, int topPos, Map<String, GuiButton> buttons,
            int mouseX, int mouseY, float partialTicks) {
            super(gui, leftPos, topPos, buttons);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTicks = partialTicks;
        }

        public int getMouseX() {
            return this.mouseX;
        }

        public int getMouseY() {
            return this.mouseY;
        }

        public float getPartialTicks() {
            return this.partialTicks;
        }
    }
}
