package com.github.tartaricacid.touhoulittlemaid.gui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Entry;

// PORT: upstream ModelDownloadGui, using native 1.7.10 buttons and the maid model pack loader.
final class GuiMaidPackDownloads extends GuiScreen {

    private static final int ROWS = 6;

    private final GuiMaidSkin parent;
    private CompletableFuture<List<Entry>> catalog;
    private CompletableFuture<Path> download;
    private List<Entry> entries = List.of();
    private Entry selected;
    private int page;
    private String status = "loading";

    GuiMaidPackDownloads(GuiMaidSkin parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        if (this.catalog == null && this.entries.isEmpty() && "loading".equals(this.status)) {
            loadCatalog();
        }
        this.buttonList.clear();
        int left = this.width / 2 - 137;
        int top = top();
        int start = this.page * ROWS;
        for (int index = start; index < Math.min(start + ROWS, this.entries.size()); index++) {
            Entry entry = this.entries.get(index);
            GuiButton row = new GuiButton(
                index + 10,
                left,
                top + 18 + (index - start) * 21,
                274,
                20,
                this.fontRendererObj.trimStringToWidth(entry.name(), 260));
            row.enabled = this.download == null && entry != this.selected;
            this.buttonList.add(row);
        }
        addButton(0, left, top + 175, 58, "back", this.download == null);
        addButton(1, left + 59, top + 175, 20, "<", this.page > 0 && this.download == null);
        addButton(2, left + 80, top + 175, 20, ">", start + ROWS < this.entries.size() && this.download == null);
        addButton(3, left + 102, top + 175, 82, "refresh", this.catalog == null && this.download == null);
        addButton(4, left + 185, top + 175, 89, "install", this.selected != null && this.download == null);
    }

    private void addButton(int id, int x, int y, int buttonWidth, String label, boolean enabled) {
        GuiButton button = new GuiButton(id, x, y, buttonWidth, 20, label.length() == 1 ? label : text(label));
        button.enabled = enabled;
        this.buttonList.add(button);
    }

    private void loadCatalog() {
        this.status = "loading";
        String language = this.mc.getLanguageManager()
            .getCurrentLanguage()
            .getLanguageCode();
        this.catalog = CompletableFuture.supplyAsync(() -> {
            try {
                return MaidPackDownloads.catalog(language);
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        });
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 0 -> this.mc.displayGuiScreen(this.parent);
            case 1 -> this.page--;
            case 2 -> this.page++;
            case 3 -> loadCatalog();
            case 4 -> {
                this.status = "installing";
                Entry entry = this.selected;
                Path folder = MaidModelPacks.packDirectory();
                this.download = CompletableFuture.supplyAsync(() -> {
                    try {
                        return MaidPackDownloads.install(entry, folder);
                    } catch (IOException failure) {
                        throw new CompletionException(failure);
                    }
                });
            }
            default -> this.selected = this.entries.get(button.id - 10);
        }
        if (button.id != 0) {
            initGui();
        }
    }

    @Override
    public void updateScreen() {
        if (this.catalog != null && this.catalog.isDone()) {
            try {
                this.entries = this.catalog.join();
                this.page = 0;
                this.selected = null;
                this.status = this.entries.isEmpty() ? "empty" : "";
            } catch (CompletionException failure) {
                this.status = "load_error";
                TouhouLittleMaid.LOGGER.warn("Failed to load maid model catalog", failure.getCause());
            }
            this.catalog = null;
            initGui();
        }
        if (this.download != null && this.download.isDone()) {
            try {
                this.status = MaidModelPacks.registerDownloadedPack(this.download.join()) ? "installed"
                    : "no_new_models";
            } catch (CompletionException failure) {
                this.status = "install_error";
                TouhouLittleMaid.LOGGER.warn("Failed to download maid model pack", failure.getCause());
            }
            this.download = null;
            initGui();
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE && this.download == null) {
            this.mc.displayGuiScreen(this.parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(this.fontRendererObj, text("title"), this.width / 2, top(), 0xFFFFFF);
        String detail = this.status.isEmpty() && this.selected != null ? this.selected.description()
            : this.status.isEmpty() ? "" : text(this.status);
        List<String> lines = this.fontRendererObj.listFormattedStringToWidth(detail, 274);
        for (int index = 0; index < Math.min(3, lines.size()); index++) {
            this.fontRendererObj.drawString(lines.get(index), this.width / 2 - 137, top() + 147 + index * 9, 0xD0D0D0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int top() {
        return Math.max(3, this.height / 2 - 99);
    }

    private static String text(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.skin.download." + key);
    }
}
