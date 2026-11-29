package com.github.tartaricacid.touhoulittlemaid.gui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Entry;

// PORT: upstream ModelDownloadGui, using native 1.7.10 buttons and the maid model pack loader.
final class GuiMaidPackDownloads extends GuiScreen {

    private static final int ROWS = 6;
    private static final int ALL = -1;
    private static final int MAID = -2;
    private static final int DELETE = 5;
    private static final int WEBSITE = 6;
    private static final int FOLDER = 7;

    private final GuiMaidSkin parent;
    private CompletableFuture<List<Entry>> catalog;
    private CompletableFuture<Path> download;
    private List<Entry> entries = List.of();
    private List<Entry> visibleEntries = List.of();
    private Entry selected;
    private int page;
    private Category category = Category.ALL;
    private GuiTextField searchField;
    private String search = "";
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
        this.visibleEntries = filteredEntries();
        int pages = Math.max(1, (this.visibleEntries.size() + ROWS - 1) / ROWS);
        this.page = Math.min(this.page, pages - 1);
        int start = this.page * ROWS;
        for (int index = start; index < Math.min(start + ROWS, this.visibleEntries.size()); index++) {
            Entry entry = this.visibleEntries.get(index);
            GuiButton row = new GuiButton(
                index + 10,
                left,
                top + 40 + (index - start) * 21,
                274,
                20,
                this.fontRendererObj.trimStringToWidth(entry.name(), 260));
            row.enabled = this.download == null && entry != this.selected;
            this.buttonList.add(row);
        }
        boolean searchFocused = this.searchField != null && this.searchField.isFocused();
        this.searchField = new GuiTextField(this.fontRendererObj, left + 140, top + 18, 85, 18);
        this.searchField.setMaxStringLength(48);
        this.searchField.setText(this.search);
        this.searchField.setFocused(searchFocused);
        this.buttonList.add(new GuiButton(ALL, left, top + 18, 68, 18, text("all")));
        this.buttonList.add(new GuiButton(MAID, left + 70, top + 18, 68, 18, text("maid")));
        this.buttonList.get(this.buttonList.size() - (this.category == Category.ALL ? 2 : 1)).enabled = false;
        addButton(0, left, top + 190, 48, "back", this.download == null);
        addButton(1, left + 49, top + 190, 20, "<", this.page > 0 && this.download == null);
        addButton(2, left + 70, top + 190, 20, ">", start + ROWS < this.visibleEntries.size() && this.download == null);
        addButton(3, left + 91, top + 190, 66, "refresh", this.catalog == null && this.download == null);
        addButton(
            4,
            left + 158,
            top + 190,
            69,
            this.selected == null ? "install" : actionText(this.selected),
            this.selected != null && this.download == null && !installed(this.selected));
        addButton(
            DELETE,
            left + 228,
            top + 190,
            46,
            "delete",
            this.selected != null && archiveExists(this.selected) && this.download == null);
        addButton(WEBSITE, left + 228, top + 18, 46, "website", this.selected != null && this.download == null);
        addButton(FOLDER, left + 228, top + 211, 46, "folder", true);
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
                boolean replace = archiveExists(entry);
                this.download = CompletableFuture.supplyAsync(() -> {
                    try {
                        return replace ? MaidPackDownloads.update(entry, folder)
                            : MaidPackDownloads.install(entry, folder);
                    } catch (IOException failure) {
                        throw new CompletionException(failure);
                    }
                });
            }
            case DELETE -> {
                try {
                    MaidPackDownloads.delete(this.selected, MaidModelPacks.packDirectory());
                    this.status = "deleted";
                    this.selected = null;
                } catch (IOException failure) {
                    this.status = "delete_error";
                    TouhouLittleMaid.LOGGER.warn("Failed to delete maid model pack", failure);
                }
            }
            case WEBSITE -> openWebsite(this.selected);
            case FOLDER -> openFolder();
            case ALL, MAID -> {
                this.category = button.id == ALL ? Category.ALL : Category.MAID;
                this.page = 0;
            }
            default -> {
                int index = button.id - 10;
                if (index >= 0 && index < this.visibleEntries.size()) {
                    this.selected = this.visibleEntries.get(index);
                }
            }
        }
        if (button.id != 0 && button.id != WEBSITE && button.id != FOLDER) {
            initGui();
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (this.searchField != null && this.searchField.textboxKeyTyped(character, key)) {
            this.search = this.searchField.getText();
            this.page = 0;
            initGui();
            return;
        }
        if (key == Keyboard.KEY_ESCAPE && this.download == null) {
            this.mc.displayGuiScreen(this.parent);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (this.searchField != null) {
            this.searchField.mouseClicked(mouseX, mouseY, button);
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void updateScreen() {
        if (this.searchField != null) {
            this.searchField.updateCursorCounter();
        }
        super.updateScreen();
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
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(this.fontRendererObj, text("title"), this.width / 2, top(), 0xFFFFFF);
        if (this.searchField != null) {
            this.searchField.drawTextBox();
        }
        String detail = this.status.isEmpty() && this.selected != null ? this.selected.description()
            : this.status.isEmpty() ? "" : text(this.status);
        List<String> lines = this.fontRendererObj.listFormattedStringToWidth(detail, 220);
        for (int index = 0; index < Math.min(3, lines.size()); index++) {
            this.fontRendererObj.drawString(lines.get(index), this.width / 2 - 137, top() + 166 + index * 9, 0xD0D0D0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int top() {
        return Math.max(3, this.height / 2 - 115);
    }

    private List<Entry> filteredEntries() {
        String needle = this.search.trim()
            .toLowerCase(Locale.ROOT);
        return this.entries.stream()
            .filter(entry -> this.category == Category.ALL || this.category == Category.MAID)
            .filter(
                entry -> needle.isEmpty() || entry.name()
                    .toLowerCase(Locale.ROOT)
                    .contains(needle)
                    || entry.description()
                        .toLowerCase(Locale.ROOT)
                        .contains(needle)
                    || entry.filename()
                        .toLowerCase(Locale.ROOT)
                        .contains(needle))
            .toList();
    }

    private boolean installed(Entry entry) {
        return MaidPackDownloads.isInstalled(entry, MaidModelPacks.packDirectory());
    }

    private boolean archiveExists(Entry entry) {
        return java.nio.file.Files.isRegularFile(
            MaidModelPacks.packDirectory()
                .resolve(entry.filename()));
    }

    private String actionText(Entry entry) {
        if (installed(entry)) {
            return "installed_label";
        }
        return archiveExists(entry) ? "update" : "install";
    }

    private void openWebsite(Entry entry) {
        if (entry == null) {
            return;
        }
        try {
            java.awt.Desktop.getDesktop()
                .browse(MaidPackDownloads.websiteUri(entry));
        } catch (Exception failure) {
            TouhouLittleMaid.LOGGER.warn("Failed to open maid model pack website", failure);
        }
    }

    private void openFolder() {
        try {
            java.nio.file.Files.createDirectories(MaidModelPacks.packDirectory());
            java.awt.Desktop.getDesktop()
                .open(
                    MaidModelPacks.packDirectory()
                        .toFile());
        } catch (Exception failure) {
            TouhouLittleMaid.LOGGER.warn("Failed to open maid model pack folder", failure);
        }
    }

    private static String text(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.skin.download." + key);
    }

    private enum Category {
        ALL,
        MAID
    }
}
