package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookData;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookProgress;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.template.TemplateEngine;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import cpw.mods.fml.common.registry.GameRegistry;

// PORT: Patchouli client/book/page/* and Touhou Little Maid compat/patchouli/AltarRecipeComponent.java.
// The built-in book reads the live 1.7.10 recipes, registry items, and altar footprint.
public final class BookPages {

    private final GuiBook gui;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Map<String, List<ItemStack>> items = new HashMap<>();
    private final Map<String, Image> images = new HashMap<>();
    private final Map<JsonObject, Integer> imageIndex = new IdentityHashMap<>();
    private final Map<String, AltarRecipe> altarRecipes = new HashMap<>();
    private final Map<AltarIngredient, List<ItemStack>> altarStacks = new IdentityHashMap<>();
    private final Map<String, Entity> entities = new HashMap<>();
    private final Map<JsonObject, Integer> rotations = new IdentityHashMap<>();
    private final Map<JsonObject, Integer> layers = new IdentityHashMap<>();
    private final Map<String, JsonObject> templateSources = new HashMap<>();
    private final Map<JsonObject, TemplateEngine.Session> templateSessions = new IdentityHashMap<>();
    private final Map<String, BookPageRegistry.Renderer> customComponents = new HashMap<>();
    private final Set<String> errors = new HashSet<>();

