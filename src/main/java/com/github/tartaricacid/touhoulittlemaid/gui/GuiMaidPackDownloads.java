package com.github.tartaricacid.touhoulittlemaid.gui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Installation;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.PackType;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Status;

// PORT: upstream client/gui/entity/ModelDownloadGui — native 1.7.10 controls and restart-based pack loading.
final class GuiMaidPackDownloads extends GuiScreen {

    private static final int ROWS = 6;
    private static final int DELETE = 5;
    private static final int WEBSITE = 6;
    private static final int FOLDER = 7;

    private final GuiMaidSkin parent;
    private CompletableFuture<CatalogSnapshot> catalog;
    private CompletableFuture<OperationResult> download;
    private List<Entry> entries = List.of();
    private Map<Entry, Installation> installations = Map.of();
    private List<Entry> visibleEntries = List.of();
    private Entry selected;
    private int page;
    private Category category = Category.ALL;
    private GuiTextField searchField;
    private int searchLeft;
    private int searchTop;
    private String search = "";
    private String status = "loading";

    GuiMaidPackDownloads(GuiMaidSkin parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if (this.catalog == null && this.entries.isEmpty() && "loading".equals(this.status)) {
            loadCatalog();
        }
        this.buttonList.clear();
        int left = this.width / 2 - 137;
        int top = top();
        this.visibleEntries = filteredEntries();
        if (this.selected != null && !this.visibleEntries.contains(this.selected)) {
            this.selected = null;
        }
        int pages = Math.max(1, (this.visibleEntries.size() + ROWS - 1) / ROWS);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        int start = this.page * ROWS;
        for (int index = start; index < Math.min(start + ROWS, this.visibleEntries.size()); index++) {
            Entry entry = this.visibleEntries.get(index);
            String suffix = rowSuffix(entry);
            String name = this.fontRendererObj
                .trimStringToWidth(entry.name(), 260 - this.fontRendererObj.getStringWidth(suffix));
            GuiButton row = new GuiButton(index + 10, left, top + 56 + (index - start) * 19, 274, 18, name + suffix);
            row.enabled = !busy() && entry != this.selected;
            this.buttonList.add(row);
        }
        if (this.searchField == null || this.searchLeft != left + 42 || this.searchTop != top + 35) {
            boolean focused = this.searchField != null && this.searchField.isFocused();
            int cursor = this.searchField == null ? this.search.length() : this.searchField.getCursorPosition();
            int selection = this.searchField == null ? cursor : this.searchField.getSelectionEnd();
            this.searchLeft = left + 42;
            this.searchTop = top + 35;
            this.searchField = new GuiTextField(this.fontRendererObj, this.searchLeft, this.searchTop, 232, 18);
            this.searchField.setMaxStringLength(48);
            this.searchField.setText(this.search);
            this.searchField.setCursorPosition(cursor);
            this.searchField.setSelectionPos(selection);
            this.searchField.setFocused(focused);
        }
        for (Category value : Category.values()) {
            GuiButton button = new GuiButton(
                -value.ordinal() - 1,
                left + value.ordinal() * 55,
                top + 14,
                54,
                18,
                text(value.label));
            button.enabled = value != this.category;
            this.buttonList.add(button);
        }
        addButton(0, left, top + 194, 48, "back", !busy());
        addButton(1, left + 49, top + 194, 20, "<", this.page > 0 && !busy());
        addButton(2, left + 70, top + 194, 20, ">", start + ROWS < this.visibleEntries.size() && !busy());
        addButton(3, left + 91, top + 194, 66, "refresh", !busy());
        Status selectedStatus = localStatus(this.selected);
        addButton(
            4,
            left + 158,
            top + 194,
            69,
            actionText(selectedStatus),
            !busy() && (selectedStatus == Status.ABSENT || selectedStatus == Status.OUTDATED));
        addButton(
            DELETE,
            left + 228,
            top + 194,
            46,
            "delete",
            !busy() && (selectedStatus == Status.CURRENT || selectedStatus == Status.OUTDATED));
        addButton(WEBSITE, left + 131, top + 216, 66, "website", this.selected != null && !busy());
        addButton(FOLDER, left + 199, top + 216, 75, "folder", true);
    }

