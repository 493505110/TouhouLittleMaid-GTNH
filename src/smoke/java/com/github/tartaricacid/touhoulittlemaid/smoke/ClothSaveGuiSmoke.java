// SPDX-License-Identifier: MIT
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigCategory;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.AutoConfig;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigManager;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.event.ConfigSerializeEvent.Result;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer.ConfigSerializer;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.ClothConfigScreen;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;

import sun.misc.Unsafe;

/** Headless regression of the real ClothConfigScreen.save failure and retry paths. */
public final class ClothSaveGuiSmoke {

    @Config(name = "cloth-save-gui-smoke")
    public static final class Data implements ConfigData {

        public int count = 1;
    }

    private static final class Serializer implements ConfigSerializer<Data> {

        private boolean fail = true;
        private int calls;
        private int persisted = 1;

        @Override
        public void serialize(Data config) throws SerializationException {
            calls++;
            if (fail) throw new SerializationException(new IOException("simulated persistence failure"));
            persisted = config.count;
        }

        @Override
        public Data deserialize() {
            return new Data();
        }

        @Override
        public Data createDefault() {
            return new Data();
        }
    }

    public static final class HeadlessMinecraft extends Minecraft {

        private int displayCalls;

        private HeadlessMinecraft() {
            super(null, 0, 0, false, false, null, null, null, null, null, null, null);
            throw new AssertionError("Unsafe allocation must bypass this constructor");
        }

        @Override
        public void displayGuiScreen(GuiScreen screen) {
            displayCalls++;
            currentScreen = screen;
        }
    }

    public static void main(String[] args) throws Exception {
        Serializer serializer = new Serializer();
        ConfigManager<Data> manager = (ConfigManager<Data>) AutoConfig
            .register(Data.class, (definition, type) -> serializer);
        require(serializer.calls == 1, "startup attempted save without failing registration");
        manager.save();
        require(serializer.calls == 2, "public save remains forgiving");
        expectFailure(manager::saveOrThrow, "strict serialization failure");
        require(serializer.calls == 3, "strict save called serializer");

        HeadlessMinecraft minecraft = (HeadlessMinecraft) unsafe().allocateInstance(HeadlessMinecraft.class);
        GuiScreen parent = new GuiScreen();
        ClothConfigScreen screen = (ClothConfigScreen) AutoConfig.getConfigScreen(Data.class, parent)
            .get();
        Field categoriesField = ClothConfigScreen.class.getDeclaredField("categories");
        categoriesField.setAccessible(true);
        List<ConfigCategory> categories = (List<ConfigCategory>) categoriesField.get(screen);
        require(
            categories.size() == 1 && categories.get(0)
                .getEntries()
                .size() == 1,
            "real AutoConfig provider generated count field");
        ValueEntry<Integer> entry = (ValueEntry<Integer>) categories.get(0)
            .getEntries()
            .get(0);
        require(entry.getValue() == 1, "real AutoConfig provider read original count");
        entry.setValue(9);
        Field mc = GuiScreen.class.getDeclaredField("mc");
        mc.setAccessible(true);
        mc.set(screen, minecraft);
        Method save = ClothConfigScreen.class.getDeclaredMethod("save", List.class);
        save.setAccessible(true);
        Field saveError = ClothConfigScreen.class.getDeclaredField("saveError");
        saveError.setAccessible(true);

        minecraft.currentScreen = screen;
        save.invoke(screen, List.<AbstractConfigListEntry<?>>of(entry));
        require(minecraft.currentScreen == screen, "failure retained actual config screen");
        require(minecraft.displayCalls == 0, "failure did not close current config screen");
        require(saveError.get(screen) instanceof String error && !error.isEmpty(), "failure displayed saveError");
        require(entry.getValue() == 9 && entry.isEdited(), "failure retained editable draft");
        require(manager.getConfig().count == 1, "failure restored live config without changing the draft");
        require(serializer.persisted == 1, "failure did not persist value");

        Method cancel = ClothConfigScreen.class.getDeclaredMethod("cancel");
        cancel.setAccessible(true);
        cancel.invoke(screen);
        require(minecraft.currentScreen instanceof net.minecraft.client.gui.GuiYesNo, "discard asks for confirmation");
        Method accept = net.minecraft.client.gui.GuiYesNo.class
            .getDeclaredMethod("actionPerformed", net.minecraft.client.gui.GuiButton.class);
        accept.setAccessible(true);
        accept.invoke(minecraft.currentScreen, new net.minecraft.client.gui.GuiButton(0, 0, 0, "Discard"));
        require(
            minecraft.currentScreen == parent && manager.getConfig().count == 1,
            "discard closes with original config");
        ClothConfigScreen reopened = (ClothConfigScreen) AutoConfig.getConfigScreen(Data.class, parent)
            .get();
        List<ConfigCategory> reopenedCategories = (List<ConfigCategory>) categoriesField.get(reopened);
        require(
            reopenedCategories.getFirst()
                .getEntries()
                .getFirst()
                .getValue()
                .equals(1),
            "reopening after discard reads original value");
        minecraft.displayCalls = 0;

        GuiScreen confirmation = new GuiScreen();
        minecraft.currentScreen = confirmation;
        save.invoke(screen, List.<AbstractConfigListEntry<?>>of(entry));
        require(
            minecraft.currentScreen == screen && minecraft.displayCalls == 1,
            "failed confirmed save restored editor");
        serializer.fail = false;
        save.invoke(screen, List.<AbstractConfigListEntry<?>>of(entry));
        require(serializer.persisted == 9, "retry persisted draft");
        require(minecraft.currentScreen == parent && minecraft.displayCalls == 2, "successful retry closed to parent");

        int callsBeforeListener = serializer.calls;
        boolean[] block = { true };
        manager.registerSaveListener((holder, data) -> block[0] ? Result.FAIL : Result.PASS);
        manager.save();
        require(serializer.calls == callsBeforeListener, "public listener cancellation remained quiet");
        expectFailure(manager::saveOrThrow, "strict listener cancellation");
        require(serializer.calls == callsBeforeListener, "strict listener cancellation skipped serializer");
        block[0] = false;
        manager.saveOrThrow();
        require(serializer.calls == callsBeforeListener + 1, "strict save retried after listener recovery");
        partialCallbackFailure(minecraft, parent, mc, save);
        System.out.println(
            "CLOTH_SAVE_GUI_PASS provider=actual startup=forgiving strict=reported draft=retained discard=restored confirmation=restored retry=saved listener=reported");
    }