    BookPages(GuiBook gui) {
        this.gui = gui;
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            altarRecipes.put(recipe.getId(), recipe);
        }
    }

    void draw(JsonObject page, int x, int y) {
        try {
            drawPage(page, x, y);
        } catch (RuntimeException failure) {
            report("page " + page, failure);
            gui.body(GuiBook.ui("missing") + " " + text(page.get("type")), x, y);
        }
    }

    private void drawPage(JsonObject page, int x, int y) {
        String declaredType = BookContents.text(page, "type");
        BookPageRegistry.Renderer extension = BookPageRegistry.page(declaredType);
        if (extension != null) {
            extension.render(gui, page, x, y);
            return;
        }
        String type = builtinType(declaredType);
        String title = translated(page, "title");
        boolean hasNativeTitle = switch (type) {
            case "text", "spotlight", "image", "link", "entity", "multiblock", "crafting", "smelting", "blasting", "smoking", "campfire", "campfire_cooking", "stonecutting", "smithing", "relations" -> true;
            default -> false;
        };
        if (!title.isEmpty() && hasNativeTitle) {
            gui.heading(title, x, y);
            y += 13;
        }
        String text = translated(page, "text");
        switch (type) {
            case "empty" -> filler(x, y);
            case "text" -> gui.body(text, x, y);
            case "spotlight" -> {
                ItemStack stack = cycle(items(page.get("item")));
                if (title.isEmpty() && stack != null) {
                    gui.heading(stack.getDisplayName(), x, y);
                    y += 13;
                }
                gui.slot(stack, x + 49, y + 1);
                gui.body(text, x, y + 24);
            }
            case "image" -> {
                image(page, x, y);
                gui.body(text, x, y + 84);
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
                    () -> open(BookContents.text(page, "url")));
                gui.body(text, x, y + 21);
            }
            case "entity" -> {
                String name = translated(page, "name");
                if (!name.isEmpty() && title.isEmpty()) {
                    gui.heading(name, x, y);
                    y += 12;
                }
                renderEntity(page, x + 58, y + 39, 64 * decimal(page, "scale", 1), decimal(page, "offset", 0));
                gui.body(text, x, y + 82);
            }
            case "multiblock" -> {
                multiblock(page, x, y);
                gui.body(text, x, y + 100);
            }
            case "altar_recipe" -> altarRecipe(BookContents.text(page, "recipe_id"), title, x, y);
            case "crafting", "smelting", "blasting", "smoking", "campfire", "campfire_cooking", "stonecutting", "smithing" -> recipes(
                page,
                type,
                text,
                x,
                y);
            case "relations" -> relations(page, text, x, y);
            case "quest" -> quest(page, text, x, y);
            default -> template(declaredType, page, x, y);
        }
    }

    private static String builtinType(String type) {
        return type.startsWith("patchouli:") ? type.substring("patchouli:".length()) : type;
    }

    private void recipes(JsonObject page, String type, String text, int x, int y) {
        BookRecipeRegistry.Recipe first = BookRecipeRegistry.find(BookContents.text(page, "recipe"), type);
        BookRecipeRegistry.Recipe second = BookRecipeRegistry.find(BookContents.text(page, "recipe2"), type);
        if (first != null) recipe(first, type, x + 8, y);
        if (second != null) recipe(second, type, x + 8, y + 57);
        if (first == null && second == null) gui.body(GuiBook.ui("missing_recipe"), x, y);
        gui.body(text, x, y + (second != null ? 113 : first != null ? 58 : 25));
    }

    private void recipe(BookRecipeRegistry.Recipe recipe, String type, int x, int y) {
        if (!type.equals("crafting") && recipe.inputs()
            .size() == 1) {
            drawTexture(pageTexture("crafting_texture", "crafting.png"), x, y + 15, 11, 71, 96, 24, 96, 24, 128, 256);
            gui.drawItem(
                cycle(
                    recipe.inputs()
                        .get(0)),
                x + 4,
                y + 19);
            if (type.equals("smelting")) gui.drawItem(new ItemStack(Blocks.furnace), x + 40, y + 19);
            gui.slot(recipe.output(), x + 76, y + 18);
            return;
        }
        drawTexture(pageTexture("crafting_texture", "crafting.png"), x - 2, y - 2, 0, 0, 100, 62, 100, 56, 128, 256);
        for (int i = 0; i < recipe.inputs()
            .size(); i++) {
            gui.slot(
                cycle(
                    recipe.inputs()
                        .get(i)),
                x + i % recipe.width() * 18,
                y + i / recipe.width() * 18);
        }
        gui.slot(recipe.output(), x + 78, y + 18);
    }

    void filler(int x, int y) {
        drawTexture(pageTexture("filler_texture", "page_filler.png"), x - 6, y - 4, 0, 0, 128, 128, 128, 128, 128, 128);
    }

    private ResourceLocation pageTexture(String key, String fallback) {
        String path = BookContents.text(
            gui.contents()
                .metadata(),
            key);
        if (path.isEmpty() || path.equals("patchouli:textures/gui/" + fallback)) {
            return new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/gui/patchouli/" + fallback);
        }
        return new ResourceLocation(path);
    }

    private void relations(JsonObject page, String text, int x, int y) {
        int row = 0;
        for (String id : BookContents.strings(page, "entries")) {
            var entry = gui.contents()
                .entries()
                .stream()
                .filter(
                    e -> e.id()
                        .equals(BookContents.localId(id)))
                .findFirst()
                .orElse(null);
            if (entry == null || !BookProgress.visible(gui.contents(), entry)) continue;
            boolean unlocked = BookProgress.unlocked(gui.contents(), entry);
            gui.button(
                unlocked ? gui.localize(entry.name()) : GuiBook.ui("locked"),
                x,
                y + row++ * 14,
                GuiBook.PAGE_WIDTH,
                () -> { if (unlocked) gui.openLink(id); });
        }
        gui.body(text, x, y + row * 14 + 4);
    }

    private void quest(JsonObject page, String text, int x, int y) {
        String trigger = BookContents.text(page, "trigger");
        boolean manual = trigger.isEmpty();
        String key = gui.entryId();
        boolean done = manual ? BookData.contains(
            gui.contents()
                .id(),
            "quests",
            key) : BookProgress.hasAchievement(trigger);
        String title = translated(page, "title");
        gui.heading(title.isEmpty() ? GuiBook.ui(done ? "complete" : "incomplete") : title, x, y);
        gui.body(text, x, y + 16);
        if (manual) gui.button(
            GuiBook.ui(done ? "mark_incomplete" : "mark_complete"),
            x,
            y + 105,
            GuiBook.PAGE_WIDTH,
            () -> BookData.set(
                gui.contents()
                    .id(),
                "quests",
                key,
                !done));
    }

    private void multiblock(JsonObject page, int x, int y) {
        BookMultiblock model = MultiblockProjection.resolve(page);
        int rotation = rotations.getOrDefault(page, 0);
        int layer = layers.getOrDefault(page, -1);
        MultiblockProjection.drawPreview(model, x, y, GuiBook.PAGE_WIDTH, 76, rotation, layer);
        gui.button("<", x, y + 77, 15, () -> rotations.put(page, Math.floorMod(rotation - 1, 4)));
        gui.button(">", x + 18, y + 77, 15, () -> rotations.put(page, (rotation + 1) % 4));
        if (bool(page, "enable_visualize", true)) gui.button(GuiBook.ui("project"), x + 36, y + 77, 46, () -> {
            MultiblockProjection.start(model, translated(page, "name"));
            for (int i = 0; i < rotation; i++) MultiblockProjection.rotate();
            MultiblockProjection.setLayer(layer);
            mc.displayGuiScreen(null);
        });
        gui.button(
            layer < 0 ? "*" : Integer.toString(layer + 1),
            x + 85,
            y + 77,
            30,
            () -> layers.put(page, layer >= model.sizeY() - 1 ? -1 : layer + 1));
    }

    private void template(String id, JsonObject page, int x, int y) {
        TemplateEngine.Session session = templateSessions
            .computeIfAbsent(page, ignored -> new TemplateEngine.Session());
        var components = session.expand(
            id,
            page,
            template -> templateSources.computeIfAbsent(template, this::loadTemplate),
            PatchouliAPI::getConfigFlag,
            condition -> !BookProgress.advancementsEnabled(gui.contents()) || BookProgress.hasAchievement(condition));
        for (JsonObject component : components) {
            try {
                component(component, x, y);
            } catch (RuntimeException failure) {
                report("component " + component, failure);
                mc.fontRenderer
                    .drawString("[ERROR]", x + number(component, "x", 0), y + number(component, "y", 0), 0xAA0000);
            }
        }
    }

    private JsonObject loadTemplate(String template) {
        ResourceLocation templateId = template.contains(":") ? new ResourceLocation(template)
            : new ResourceLocation(
                gui.contents()
                    .id()
                    .getResourceDomain(),
                template);
        JsonObject builtin = TemplateEngine.builtin(templateId);
        if (builtin != null) return builtin;
        ResourceLocation bookId = new ResourceLocation(
            templateId.getResourceDomain(),
            gui.contents()
                .id()
                .getResourcePath());
        var language = mc.getLanguageManager()
            .getCurrentLanguage();
        String locale = language == null ? "en_us"
            : language.getLanguageCode()
                .toLowerCase(Locale.ROOT);
        String path = "templates/" + templateId.getResourcePath() + ".json";
        for (String prefix : locale.equals("en_us") ? List.of("en_us/", "") : List.of(locale + "/", "en_us/", "")) {
            try {
                return BookContents.read(mc.getResourceManager(), bookId, prefix + path);
            } catch (FileNotFoundException missing) {
                // A translated template falls back as a whole.
            } catch (IOException failure) {
                throw new IllegalArgumentException("Unable to read Patchouli template " + template, failure);
            }
        }
        throw new IllegalArgumentException("Unknown Patchouli template " + template);
    }

    private void component(JsonObject data, int pageX, int pageY) {
        int relativeX = number(data, "x", 0);
        int relativeY = number(data, "y", 0);
        String declaredType = BookContents.text(data, "type");
        String type = builtinType(declaredType);
        if (relativeX == -1) relativeX = switch (type) {
            case "header" -> GuiBook.PAGE_WIDTH / 2;
            case "frame" -> GuiBook.PAGE_WIDTH / 2 - 53;
            default -> 0;
        };
        if (relativeY == -1) relativeY = switch (type) {
            case "frame" -> 7;
            case "separator" -> 12;
            default -> 0;
        };
        int x = pageX + relativeX;
        int y = pageY + relativeY;
        BookPageRegistry.Renderer renderer = BookPageRegistry.component(declaredType);
        if (renderer != null) {
            renderer.render(gui, data, x, y);
            return;
        }
        switch (type) {
            case "text" -> componentText(data, x, y, Math.max(1, 126 - relativeY));
            case "header" -> header(data, x, y);
            case "item" -> {
                if (bool(data, "framed", false)) frame(x - 5, y - 5, 26, 26);
                ItemStack stack = cycle(items(data.get("item")));
                gui.slot(stack, x, y);
                String link = BookContents.text(data, "link");
                if (!link.isEmpty()) gui.click(x, y, 18, 18, List.of(link), () -> open(link));
            }
            case "image" -> componentImage(data, x, y);
            case "entity" -> renderEntity(data, x, y, decimal(data, "render_size", 100), 0);
            case "separator" -> atlas(x + GuiBook.PAGE_WIDTH / 2 - 55, y, 140, 180, 110, 3);
            case "frame" -> {
                if (data.has("width") || data.has("height"))
                    frame(x, y, number(data, "width", 106), number(data, "height", 106));
                else atlas(x, y, 405, 149, 106, 106);
            }
            case "tooltip" -> {
                List<String> tooltip = new ArrayList<>();
                JsonElement lines = data.get("tooltip");
                if (lines != null && lines.isJsonArray()) {
                    for (JsonElement line : lines.getAsJsonArray()) tooltip.add(content(line));
                } else if (lines != null) tooltip.add(content(lines));
                gui.click(x, y, number(data, "width", 0), number(data, "height", 0), tooltip, () -> {});
            }
            case "custom" -> custom(data, x, y);
            default -> throw new IllegalArgumentException("Unknown book component " + declaredType);
        }
    }

    private void componentText(JsonObject data, int x, int y, int maximumHeight) {
        int width = Math.max(1, number(data, "max_width", GuiBook.PAGE_WIDTH));
        int lineHeight = Math.max(1, number(data, "line_height", 10));
        int color = color(data, "color", gui.color("text_color", GuiBook.TEXT_COLOR));
        List<BookTextParser.Line> lines = BookTextParser
            .layout(content(data.get("text")), mc.fontRenderer, width, macros());
        int lineIndex = 0;
        for (BookTextParser.Line line : lines) {
            if ((lineIndex + 1) * lineHeight > maximumHeight) break;
            int row = y + lineIndex++ * lineHeight;
            for (BookTextParser.Span span : line.spans()) {
                int spanX = x + span.x();
                mc.fontRenderer
                    .drawString(span.text(), spanX, row, span.color() == GuiBook.TEXT_COLOR ? color : span.color());
                if (span.command() != null || span.link() != null
                    || !span.tooltip()
                        .isEmpty()) {
                    gui.click(spanX, row, span.width(), lineHeight, span.tooltip(), () -> {
                        if (span.command() != null && mc.thePlayer != null)
                            mc.thePlayer.sendChatMessage(span.command());
                        else if (span.link() != null) open(span.link());
                    });
                }
            }
        }
    }

    private void header(JsonObject data, int x, int y) {
        String title = content(data.get("text"));
        float scale = decimal(data, "scale", 1);
        if (scale <= 0) return;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 0);
            GL11.glScalef(scale, scale, 1);
            mc.fontRenderer.drawString(
                title,
                bool(data, "centered", true) ? -mc.fontRenderer.getStringWidth(title) / 2 : 0,
                0,
                color(data, "color", gui.color("header_color", GuiBook.TEXT_COLOR)));
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void componentImage(JsonObject data, int x, int y) {
        String id = BookContents.text(data, "image");
        Image image = images.computeIfAbsent(id, this::loadImage);
        if (image.width() == 0) return;
        int width = number(data, "width", image.width());
        int height = number(data, "height", image.height());
        drawTexture(
            image.location(),
            x,
            y,
            number(data, "u", 0),
            number(data, "v", 0),
            width,
            height,
            Math.round(width * decimal(data, "scale", 1)),
            Math.round(height * decimal(data, "scale", 1)),
            number(data, "texture_width", 256),
            number(data, "texture_height", 256));
    }

    private void custom(JsonObject data, int x, int y) {
        String name = BookContents.text(data, "class");
        BookPageRegistry.Renderer registered = BookPageRegistry.component(name);
        if (registered != null) {
            registered.render(gui, data, x, y);
            return;
        }
        String key = name + ":" + data;
        BookPageRegistry.Renderer renderer = customComponents.computeIfAbsent(key, ignored -> {
            try {
                Class<? extends BookPageRegistry.Renderer> type = Class.forName(name)
                    .asSubclass(BookPageRegistry.Renderer.class);
                return new Gson().fromJson(data, type);
            } catch (ClassNotFoundException | ClassCastException failure) {
                throw new IllegalArgumentException("Invalid 1.7.10 book component " + name, failure);
            }
        });
        renderer.render(gui, data, x, y);
    }

    private void altarRecipe(String resource, String pageTitle, int x, int y) {
        AltarRecipe recipe = altarRecipes.get(
            new ResourceLocation(resource).getResourcePath()
                .replaceFirst("^altar/", ""));
        if (recipe == null) {
            gui.body(GuiBook.ui("missing"), x, y);
            return;
        }
        ItemStack output = recipe.getDisplayOutput();
        String title = recipe.isItemCraft() ? output.getDisplayName() : GuiBook.ui("recipe." + recipe.getId());
        gui.heading(pageTitle.isEmpty() ? title : pageTitle, x, y);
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

    private void renderEntity(JsonObject data, int x, int y, float renderSize, float extraOffset) {
        if (mc.theWorld == null || renderSize <= 0) return;
        String specification = BookContents.text(data, "entity");
        Entity entity = entities.get(specification);
        if (entity == null || entity.worldObj != mc.theWorld) {
            entity = createEntity(specification);
            if (entity != null) entities.put(specification, entity);
        }
        if (entity == null) {
            gui.body(GuiBook.ui("missing") + " " + specification, x, y);
            return;
        }
        float size = Math.max(1, Math.max(entity.width, entity.height));
        float scale = renderSize / size * 0.8F;
        float rotation = bool(data, "rotate", true) ? mc.theWorld.getTotalWorldTime() % 360
            : decimal(data, "default_rotation", -45);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y + entity.height * scale / 2 + extraOffset * scale, 60);
            GL11.glScalef(-scale, scale, scale);
            GL11.glRotatef(180, 0, 0, 1);
            GL11.glRotatef(rotation, 0, 1, 0);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            RenderHelper.enableStandardItemLighting();
            Render renderer = RenderManager.instance.getEntityRenderObject(entity);
            if (renderer != null) renderer.doRender(entity, 0, 0, 0, 0, 1);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static Entity createEntity(String specification) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return null;
        String[] parts = specification.split("\\{", 2);
        String id = parts[0].trim();
        String vanilla = id.startsWith("minecraft:") ? id.substring(10) : id.replace(':', '.');
        Entity entity = EntityList.createEntityByName(id, mc.theWorld);
        if (entity == null) entity = EntityList.createEntityByName(vanilla, mc.theWorld);
        if (entity == null) {
            for (Object key : EntityList.stringToClassMapping.keySet()) {
                if (key.toString()
                    .replace("_", "")
                    .equalsIgnoreCase(vanilla.replace("_", ""))) {
                    entity = EntityList.createEntityByName(key.toString(), mc.theWorld);
                    break;
                }
            }
        }
        if (entity != null && parts.length > 1) {
            try {
                NBTTagCompound base = new NBTTagCompound();
                entity.writeToNBT(base);
                merge(base, parseNbt(new JsonPrimitive("{" + parts[1])));
                entity.readFromNBT(base);
            } catch (Exception failure) {
                TouhouLittleMaid.LOGGER.warn("Unable to read book entity NBT {}", specification, failure);
            }
        }
        return entity;
    }

    private static void merge(NBTTagCompound target, NBTTagCompound source) {
        for (String key : source.func_150296_c()) {
            NBTBase value = source.getTag(key);
            if (value instanceof NBTTagCompound nested && target.getTag(key) instanceof NBTTagCompound existing) {
                merge(existing, nested);
            } else target.setTag(key, value.copy());
        }
    }

    private void image(JsonObject page, int x, int y) {
        List<String> resources = BookContents.strings(page, "images");
        if (resources.isEmpty()) return;
        int selected = Math.floorMod(imageIndex.getOrDefault(page, 0), resources.size());
        Image image = images.computeIfAbsent(resources.get(selected), this::loadImage);
        if (image.width() > 0) {
            float scale = Math.min(100F / image.width(), 68F / image.height());
            int width = Math.max(1, Math.round(image.width() * scale));
            int height = Math.max(1, Math.round(image.height() * scale));
            int left = x + (GuiBook.PAGE_WIDTH - width) / 2;
            drawTexture(
                image.location(),
                left,
                y,
                0,
                0,
                image.width(),
                image.height(),
                width,
                height,
                image.width(),
                image.height());
            if (bool(page, "border", false)) frame(left - 2, y - 2, width + 4, height + 4);
        }
        if (resources.size() > 1) {
            gui.button(
                (selected + 1) + "/" + resources.size() + " >",
                x + 80,
                y + 69,
                36,
                () -> imageIndex.put(page, (selected + 1) % resources.size()));
        }
    }

    private void frame(int x, int y, int width, int height) {
        int color = 0xFF000000 | gui.color("header_color", GuiBook.TEXT_COLOR);
        Gui.drawRect(x, y, x + width, y + 1, color);
        Gui.drawRect(x, y + height - 1, x + width, y + height, color);
        Gui.drawRect(x, y, x + 1, y + height, color);
        Gui.drawRect(x + width - 1, y, x + width, y + height, color);
    }

    private ResourceLocation bookTexture() {
        String texture = BookContents.text(
            gui.contents()
                .metadata(),
            "book_texture");
        if (texture.isEmpty()) texture = "patchouli:textures/gui/book_brown.png";
        if (texture.matches("patchouli:textures/gui/book_(brown|blue|cyan|gray|green|purple|red)\\.png")) {
            return new ResourceLocation(
                TouhouLittleMaid.MOD_ID,
                "textures/gui/patchouli/" + texture.substring(texture.lastIndexOf('/') + 1));
        }
        return new ResourceLocation(texture);
    }

    private void atlas(int x, int y, int u, int v, int width, int height) {
        drawTexture(bookTexture(), x, y, u, v, width, height, width, height, 512, 256);
    }

    private void drawTexture(ResourceLocation texture, int x, int y, int u, int v, int sourceWidth, int sourceHeight,
        int width, int height, int textureWidth, int textureHeight) {
        if (width <= 0 || height <= 0 || textureWidth <= 0 || textureHeight <= 0) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            mc.getTextureManager()
                .bindTexture(texture);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            Gui.func_152125_a(x, y, u, v, sourceWidth, sourceHeight, width, height, textureWidth, textureHeight);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private Image loadImage(String id) {
        ResourceLocation texture = new ResourceLocation(id);
        try (var stream = mc.getResourceManager()
            .getResource(texture)
            .getInputStream()) {
            BufferedImage image = ImageIO.read(stream);
            if (image != null) return new Image(texture, image.getWidth(), image.getHeight());
        } catch (IOException | RuntimeException failure) {
            report("image " + id, failure);
        }
        return new Image(texture, 0, 0);
    }

    List<ItemStack> items(String specification) {
        return items.computeIfAbsent(specification, BookPages::resolveItems);
    }

    private List<ItemStack> items(JsonElement value) {
        if (value == null || value.isJsonNull()) return List.of();
        if (value.isJsonPrimitive()) return items(value.getAsString());
        List<ItemStack> result = new ArrayList<>();
        if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) result.addAll(items(element));
        } else {
            JsonObject object = value.getAsJsonObject();
            if (object.has("tag")) return items("tag:" + text(object.get("tag")));
            if (object.has("ore")) return items("ore:" + text(object.get("ore")));
            String specification = text(object.get("item"));
            int damage = number(object, "data", number(object, "damage", 0));
            if (damage != 0) specification += "@" + damage;
            int count = number(object, "count", 1);
            if (count != 1) specification += "#" + count;
            if (object.has("nbt")) {
                JsonElement nbt = object.get("nbt");
                specification += nbt.isJsonPrimitive() ? nbt.getAsString() : nbt.toString();
            }
            result.addAll(items(specification));
        }
        return result;
    }

    public static List<ItemStack> resolveItems(String specification) {
        List<ItemStack> result = new ArrayList<>();
        for (String serialized : splitItems(specification)) {
            String part = serialized.trim();
            if (part.isEmpty()) continue;
            if (part.startsWith("ore:") || part.startsWith("tag:")) {
                for (ItemStack ore : OreDictionary.getOres(part.substring(4))) result.add(ore.copy());
                continue;
            }
            int tagStart = part.indexOf('{');
            String id = tagStart < 0 ? part : part.substring(0, tagStart);
            String nbt = tagStart < 0 ? "" : part.substring(tagStart);
            int count = 1;
            int countStart = id.lastIndexOf('#');
            if (countStart > 0) {
                count = Integer.parseInt(id.substring(countStart + 1));
                id = id.substring(0, countStart);
            }
            int metadata = 0;
            int lastColon = id.lastIndexOf(':');
            int at = id.lastIndexOf('@');
            int split = at > 0 ? at : lastColon != id.indexOf(':') ? lastColon : -1;
            if (split > 0) {
                String value = id.substring(split + 1);
                if (value.matches("\\d+|\\*")) {
                    metadata = value.equals("*") ? OreDictionary.WILDCARD_VALUE : Integer.parseInt(value);
                    id = id.substring(0, split);
                }
            }
            ItemStack stack = switch (id) {
                case "minecraft:red_wool", "minecraft:red_banner" -> new ItemStack(Blocks.wool, count, 14);
                case "minecraft:totem_of_undying" -> new ItemStack(Items.book, count);
                default -> {
                    ResourceLocation key = new ResourceLocation(id);
                    var registered = GameRegistry.findItem(key.getResourceDomain(), key.getResourcePath());
                    yield registered == null ? null : new ItemStack(registered, count, metadata);
                }
            };
            if (stack != null) {
                if (!nbt.isEmpty()) {
                    try {
                        stack.setTagCompound(parseNbt(new JsonPrimitive(nbt)));
                    } catch (Exception failure) {
                        throw new IllegalArgumentException("Invalid book item NBT " + part, failure);
                    }
                }
                result.add(stack);
            }
        }
        return List.copyOf(result);
    }

    /** Accept strict JSON compounds and native SNBT without losing legacy numeric tag suffixes. */
    public static NBTTagCompound parseNbt(JsonElement value) {
        if (value == null || value.isJsonNull()) throw new IllegalArgumentException("Book NBT must be a compound");
        NBTBase tag;
        if (value.isJsonObject()) {
            tag = jsonNbt(value);
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive()
            .isString()) {
                String source = value.getAsString();
                JsonElement json = null;
                // JsonParser makes JsonReader lenient internally. Reading the tokens ourselves keeps
                // unquoted names and typed SNBT values such as 1b out of the JSON conversion path.
                try (JsonReader reader = new JsonReader(new StringReader(source))) {
                    reader.setLenient(false);
                    json = strictJson(reader);
                    if (reader.peek() != JsonToken.END_DOCUMENT) json = null;
                } catch (IOException | IllegalStateException ignored) {
                    json = null;
                    // The 1.7.10 parser remains authoritative for native SNBT syntax and tag types.
                }
                if (json != null) {
                    tag = jsonNbt(json);
                } else {
                    try {
                        tag = JsonToNBT.func_150315_a(source);
                    } catch (net.minecraft.nbt.NBTException failure) {
                        throw new IllegalArgumentException("Invalid book NBT " + source, failure);
                    }
                }
            } else throw new IllegalArgumentException("Book NBT must be a compound or SNBT string");
        if (!(tag instanceof NBTTagCompound compound))
            throw new IllegalArgumentException("Book NBT must be a compound");
        return compound;
    }

    private static JsonElement strictJson(JsonReader reader) throws IOException {
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) object.add(reader.nextName(), strictJson(reader));
                reader.endObject();
                return object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) array.add(strictJson(reader));
                reader.endArray();
                return array;
            }
            case STRING -> {
                return new JsonPrimitive(reader.nextString());
            }
            case NUMBER -> {
                return new JsonPrimitive(new BigDecimal(reader.nextString()));
            }
            case BOOLEAN -> {
                return new JsonPrimitive(reader.nextBoolean());
            }
            case NULL -> {
                reader.nextNull();
                return JsonNull.INSTANCE;
            }
            default -> throw new IOException("Expected a JSON value");
        }
    }

    // Native JsonToNBT retains quotes around JSON object keys, so structured JSON needs native tags.
    private static NBTBase jsonNbt(JsonElement value) {
        if (value == null || value.isJsonNull()) throw new IllegalArgumentException("NBT cannot contain null");
        if (value.isJsonObject()) {
            NBTTagCompound result = new NBTTagCompound();
            for (Map.Entry<String, JsonElement> field : value.getAsJsonObject()
                .entrySet()) {
                result.setTag(field.getKey(), jsonNbt(field.getValue()));
            }
            return result;
        }
        if (value.isJsonArray()) {
            NBTTagList result = new NBTTagList();
            byte type = 0;
            for (JsonElement element : value.getAsJsonArray()) {
                NBTBase tag = jsonNbt(element);
                if (type != 0 && type != tag.getId())
                    throw new IllegalArgumentException("NBT lists require one tag type");
                type = tag.getId();
                result.appendTag(tag);
            }
            return result;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return new NBTTagByte((byte) (primitive.getAsBoolean() ? 1 : 0));
        if (primitive.isNumber()) {
            String number = primitive.getAsString();
            if (number.contains(".") || number.contains("e") || number.contains("E"))
                return new NBTTagDouble(primitive.getAsDouble());
            long integer = primitive.getAsLong();
            return integer >= Integer.MIN_VALUE && integer <= Integer.MAX_VALUE ? new NBTTagInt((int) integer)
                : new NBTTagLong(integer);
        }
        return new NBTTagString(primitive.getAsString());
    }

    private static List<String> splitItems(String input) {
        List<String> result = new ArrayList<>();
        int start = 0;
        int nesting = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < input.length(); i++) {
            char current = input.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (quote != 0) {
                if (current == '\\') escaped = true;
                else if (current == quote) quote = 0;
            } else if (current == '"' || current == '\'') quote = current;
            else if (current == '{' || current == '[') nesting++;
            else if (current == '}' || current == ']') nesting--;
            else if (current == ',' && nesting == 0) {
                result.add(input.substring(start, i));
                start = i + 1;
            }
        }
        result.add(input.substring(start));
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

    private void open(String target) {
        if (target.startsWith("http://") || target.startsWith("https://")) gui.confirmLink(target);
        else gui.openLink(target);
    }

    private String content(JsonElement value) {
        if (value == null || value.isJsonNull()) return "";
        if (value.isJsonPrimitive()) return gui.localize(value.getAsString());
        if (value.isJsonArray()) {
            StringBuilder result = new StringBuilder();
            for (JsonElement part : value.getAsJsonArray()) result.append(content(part));
            return result.toString();
        }
        JsonObject object = value.getAsJsonObject();
        String base = text(object.get("text"));
        if (object.has("translate")) {
            List<Object> arguments = new ArrayList<>();
            JsonArray with = object.getAsJsonArray("with");
            if (with != null) for (JsonElement argument : with) arguments.add(content(argument));
            base = net.minecraft.util.StatCollector
                .translateToLocalFormatted(text(object.get("translate")), arguments.toArray());
        }
        StringBuilder result = new StringBuilder("$(push)");
        if (bool(object, "bold", false)) result.append("$(l)");
        if (bool(object, "italic", false)) result.append("$(o)");
        if (bool(object, "underlined", false)) result.append("$(n)");
        if (bool(object, "strikethrough", false)) result.append("$(m)");
        result.append(base);
        if (object.has("extra")) result.append(content(object.get("extra")));
        return result.append("$(pop)")
            .toString();
    }

    private Map<String, String> macros() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("$(item)", "$(#b0b)");
        result.put("$(thing)", "$(#490)");
        JsonObject configured = gui.contents()
            .metadata()
            .getAsJsonObject("macros");
        if (configured != null) for (Map.Entry<String, JsonElement> entry : configured.entrySet()) {
            result.put(
                entry.getKey(),
                entry.getValue()
                    .getAsString());
        }
        return result;
    }

    private String translated(JsonObject page, String key) {
        return content(page.get(key));
    }

    private static String text(JsonElement value) {
        return value == null || value.isJsonNull() ? ""
            : value.isJsonPrimitive() ? value.getAsString() : value.toString();
    }

    private static int number(JsonObject data, String key, int fallback) {
        JsonElement value = data.get(key);
        return value == null || value.isJsonNull() || text(value).isEmpty() ? fallback : value.getAsInt();
    }

    private static float decimal(JsonObject data, String key, float fallback) {
        JsonElement value = data.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsFloat();
    }

    private static boolean bool(JsonObject data, String key, boolean fallback) {
        JsonElement value = data.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsBoolean();
    }

    private static int color(JsonObject data, String key, int fallback) {
        String value = text(data.get(key));
        if (value.isEmpty()) return fallback;
        try {
            return Integer.parseInt(value.startsWith("#") ? value.substring(1) : value, 16);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private void report(String key, Exception failure) {
        if (errors.add(key)) TouhouLittleMaid.LOGGER.warn("Unable to render book {}", key, failure);
    }

    private record Image(ResourceLocation location, int width, int height) {}
}