    private void addButton(int id, int x, int y, int buttonWidth, String label, boolean enabled) {
        GuiButton button = new GuiButton(id, x, y, buttonWidth, 20, label.length() == 1 ? label : text(label));
        button.enabled = enabled;
        this.buttonList.add(button);
    }

    private boolean busy() {
        return this.catalog != null || this.download != null;
    }

    private void loadCatalog() {
        this.status = "loading";
        String language = this.mc.getLanguageManager()
            .getCurrentLanguage()
            .getLanguageCode();
        Path folder = MaidModelPacks.packDirectory();
        this.catalog = CompletableFuture.supplyAsync(() -> {
            try {
                List<Entry> downloaded = MaidPackDownloads.catalog(language);
                return new CatalogSnapshot(downloaded, MaidPackDownloads.inspect(downloaded, folder));
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        });
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id < 0) {
            int index = -button.id - 1;
            if (index < Category.values().length) {
                this.category = Category.values()[index];
                this.page = 0;
            }
        } else {
            switch (button.id) {
                case 0 -> this.mc.displayGuiScreen(this.parent);
                case 1 -> this.page--;
                case 2 -> this.page++;
                case 3 -> loadCatalog();
                case 4 -> changePack(false);
                case DELETE -> changePack(true);
                case WEBSITE -> openWebsite(this.selected);
                case FOLDER -> openFolder();
                default -> {
                    int index = button.id - 10;
                    if (index >= 0 && index < this.visibleEntries.size()) {
                        this.selected = this.visibleEntries.get(index);
                        this.status = "";
                    }
                }
            }
        }
        if (button.id != 0 && button.id != WEBSITE && button.id != FOLDER) {
            initGui();
        }
    }

