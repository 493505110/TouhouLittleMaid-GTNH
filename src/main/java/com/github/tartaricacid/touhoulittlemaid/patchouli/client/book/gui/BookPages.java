package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.registry.GameRegistry;

// PORT: Patchouli client/book/page/* and Touhou Little Maid compat/patchouli/AltarRecipeComponent.java.
// The built-in book reads the live 1.7.10 recipes, registry items, and altar footprint.
final class BookPages {

    private final GuiBook gui;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Map<String, List<ItemStack>> items = new HashMap<>();
    private final Map<String, Image> images = new HashMap<>();
    private final Map<JsonObject, Integer> imageIndex = new IdentityHashMap<>();
    private final Map<String, AltarRecipe> altarRecipes = new HashMap<>();
    private final Map<AltarIngredient, List<ItemStack>> altarStacks = new IdentityHashMap<>();
    private final Map<String, ShapedOreRecipe> craftingRecipes = new HashMap<>();
    private EntityFairy fairy;

    BookPages(GuiBook gui) {
        this.gui = gui;
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            altarRecipes.put(recipe.getId(), recipe);
        }
        // Vanilla 1.7.10 has no named crafting recipe registry.
        for (String name : List.of("hakurei_gohei", "sanae_gohei", "chair", "chair_show")) {
            String id = TouhouLittleMaid.MOD_ID + ":" + name;
            List<ItemStack> output = items(id);
            if (!output.isEmpty()) {
                for (Object registered : CraftingManager.getInstance()
                    .getRecipeList()) {
                    if (registered instanceof ShapedOreRecipe recipe && recipe.getRecipeOutput() != null
                        && output.get(0)
                            .getItem()
                            == recipe.getRecipeOutput()
                                .getItem()) {
                        craftingRecipes.put(id, recipe);
                        break;
                    }
                }
            }
        }
    }

    void draw(JsonObject page, int x, int y) {
        String title = translated(page, "title");
        if (!title.isEmpty()) {
            gui.heading(title, x, y);
            y += 13;
        }
        String text = translated(page, "text");
        switch (BookContents.text(page, "type")) {
            case "text" -> gui.body(text, x, y);
            case "spotlight" -> {
                gui.slot(cycle(items(BookContents.text(page, "item"))), x + 49, y + 1);
                gui.body(text, x, y + 24);
            }
            case "image" -> {
                image(page, x, y);
                gui.body(text, x, y + 72);
            }
            case "link" -> {
                String label = translated(page, "link_text");
                int buttonY = y + 2;
                Gui.drawRect(
                    x,
                    buttonY,
                    x + GuiBook.PAGE_WIDTH,
                    buttonY + 14,
                    gui.hovered(x, buttonY, GuiBook.PAGE_WIDTH, 14) ? 0x407E553A : 0x247E553A);
                gui.heading(label, x, buttonY + 3);
                gui.click(
                    x,
                    buttonY,
                    GuiBook.PAGE_WIDTH,
                    14,
                    List.of(label),
                    () -> gui.confirmLink(BookContents.text(page, "url")));
                gui.body(text, x, y + 21);
            }
            case "entity" -> {
                entity(x, y);
                gui.body(text, x, y + 66);
            }
            case "multiblock" -> {
                altarStructure(x, y);
                gui.body(text, x, y + 95);
            }
            case "altar_recipe" -> altarRecipe(BookContents.text(page, "recipe_id"), x, y);
            case "crafting" -> {
                ShapedOreRecipe first = craftingRecipes.get(BookContents.text(page, "recipe"));
                ShapedOreRecipe second = craftingRecipes.get(BookContents.text(page, "recipe2"));
                if (first != null) {
                    crafting(first, x + 13, y);
                }
                if (second != null) {
                    crafting(second, x + 13, y + 57);
                }
                gui.body(text, x, y + (second != null ? 113 : first != null ? 58 : 0));
            }
            default -> gui.body(GuiBook.ui("missing"), x, y);
        }
    }

    private void altarRecipe(String resource, int x, int y) {
        AltarRecipe recipe = altarRecipes.get(
            new ResourceLocation(resource).getResourcePath()
                .replaceFirst("^altar/", ""));
        if (recipe == null) {
            gui.body(GuiBook.ui("missing"), x, y);
            return;
        }
        ItemStack output = recipe.getDisplayOutput();
        String title = recipe.isItemCraft() ? output.getDisplayName() : GuiBook.ui("recipe." + recipe.getId());
        gui.heading(title, x, y);
        int[] slotX = { 10, 10, 34, 64, 88, 88 };
        int[] slotY = { 64, 40, 22, 22, 40, 64 };
        List<AltarIngredient> ingredients = recipe.getIngredients();
        for (int i = 0; i < ingredients.size() && i < slotX.length; i++) {
            List<ItemStack> stacks = altarStacks.computeIfAbsent(ingredients.get(i), AltarIngredient::getDisplayStacks);
            gui.slot(cycle(stacks), x + slotX[i], y + slotY[i]);
        }
        gui.heading(recipe.getPowerCost() + " P", x, y + 56);
        gui.slot(output, x + 49, y + 90);
    }

    private void crafting(ShapedOreRecipe recipe, int x, int y) {
        Object[] input = recipe.getInput();
        int firstRow = input.length == 6 ? 1 : 0;
        for (int i = 0; i < input.length; i++) {
            Object ingredient = input[i];
            ItemStack stack = ingredient instanceof ItemStack item ? item : null;
            if (ingredient instanceof List<?>ores && !ores.isEmpty()) {
                stack = (ItemStack) ores.get((int) (System.currentTimeMillis() / 1200 % ores.size()));
            }
            if (stack != null && stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                stack = stack.copy();
                stack.setItemDamage(0);
            }
            gui.slot(stack, x + i % 3 * 18, y + (firstRow + i / 3) * 18);
        }
        gui.slot(recipe.getRecipeOutput(), x + 68, y + 18);
    }

    private void altarStructure(int x, int y) {
        MultiBlockAltar altar = new MultiBlockAltar();
        MultiBlockStructure structure = altar.getStructure(ForgeDirection.NORTH);
        int[] core = altar.getCenterOffset(ForgeDirection.NORTH);
        for (int layer = 0; layer < structure.getSizeY(); layer++) {
            int layerX = x + 4 + layer % 3 * 38;
            int layerY = y + layer / 3 * 41;
            for (int dz = 0; dz < structure.getSizeZ(); dz++) {
                for (int dx = 0; dx < structure.getSizeX(); dx++) {
                    int color = switch (structure.get(dx, layer, dz)) {
                        case MultiBlockStructure.TORII -> 0xFFAF3435;
                        case MultiBlockStructure.PILLAR -> 0xFF765337;
                        default -> 0x287E553A;
                    };
                    int cellX = layerX + dx * 4;
                    int cellY = layerY + dz * 4;
                    Gui.drawRect(cellX, cellY, cellX + 3, cellY + 3, color);
                    if (dx == -core[0] && layer == -core[1] && dz == -core[2]) {
                        Gui.drawRect(cellX, cellY, cellX + 3, cellY + 3, 0xFFF5C268);
                    }
                }
            }
            mc.fontRenderer.drawString(Integer.toString(layer + 1), layerX + 14, layerY + 32, GuiBook.TEXT_COLOR);
        }
        gui.heading(GuiBook.ui("altar_key"), x, y + 83);
    }

    private void entity(int x, int y) {
        if (mc.theWorld != null) {
            if (fairy == null || fairy.worldObj != mc.theWorld) {
                fairy = new EntityFairy(mc.theWorld);
            }
            GuiInventory.func_147046_a(x + 58, y + 60, 32, -12F, 4F, fairy);
        }
    }

    private void image(JsonObject page, int x, int y) {
        List<String> resources = BookContents.strings(page, "images");
        if (resources.isEmpty()) {
            return;
        }
        int selected = imageIndex.getOrDefault(page, 0);
        Image image = images.computeIfAbsent(resources.get(selected), this::loadImage);
        if (image.width() != 0) {
            float scale = Math.min((float) GuiBook.PAGE_WIDTH / image.width(), 62F / image.height());
            int w = Math.max(1, Math.round(image.width() * scale));
            int h = Math.max(1, Math.round(image.height() * scale));
            mc.getTextureManager()
                .bindTexture(image.location());
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            Gui.func_152125_a(
                x + (GuiBook.PAGE_WIDTH - w) / 2,
                y,
                0,
                0,
                image.width(),
                image.height(),
                w,
                h,
                image.width(),
                image.height());
            GL11.glDisable(GL11.GL_BLEND);
        }
        if (resources.size() > 1) {
            int buttonY = y + 59;
            Gui.drawRect(x + 82, buttonY, x + 116, buttonY + 12, 0x407E553A);
            mc.fontRenderer
                .drawString((selected + 1) + "/" + resources.size() + " >", x + 86, buttonY + 2, GuiBook.TEXT_COLOR);
            gui.click(
                x + 82,
                buttonY,
                34,
                12,
                List.of(GuiBook.ui("next")),
                () -> imageIndex.put(page, (selected + 1) % resources.size()));
        }
    }

    private Image loadImage(String id) {
        ResourceLocation texture = new ResourceLocation(id);
        try (var stream = mc.getResourceManager()
            .getResource(texture)
            .getInputStream()) {
            BufferedImage image = ImageIO.read(stream);
            if (image != null) {
                return new Image(texture, image.getWidth(), image.getHeight());
            }
        } catch (IOException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to load guide book image {}", id, e);
        }
        return new Image(texture, 0, 0);
    }

    List<ItemStack> items(String specification) {
        return items.computeIfAbsent(specification, BookPages::resolveItems);
    }

    private static List<ItemStack> resolveItems(String specification) {
        List<ItemStack> result = new ArrayList<>();
        for (String part : specification.split(",")) {
            String id = part.split("\\{", 2)[0];
            ItemStack replacement = switch (id) {
                case "minecraft:red_wool" -> new ItemStack(Blocks.wool, 1, 14);
                case "minecraft:red_banner" -> new ItemStack(Blocks.wool, 1, 14);
                case "minecraft:totem_of_undying" -> new ItemStack(Items.book);
                default -> null;
            };
            if (replacement != null) {
                result.add(replacement);
                continue;
            }
            ResourceLocation key = new ResourceLocation(id);
            var item = GameRegistry.findItem(key.getResourceDomain(), key.getResourcePath());
            if (item != null) {
                result.add(new ItemStack(item));
            }
        }
        return result;
    }

    private static ItemStack cycle(List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return null;
        }
        ItemStack item = stacks.get((int) (System.currentTimeMillis() / 1200 % stacks.size()));
        if (item.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            item = item.copy();
            item.setItemDamage(0);
        }
        return item;
    }

    private static String translated(JsonObject page, String key) {
        return GuiBook.translate(BookContents.text(page, key));
    }

    private record Image(ResourceLocation location, int width, int height) {}
}
