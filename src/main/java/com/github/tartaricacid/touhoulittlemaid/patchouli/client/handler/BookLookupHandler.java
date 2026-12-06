// MIT. PORT: Patchouli client/handler/TooltipHandler and GuiButtonInventoryBook — Forge 1.7.10 events.
package com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMemorizableGensokyo;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookProgress;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPages;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Tooltip lookup uses a real rendered tooltip and a book in the player's hotbar, as upstream does. */
public final class BookLookupHandler {

    private static final BookLookupHandler INSTANCE = new BookLookupHandler();
    private static final Map<ResourceLocation, BookContents> BOOKS = new HashMap<>();
    private static final Set<ResourceLocation> FAILED = new HashSet<>();
    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private static final long HOLD_MILLIS = 500;
    private Target hovering;
    private GuiScreen hoveredScreen;
    private ItemStack hoveredStack;
    private long holdStarted;
    private long lastTooltip;

    private BookLookupHandler() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.register(INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
    }

    public static void reload() {
        BOOKS.clear();
        FAILED.clear();
        INSTANCE.reset();
    }

    private void reset() {
        hovering = null;
        hoveredScreen = null;
        hoveredStack = null;
        holdStarted = 0;
        lastTooltip = 0;
    }

    /** Returns only held, unlocked and visible destinations; arbitrary inventory items are never books. */
    public static Target findTarget(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.getItem() == null) return null;
        for (HeldBook held : heldBooks(player, true)) {
            PatchouliAPI.RecipeMapping mapping = held.book()
                .recipeMapping(stack);
            if (mapping == null) continue;
            String target = BookContents.localId(
                mapping.entry()
                    .toString());
            for (BookContents.Entry entry : held.book()
                .entries()) {
                if (entry.id()
                    .equals(target) && BookProgress.visible(held.book(), entry)
                    && BookProgress.unlocked(held.book(), entry)) {
                    return new Target(
                        held.book()
                            .id(),
                        mapping.entry(),
                        mapping.page(),
                        held.slot());
                }
            }
        }
        return null;
    }

    public static List<HeldBook> heldBooks(EntityPlayer player, boolean hotbarOnly) {
        List<HeldBook> result = new ArrayList<>();
        if (player == null) return result;
        Set<ResourceLocation> seen = new HashSet<>();
        int limit = hotbarOnly ? 9 : player.inventory.mainInventory.length;
        for (int slot = 0; slot < limit; slot++) {
            ItemStack stack = player.inventory.mainInventory[slot];
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) continue;
            boolean tagged = stack.hasTagCompound() && (!stack.getTagCompound()
                .getString("PatchouliBook")
                .isEmpty()
                || !stack.getTagCompound()
                    .getString("patchouli:book")
                    .isEmpty());
            if (tagged || stack.getItem() instanceof ItemMemorizableGensokyo) {
                BookContents book = book(PatchouliAPI.getBookId(stack));
                if (book != null && BookProgress.allowed(book.metadata()) && seen.add(book.id())) {
                    result.add(new HeldBook(book, slot));
                }
            } else {
                for (ResourceLocation id : BookRegistry.bookIds(
                    Minecraft.getMinecraft()
                        .getResourceManager())) {
                    BookContents book = book(id);
                    if (book == null || !BookProgress.allowed(book.metadata()) || seen.contains(id)) continue;
                    String custom = BookContents.text(book.metadata(), "custom_book_item");
                    if (!custom.isEmpty() && BookPages.resolveItems(custom)
                        .stream()
                        .anyMatch(stack::isItemEqual)) {
                        result.add(new HeldBook(book, slot));
                        seen.add(id);
                    }
                }
            }
        }
        return result;
    }

    private static BookContents book(ResourceLocation id) {
        if (FAILED.contains(id)) return null;
        BookContents cached = BOOKS.get(id);
        if (cached != null) return cached;
        try {
            BookContents loaded = BookRegistry.load(
                Minecraft.getMinecraft()
                    .getResourceManager(),
                id);
            BOOKS.put(id, loaded);
            return loaded;
        } catch (IOException | RuntimeException error) {
            FAILED.add(id);
            TouhouLittleMaid.LOGGER.warn("Unable to load held guide book {}", id, error);
            return null;
        }
    }

    @SubscribeEvent
    public void tooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.currentScreen instanceof GuiContainer) || event.entityPlayer != mc.thePlayer) return;
        Target target = findTarget(mc.thePlayer, event.itemStack);
        if (target != null) event.toolTip.add(
            EnumChatFormatting.DARK_GREEN
                + StatCollector.translateToLocal("gui.touhou_little_maid.guide.quick_lookup"));
    }

    @SubscribeEvent
    public void renderedTooltip(RenderTooltipEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(event.gui instanceof GuiContainer) || event.gui != mc.currentScreen
            || mc.thePlayer == null
            || mc.thePlayer.inventory.getItemStack() != null
            || !modifierDown()) {
            reset();
            return;
        }
        Target target = findTarget(mc.thePlayer, event.itemStack);
        long now = Minecraft.getSystemTime();
        if (target == null) {
            reset();
        } else {
            if (!target.equals(hovering) || hoveredScreen != event.gui || now - lastTooltip > 200) {
                holdStarted = now;
            }
            hovering = target;
            hoveredScreen = event.gui;
            hoveredStack = event.itemStack.copy();
            lastTooltip = now;
        }
    }

    private static boolean modifierDown() {
        return GuiScreen.isCtrlKeyDown() || GuiScreen.isShiftKeyDown();
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || hovering == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = Minecraft.getSystemTime();
        if (mc.thePlayer == null || mc.currentScreen != hoveredScreen || !modifierDown() || now - lastTooltip > 200) {
            reset();
            return;
        }
        if (now - holdStarted >= HOLD_MILLIS) {
            Target target = hovering;
            // Recheck inventory and progress immediately before opening; the book may have been moved meanwhile.
            boolean owned = target.equals(findTarget(mc.thePlayer, hoveredStack));
            reset();
            if (owned) {
                mc.thePlayer.inventory.currentItem = target.slot();
                GuiBook.open(
                    target.book(),
                    target.entry()
                        .toString(),
                    target.page());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void inventoryInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiInventory gui)) return;
        List<HeldBook> books = heldBooks(Minecraft.getMinecraft().thePlayer, false);
        if (books.isEmpty()) return;
        // Keep the button inside the unused inventory header, away from NEI's outside panels and native slots.
        int left = ObfuscationReflectionHelper.getPrivateValue(GuiContainer.class, gui, "guiLeft", "field_147003_i");
        int top = ObfuscationReflectionHelper.getPrivateValue(GuiContainer.class, gui, "guiTop", "field_147009_r");
        int x = left + 151, y = top + 5;
        if (x < 0 || y < 0 || x + 20 > gui.width || y + 20 > gui.height) return;
        for (Object value : event.buttonList) {
            if (value instanceof GuiButton button && button.visible && overlaps(x, y, button)) return;
        }
        for (Object value : gui.inventorySlots.inventorySlots) {
            if (value instanceof Slot slot && x < left + slot.xDisplayPosition + 17
                && x + 20 > left + slot.xDisplayPosition - 1
                && y < top + slot.yDisplayPosition + 17
                && y + 20 > top + slot.yDisplayPosition - 1) return;
        }
        event.buttonList.add(
            new InventoryBookButton(
                x,
                y,
                books.get(0)
                    .book()
                    .id()));
    }

    private static boolean overlaps(int x, int y, GuiButton button) {
        return x < button.xPosition + button.width && x + 20 > button.xPosition
            && y < button.yPosition + button.height
            && y + 20 > button.yPosition;
    }

    @SubscribeEvent
    public void inventoryAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!(event.button instanceof InventoryBookButton button)) return;
        event.setCanceled(true);
        if (heldBooks(Minecraft.getMinecraft().thePlayer, false).stream()
            .anyMatch(
                held -> held.book()
                    .id()
                    .equals(button.book)))
            GuiBook.open(button.book, null, 0);
    }

    public record HeldBook(BookContents book, int slot) {}

    public record Target(ResourceLocation book, ResourceLocation entry, int page, int slot) {}

    private static final class InventoryBookButton extends GuiButton {

        private final ResourceLocation book;

        private InventoryBookButton(int x, int y, ResourceLocation book) {
            super(0x544C4D, x, y, 20, 20, "");
            this.book = book;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            HeldBook heldBook = heldBooks(mc.thePlayer, false).stream()
                .filter(
                    held -> held.book()
                        .id()
                        .equals(book))
                .findFirst()
                .orElse(null);
            enabled = heldBook != null;
            super.drawButton(mc, mouseX, mouseY);
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
            try {
                RenderHelper.enableGUIStandardItemLighting();
                ITEM_RENDERER.renderItemAndEffectIntoGUI(
                    mc.fontRenderer,
                    mc.getTextureManager(),
                    heldBook == null ? PatchouliAPI.getBookStack(book)
                        : mc.thePlayer.inventory.mainInventory[heldBook.slot()],
                    xPosition + 2,
                    yPosition + 2);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glPopAttrib();
            }
            if (field_146123_n) {
                drawCenteredString(
                    mc.fontRenderer,
                    StatCollector.translateToLocal("gui.touhou_little_maid.guide.inventory_book"),
                    xPosition + width / 2,
                    yPosition - 10,
                    0xFFFFFF);
            }
        }
    }
}