    private void changePack(boolean delete) {
        Entry entry = this.selected;
        Status before = localStatus(entry);
        if (busy() || entry == null
            || before == null
            || before == Status.CONFLICT
            || (delete ? before == Status.ABSENT : before == Status.CURRENT)) {
            return;
        }
        this.status = delete ? "deleting" : "installing";
        Path folder = MaidModelPacks.packDirectory();
        List<Entry> currentEntries = this.entries;
        this.download = CompletableFuture.supplyAsync(() -> {
            String result = delete ? "deleted" : "installed";
            Exception failure = null;
            try {
                if (delete) {
                    MaidPackDownloads.delete(entry, folder);
                } else if (before == Status.OUTDATED) {
                    MaidPackDownloads.update(entry, folder);
                } else {
                    MaidPackDownloads.install(entry, folder);
                }
            } catch (IOException problem) {
                result = delete ? "delete_error" : "install_error";
                failure = problem;
            }
            Map<Entry, Installation> inspected = Map.of();
            try {
                inspected = MaidPackDownloads.inspect(currentEntries, folder);
            } catch (IOException problem) {
                result = "inspect_error";
                if (failure == null) {
                    failure = problem;
                } else {
                    failure.addSuppressed(problem);
                }
            }
            return new OperationResult(inspected, result, failure);
        });
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (this.searchField != null && this.searchField.textboxKeyTyped(character, key)) {
            String value = this.searchField.getText();
            if (!value.equals(this.search)) {
                this.search = value;
                this.page = 0;
                initGui();
            }
            return;
        }
        if (key == Keyboard.KEY_ESCAPE && !busy()) {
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
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        if (this.searchField != null) {
            this.searchField.updateCursorCounter();
        }
        super.updateScreen();
        if (this.catalog != null && this.catalog.isDone()) {
            try {
                CatalogSnapshot snapshot = this.catalog.join();
                this.entries = snapshot.entries();
                this.installations = snapshot.installations();
                this.page = 0;
                this.selected = null;
                this.status = this.entries.isEmpty() ? "empty" : "";
            } catch (CompletionException failure) {
                this.status = "load_error";
                TouhouLittleMaid.LOGGER.warn("Failed to load resource pack catalog", failure.getCause());
            }
            this.catalog = null;
            initGui();
        }
        if (this.download != null && this.download.isDone()) {
            try {
                OperationResult result = this.download.join();
                this.installations = result.installations();
                this.status = result.status();
                if (result.failure() != null) {
                    TouhouLittleMaid.LOGGER.warn("Failed to manage resource pack", result.failure());
                }
            } catch (CompletionException failure) {
                this.installations = Map.of();
                this.status = "inspect_error";
                TouhouLittleMaid.LOGGER.warn("Failed to manage resource pack", failure.getCause());
            }
            this.download = null;
            initGui();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int left = this.width / 2 - 137;
        drawCenteredString(this.fontRendererObj, text("title"), this.width / 2, top(), 0xFFFFFF);
        this.fontRendererObj.drawString(text("search"), left, top() + 40, 0xD0D0D0);
        if (this.searchField != null) {
            this.searchField.drawTextBox();
        }
        String detail;
        if (!this.status.isEmpty()) {
            detail = text(this.status);
        } else if (localStatus(this.selected) == Status.CONFLICT) {
            detail = text("conflict");
        } else if (this.selected != null) {
            detail = this.selected.description();
        } else {
            detail = this.visibleEntries.isEmpty() ? text("no_results") : "";
        }
        List<String> lines = this.fontRendererObj.listFormattedStringToWidth(detail, 274);
        for (int index = 0; index < Math.min(2, lines.size()); index++) {
            this.fontRendererObj.drawString(lines.get(index), left, top() + 172 + index * 9, 0xD0D0D0);
        }
        int pages = Math.max(1, (this.visibleEntries.size() + ROWS - 1) / ROWS);
        this.fontRendererObj.drawString((this.page + 1) + " / " + pages, left, top() + 222, 0xD0D0D0);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private int top() {
        return Math.max(2, this.height / 2 - 119);
    }

    private List<Entry> filteredEntries() {
        String needle = this.search.trim()
            .toLowerCase(Locale.ROOT);
        return this.entries.stream()
            .filter(entry -> switch (this.category) {
            case ALL -> true;
            case MAID -> entry.types()
                .contains(PackType.MAID);
            case CHAIR -> entry.types()
                .contains(PackType.CHAIR);
            case SOUND -> entry.types()
                .contains(PackType.SOUND);
            case UPDATE -> localStatus(entry) == Status.OUTDATED;
            })
            .filter(
                entry -> needle.isEmpty() || contains(entry.name(), needle)
                    || contains(entry.description(), needle)
                    || contains(entry.filename(), needle)
                    || contains(entry.keyword(), needle))
            .toList();
    }

    private static boolean contains(String value, String needle) {
        return value.toLowerCase(Locale.ROOT)
            .contains(needle);
    }

    private Status localStatus(Entry entry) {
        if (entry == null) {
            return null;
        }
        Installation installation = this.installations.get(entry);
        return installation == null ? null : installation.status();
    }

    private String rowSuffix(Entry entry) {
        Status installed = localStatus(entry);
        if (installed == null || installed == Status.ABSENT) {
            return "";
        }
        return " [" + text(actionText(installed)) + "]";
    }

    private static String actionText(Status installed) {
        if (installed == Status.CURRENT) {
            return "installed_label";
        }
        if (installed == Status.OUTDATED) {
            return "update";
        }
        return installed == Status.CONFLICT ? "conflict_label" : "install";
    }

    private void openWebsite(Entry entry) {
        if (entry == null) {
            return;
        }
        try {
            java.awt.Desktop.getDesktop()
                .browse(MaidPackDownloads.websiteUri(entry));
        } catch (Exception failure) {
            TouhouLittleMaid.LOGGER.warn("Failed to open resource pack website", failure);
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
            TouhouLittleMaid.LOGGER.warn("Failed to open resource pack folder", failure);
        }
    }

    private static String text(String key) {
        return StatCollector.translateToLocal("gui.touhou_little_maid.skin.download." + key);
    }

    private enum Category {

        ALL("all"),
        MAID("maid"),
        CHAIR("chair"),
        SOUND("sound"),
        UPDATE("updates");

        private final String label;

        Category(String label) {
            this.label = label;
        }
    }

    private record CatalogSnapshot(List<Entry> entries, Map<Entry, Installation> installations) {}

    private record OperationResult(Map<Entry, Installation> installations, String status, Exception failure) {}
}
