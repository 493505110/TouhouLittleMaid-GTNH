package com.github.tartaricacid.touhoulittlemaid.gui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.ScreenShotHelper;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Entry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Installation;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.PackType;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Status;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real native controls with a local catalog; excluded from the distribution JAR. */
@Mod(
    modid = "tlm_pack_gui_smoke",
    name = "Maid pack download GUI smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPackDownloadGuiSmoke {

    private GuiMaidPackDownloads gui;
    private List<Entry> entries;
    private Path folder;
    private Path installedFile;
    private int ticks;
    private int phase;
    private int delay;
    private int checks;
    private boolean finished;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance().bus().register(this);
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (finished || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (++ticks > 1200) throw new AssertionError("native GUI smoke timed out");
            if (gui == null) {
                if (!(mc.currentScreen instanceof GuiMainMenu)) return;
                setup(mc);
                verifyControls(mc);
                phase = 1;
                delay = 8;
                return;
            }
            if (delay-- > 0) return;
            if (phase == 1) {
                screenshot(mc, "01-download-all.png");
                chooseCategory(-3);
                phase = 2;
                delay = 4;
            } else if (phase == 2) {
                screenshot(mc, "02-download-chair.png");
                chooseCategory(-4);
                select(entries.get(2));
                phase = 3;
                delay = 4;
            } else if (phase == 3) {
                screenshot(mc, "03-download-conflict.png");
                chooseCategory(-1);
                select(entries.get(0));
                click(5);
                require(field("download") != null, "delete starts a background operation");
                require(!button(4).enabled && !button(5).enabled && !button(0).enabled, "mutation disables navigation and archive actions");
                phase = 4;
            } else if (phase == 4) {
                gui.updateScreen();
                if (field("download") != null) return;
                require(!Files.exists(installedFile), "real asynchronous delete removes identified ZIP");
                require(installation(entries.get(0)).status() == Status.ABSENT, "completed delete refreshes cached local state");
                require(button(4).enabled && !button(5).enabled, "deleted pack offers install and disables delete");
                require("deleted".equals(field("status")), "delete reports restart boundary status");
                require(Files.exists(folder.resolve("legacy-chair.zip")), "delete retains other catalog archive");
                require(Files.exists(folder.resolve("conflict.zip")), "delete retains unknown same-name archive");
                chooseCategory(-5);
                require(visible().equals(List.of(entries.get(1))), "update category remains accurate after mutation");
                select(entries.get(1));
                phase = 5;
                delay = 8;
            } else if (phase == 5) {
                screenshot(mc, "04-download-updates-after-delete.png");
                require(field("catalog") == null, "offline fixture never starts remote catalog request");
                writeResult(mc, "PASS\n");
                System.out.println("MAID_PACK_DOWNLOAD_GUI_PASS checks=" + checks);
                finished = true;
                mc.shutdown();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            try {
                writeResult(mc, "FAIL: " + failure + "\n");
            } catch (IOException writeFailure) {
                failure.addSuppressed(writeFailure);
            }
            finished = true;
            mc.shutdown();
        }
    }

    private void setup(Minecraft mc) throws Exception {
        folder = mc.mcDataDir.toPath().resolve("tlm_custom_pack");
        Files.createDirectories(folder);
        byte[] maid = archive("current-maid", PackType.MAID);
        byte[] chair = archive("current-chair", PackType.CHAIR);
        byte[] oldChair = archive("old-chair", PackType.CHAIR);
        byte[] sound = archive("expected-sound", PackType.SOUND);
        byte[] mixed = archive("mixed", PackType.MAID, PackType.CHAIR, PackType.SOUND);
        List<Entry> catalog = new ArrayList<>();
        catalog.add(entry("已安装女仆", "current-maid.zip", maid, List.of(PackType.MAID), List.of(), ""));
        catalog.add(entry("可更新坐垫", "chair-v2.zip", chair, List.of(PackType.CHAIR), List.of(checksum(oldChair)), ""));
        catalog.add(entry("同名冲突音效", "conflict.zip", sound, List.of(PackType.SOUND), List.of(), ""));
        catalog.add(entry("混合资源包", "mixed.zip", mixed, List.of(PackType.MAID, PackType.CHAIR, PackType.SOUND), List.of(), "catalogneedle"));
        for (int index = 0; index < 4; index++) {
            byte[] bytes = archive("extra-" + index, PackType.MAID);
            catalog.add(entry("额外女仆 " + index, "extra-" + index + ".zip", bytes, List.of(PackType.MAID), List.of(), ""));
        }
        entries = List.copyOf(catalog);
        installedFile = Files.write(folder.resolve("renamed-current.zip"), maid);
        Files.write(folder.resolve("legacy-chair.zip"), oldChair);
        Files.write(folder.resolve("conflict.zip"), archive("unknown-sound", PackType.SOUND));
        gui = new GuiMaidPackDownloads(null);
        setField("entries", entries);
        setField("installations", MaidPackDownloads.inspect(entries, folder));
        setField("status", "");
        mc.displayGuiScreen(gui);
    }

    private void verifyControls(Minecraft mc) throws Exception {
        require(visible().size() == 8, "all category includes every known type");
        checkButtonBounds();
        chooseCategory(-2);
        require(visible().size() == 6 && visible().contains(entries.get(3)), "maid category includes mixed pack");
        chooseCategory(-3);
        require(visible().equals(List.of(entries.get(1), entries.get(3))), "chair category includes mixed pack");
        chooseCategory(-4);
        require(visible().equals(List.of(entries.get(2), entries.get(3))), "sound category includes mixed pack");
        chooseCategory(-5);
        require(visible().equals(List.of(entries.get(1))), "update category uses old CRC state");
        select(entries.get(1));
        require(button(4).enabled && button(5).enabled, "outdated pack enables update and delete");
        chooseCategory(-1);
        select(entries.get(0));
        require(!button(4).enabled && button(5).enabled, "current pack disables reinstall and enables delete");
        select(entries.get(2));
        require(!button(4).enabled && !button(5).enabled, "conflicted pack disables update and delete");
        click(2);
        require((Integer) field("page") == 1, "next button reaches second page");
        Set<Integer> ids = new HashSet<>();
        for (GuiButton button : buttons()) require(ids.add(button.id), "second-page button IDs remain unique");
        require(button(16).enabled && button(17).enabled, "second-page rows are independently addressable");
        click(16);
        require(field("selected") == entries.get(6), "second-page row click selects pack without changing category");
        GuiTextField search = (GuiTextField) field("searchField");
        search.setFocused(true);
        search.setText("catalogneedle!");
        search.setCursorPositionEnd();
        gui.keyTyped('\b', Keyboard.KEY_BACK);
        require(visible().equals(List.of(entries.get(3))), "search-field edit filters catalog keyword");
        require((Integer) field("page") == 0, "typing resets pagination");
        search.setCursorPosition(3);
        search.setSelectionPos(7);
        gui.setWorldAndResolution(mc, 320, 240);
        require("catalogneedle".equals(field("search")), "resize preserves search draft");
        GuiTextField resizedSearch = (GuiTextField) field("searchField");
        require(resizedSearch.isFocused(), "resize preserves text focus");
        require(resizedSearch.getCursorPosition() == 3 && resizedSearch.getSelectionEnd() == 7, "resize preserves cursor and selection");
        require(Keyboard.areRepeatEventsEnabled(), "search GUI enables keyboard repeat");
        require(visible().equals(List.of(entries.get(3))), "resize preserves filtered results");
        checkButtonBounds();
        resizedSearch.setCursorPositionEnd();
        resizedSearch.setSelectionPos(resizedSearch.getText().length());
        for (int index = 0; index < "catalogneedle".length(); index++) gui.keyTyped('\b', Keyboard.KEY_BACK);
        require(visible().size() == 8 && "".equals(field("search")), "backspace clears search and restores results");
        select(entries.get(0));
        System.out.println("MAID_PACK_DOWNLOAD_GUI_TYPES_SEARCH_RESIZE_PASS");
    }

    private void checkButtonBounds() throws Exception {
        for (GuiButton button : buttons()) {
            require(button.xPosition >= 0 && button.yPosition >= 0 && button.xPosition + button.width <= gui.width
                && button.yPosition + button.height <= gui.height, "button remains inside " + gui.width + "x" + gui.height);
        }
    }

    private void chooseCategory(int id) throws Exception {
        if (button(id).enabled) click(id);
    }

    private void select(Entry entry) throws Exception {
        int index = visible().indexOf(entry);
        require(index >= 0, "selected fixture is visible in category");
        int page = index / 6;
        while ((Integer) field("page") < page) click(2);
        while ((Integer) field("page") > page) click(1);
        GuiButton row = button(index + 10);
        if (row.enabled) click(row.id);
        require(field("selected") == entry, "row selects expected entry");
    }

    private void click(int id) throws Exception {
        GuiButton button = button(id);
        require(button.enabled, "clicked control is enabled: " + id);
        gui.mouseClicked(button.xPosition + button.width / 2, button.yPosition + button.height / 2, 0);
    }

    private GuiButton button(int id) throws Exception {
        return buttons().stream().filter(button -> button.id == id).findFirst().orElseThrow(() -> new AssertionError("missing button " + id));
    }

    @SuppressWarnings("unchecked")
    private List<GuiButton> buttons() throws Exception {
        Field field = GuiScreen.class.getDeclaredField("buttonList");
        field.setAccessible(true);
        return (List<GuiButton>) field.get(gui);
    }

    @SuppressWarnings("unchecked")
    private List<Entry> visible() throws Exception {
        return (List<Entry>) field("visibleEntries");
    }

    @SuppressWarnings("unchecked")
    private Installation installation(Entry entry) throws Exception {
        return ((java.util.Map<Entry, Installation>) field("installations")).get(entry);
    }

    private Object field(String name) throws Exception {
        Field field = GuiMaidPackDownloads.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(gui);
    }

    private void setField(String name, Object value) throws Exception {
        Field field = GuiMaidPackDownloads.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(gui, value);
    }

    private static Entry entry(String name, String filename, byte[] bytes, List<PackType> types, List<Long> old, String keyword) {
        return new Entry(name, "原生离线下载页验收", filename, bytes.length, checksum(bytes), "", types, old, keyword);
    }

    private static byte[] archive(String marker, PackType... types) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (PackType type : types) {
                String descriptor = switch (type) {
                    case MAID -> "maid_model";
                    case CHAIR -> "maid_chair";
                    case SOUND -> "maid_sound";
                };
                ZipEntry entry = new ZipEntry("assets/fixture/" + descriptor + ".json");
                entry.setTime(0);
                zip.putNextEntry(entry);
                zip.write(("{\"fixture\":\"" + marker + "\"}").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static long checksum(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes);
        return crc.getValue();
    }

    private static void screenshot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private static void writeResult(Minecraft mc, String value) throws IOException {
        Files.writeString(mc.mcDataDir.toPath().resolve("result.txt"), value, StandardCharsets.UTF_8);
        String reportRoot = System.getProperty("tlm.pack.gui.reportRoot");
        if (reportRoot != null) {
            Files.writeString(Path.of(reportRoot).resolve("result.txt"), value, StandardCharsets.UTF_8);
        }
    }

    private void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