    private static void partialCallbackFailure(HeadlessMinecraft minecraft, GuiScreen parent, Field mc, Method save)
        throws Exception {
        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent);
        int[] backing = { 1 };
        int[] laterCalls = { 0 };
        ValueEntry<Integer> first = builder.entryBuilder()
            .startIntField(new net.minecraft.util.ChatComponentText("first"), 1)
            .setSaveConsumer(value -> {
                backing[0] = value;
                if (value == 9) throw new IllegalStateException("partially applied callback");
            })
            .build();
        first.setValue(9);
        ValueEntry<Integer> later = builder.entryBuilder()
            .startIntField(new net.minecraft.util.ChatComponentText("later"), 1)
            .setSaveConsumer(value -> laterCalls[0]++)
            .build();
        later.setValue(2);
        ValueEntry<Integer> untouched = builder.entryBuilder()
            .startIntField(new net.minecraft.util.ChatComponentText("untouched"), 1)
            .setSaveConsumer(value -> laterCalls[0]++)
            .build();
        var group = builder.entryBuilder()
            .startSubCategory(new net.minecraft.util.ChatComponentText("group"), List.of(first, later, untouched))
            .build();
        builder.getOrCreateCategory(new net.minecraft.util.ChatComponentText("callbacks"))
            .addEntry(group);
        ClothConfigScreen screen = new ClothConfigScreen(builder);
        mc.set(screen, minecraft);
        minecraft.currentScreen = screen;
        save.invoke(screen, List.of(group));
        require(backing[0] == 1 && first.getValue() == 9, "partial callback restored backing and retained draft");
        require(laterCalls[0] == 0, "unattempted callbacks were not restored");
        require(minecraft.currentScreen == screen, "partial callback failure keeps editor open");
    }

    private static Unsafe unsafe() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }

    private static void expectFailure(Runnable runnable, String label) {
        try {
            runnable.run();
            throw new AssertionError(label + " did not report failure");
        } catch (IllegalStateException expected) {
            System.out.println("CLOTH_EXPECTED_FAILURE " + label);
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
