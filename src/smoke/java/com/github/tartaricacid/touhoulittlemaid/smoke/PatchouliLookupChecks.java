// MIT. Native client acceptance for held-book lookup, tooltip hints and inventory actions.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookLookupHandler;

import cpw.mods.fml.common.ObfuscationReflectionHelper;

public final class PatchouliLookupChecks {

    private static final ResourceLocation BOOK = new ResourceLocation("lookup_smoke", "manual");
    private int checks;

    private PatchouliLookupChecks() {}

    public static int run(Minecraft mc) throws Exception {
        PatchouliLookupChecks smoke = new PatchouliLookupChecks();
        smoke.verify(mc);
        System.out.println("PATCHOULI_LOOKUP_PASS checks=" + smoke.checks);
        return smoke.checks;
    }

    private void verify(Minecraft mc) throws Exception {
        Path root = mc.mcDataDir.toPath()
            .resolve("patchouli_books/lookup_smoke/manual");
        write(root, "book.json", "{\"name\":\"Lookup smoke\",\"landing_text\":\"Inventory guide\"}");
        write(root, "en_us/categories/main.json", "{\"name\":\"Main\"}");
        write(root, "en_us/categories/hidden.json", "{\"name\":\"Hidden\",\"flag\":\"lookup_smoke:hidden\"}");
        write(
            root,
            "en_us/entries/open.json",
            """
                {"name":"Open","category":"lookup_smoke:main","pages":[{"type":"text","text":"First"},{"type":"empty"},{"type":"text","text":"Mapped page"}]}
                """);
        write(
            root,
            "en_us/entries/locked.json",
            """
                {"name":"Locked","category":"lookup_smoke:main","flag":"lookup_smoke:unlocked","pages":[{"type":"text","text":"Locked"}]}
                """);
        write(root, "en_us/entries/hidden.json", """
            {"name":"Hidden parent","category":"lookup_smoke:hidden","pages":[{"type":"text","text":"Hidden"}]}
            """);
        PatchouliAPI
            .registerRecipeMapping(BOOK, new ItemStack(Items.apple), new ResourceLocation("lookup_smoke", "open"), 2);
        PatchouliAPI.registerRecipeMapping(
            BOOK,
            new ItemStack(Items.carrot),
            new ResourceLocation("lookup_smoke", "locked"),
            0);
        PatchouliAPI.registerRecipeMapping(
            BOOK,
            new ItemStack(Items.diamond),
            new ResourceLocation("lookup_smoke", "hidden"),
            0);
        PatchouliAPI.setConfigFlag("lookup_smoke:unlocked", false);
        PatchouliAPI.setConfigFlag("lookup_smoke:hidden", false);
        BookRegistry.reload();
        BookLookupHandler.reload();
        ItemStack[] saved = mc.thePlayer.inventory.mainInventory.clone();
        int selected = mc.thePlayer.inventory.currentItem;
        GuiScreen previous = mc.currentScreen;
        WorldSettings.GameType mode = ObfuscationReflectionHelper
            .getPrivateValue(PlayerControllerMP.class, mc.playerController, "currentGameType", "field_78779_k");
        boolean flying = mc.thePlayer.capabilities.isFlying;
        try {
            java.util.Arrays.fill(mc.thePlayer.inventory.mainInventory, null);
            require(
                BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.apple)) == null,
                "item mappings require an actually carried book");
            mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.book);
            require(
                BookLookupHandler.heldBooks(mc.thePlayer, false)
                    .isEmpty(),
                "ordinary items are not silently treated as the default guide");
            mc.thePlayer.inventory.mainInventory[0] = null;
            mc.thePlayer.inventory.mainInventory[9] = PatchouliAPI.getBookStack(BOOK);
            require(
                BookLookupHandler.heldBooks(mc.thePlayer, false)
                    .size() == 1,
                "inventory shortcut finds a book outside the hotbar");
            require(
                BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.apple)) == null,
                "quick lookup follows upstream hotbar ownership requirement");
            mc.thePlayer.inventory.mainInventory[0] = mc.thePlayer.inventory.mainInventory[9];
            mc.thePlayer.inventory.mainInventory[9] = null;
            BookLookupHandler.Target target = BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.apple));
            require(
                target != null && target.book()
                    .equals(BOOK) && target.page() == 2 && target.slot() == 0,
                "held book resolves the exact entry page and hotbar slot");
            require(
                BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.carrot)) == null,
                "locked target cannot be opened from tooltip lookup");
            require(
                BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.diamond)) == null,
                "hidden parent conditions apply to tooltip lookup");
            PatchouliAPI.setConfigFlag("lookup_smoke:unlocked", true);
            require(
                BookLookupHandler.findTarget(mc.thePlayer, new ItemStack(Items.carrot)) != null,
                "lookup observes synchronized progress changes without reloading cached books");
            mc.playerController.setGameType(WorldSettings.GameType.SURVIVAL);
            GuiInventory inventory = new GuiInventory(mc.thePlayer);
            mc.displayGuiScreen(inventory);
            List<GuiButton> nativeButtons = ObfuscationReflectionHelper
                .getPrivateValue(GuiScreen.class, inventory, "buttonList", "field_146292_n");
            GuiButton button = nativeButtons.stream()
                .filter(value -> value.id == 0x544C4D)
                .findFirst()
                .orElse(null);
            require(button != null, "native inventory init event adds a held-book button");
            int left = ObfuscationReflectionHelper
                .getPrivateValue(GuiContainer.class, inventory, "guiLeft", "field_147003_i");
            int top = ObfuscationReflectionHelper
                .getPrivateValue(GuiContainer.class, inventory, "guiTop", "field_147009_r");
            require(
                button.xPosition == left + 151 && button.yPosition == top + 5,
                "button occupies the empty native header instead of slots or outside NEI panels");
            List<String> tooltip = new ItemStack(Items.apple).getTooltip(mc.thePlayer, false);
            require(
                tooltip.stream()
                    .anyMatch(line -> line.contains("Ctrl")),
                "native item tooltip event advertises held-book quick lookup");
            List<GuiButton> occupied = new ArrayList<>();
            GuiButton existingButton = new GuiButton(20, left + 151, top + 5, 20, 20, "Other mod");
            occupied.add(existingButton);
            GuiScreenEvent.InitGuiEvent.Post occupiedInit = new GuiScreenEvent.InitGuiEvent.Post(inventory, occupied);
            MinecraftForge.EVENT_BUS.post(occupiedInit);
            // Baubles Expanded also receives this real event and appends its own button. Assert our
            // collision contract directly, rather than requiring every other mod's listener to do nothing.
            require(
                occupiedInit.buttonList.contains(existingButton) && existingButton.visible
                    && existingButton.enabled
                    && existingButton.xPosition == left + 151
                    && existingButton.yPosition == top + 5,
                "existing mod button is retained at its original visible and enabled position");
            require(
                occupiedInit.buttonList.stream()
                    .noneMatch(value -> value instanceof GuiButton candidate && candidate.id == 0x544C4D),
                "conflicting native init event never adds an overlapping guide button");
            GuiScreenEvent.ActionPerformedEvent.Pre action = new GuiScreenEvent.ActionPerformedEvent.Pre(
                inventory,
                button,
                nativeButtons);
            MinecraftForge.EVENT_BUS.post(action);
            require(
                action.isCanceled() && BOOK.equals(GuiBook.getOpenBook()),
                "native inventory action opens the actual held book and consumes its private button");
            mc.displayGuiScreen(inventory);
            mc.thePlayer.inventory.mainInventory[0] = null;
            action = new GuiScreenEvent.ActionPerformedEvent.Pre(inventory, button, nativeButtons);
            MinecraftForge.EVENT_BUS.post(action);
            require(mc.currentScreen == inventory, "stale button cannot open a book removed from inventory");
        } finally {
            System.arraycopy(saved, 0, mc.thePlayer.inventory.mainInventory, 0, saved.length);
            mc.thePlayer.inventory.currentItem = selected;
            mc.playerController.setGameType(mode);
            mc.thePlayer.capabilities.isFlying = flying;
            mc.displayGuiScreen(previous);
            BookLookupHandler.reload();
        }
    }

    private static void write(Path root, String path, String text) throws Exception {
        Path target = root.resolve(path);
        Files.createDirectories(target.getParent());
        Files.writeString(target, text, StandardCharsets.UTF_8);
    }

    private void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
