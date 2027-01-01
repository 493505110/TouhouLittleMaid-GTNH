package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.settings.GameSettings;

import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPages;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.template.TemplateEngine;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Line;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Span;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/** MIT. Real-font assertions for the embedded Patchouli text and template pipeline. */
public final class PatchouliTextChecks {

    private PatchouliTextChecks() {}

    public static int run(Minecraft minecraft) {
        Checks checks = new Checks();
        FontRenderer font = minecraft.fontRenderer;
        checks.require(font != null, "use the initialized Minecraft FontRenderer");
        List<Line> styled = BookTextParser.layout("$(k)a$(l)b$(m)c$(n)d$(o)e$()f", font, 116);
        checks.require(
            find(styled, "a").text()
                .contains("\u00a7k"),
            "obfuscated formatting");
        checks.require(
            find(styled, "b").text()
                .contains("\u00a7l"),
            "bold formatting");
        checks.require(
            find(styled, "c").text()
                .contains("\u00a7m"),
            "strikethrough formatting");
        checks.require(
            find(styled, "d").text()
                .contains("\u00a7n"),
            "underline formatting");
        checks.require(
            find(styled, "e").text()
                .contains("\u00a7o"),
            "italic formatting");
        checks.require(
            find(styled, "f").text()
                .equals("f"),
            "reset clears formatting");
        List<Line> colors = BookTextParser.layout("$(4)red$(l:other/entry)link$(/l)rest$(#abc)hex", font, 400);
        checks.require(find(colors, "red").color() == 0xAA0000, "legacy color");
        checks.require("other/entry".equals(find(colors, "link").link()), "link target metadata");
        checks.require(find(colors, "rest").color() == 0xAA0000, "closing link restores previous color");
        checks.require(find(colors, "rest").link() == null, "closing link clears target");
        checks.require(find(colors, "hex").color() == 0xAABBCC, "short hexadecimal color");
        List<Line> scopes = BookTextParser.layout("$(4)A$(push)$(2)B$(pop)C", font, 116);
        checks.require(find(scopes, "B").color() == 0x00AA00, "nested style applies");
        checks.require(find(scopes, "C").color() == 0xAA0000, "style stack restores outer style");
        List<Line> actions = BookTextParser.layout("$(t:help)tip$(/t)plain$(c:/say hello)go$(/c)end", font, 300);
        checks.require(
            find(actions, "tip").tooltip()
                .equals(List.of("help")),
            "tooltip attached to text");
        checks.require(
            find(actions, "plain").tooltip()
                .isEmpty(),
            "closing tooltip clears help");
        checks.require("/say hello".equals(find(actions, "go").command()), "command action attached");
        checks.require(find(actions, "end").command() == null, "closing command clears action");
        List<Line> invalid = BookTextParser.layout("$(c:say hello)bad$(/c)", font, 116);
        checks.require(find(invalid, "bad").command() == null, "malformed command cannot execute");
        List<Line> breaks = BookTextParser.layout("one\ntwo$(br)three$(p)four", font, 116);
        checks.require(breaks.size() == 5, "native newline, br and paragraph breaks");
        String cjk = "幻想乡女仆手册测试文字";
        List<Line> wrapped = BookTextParser.layout("$(l:test)" + cjk + "$(/l)", font, 24);
        checks.require(wrapped.size() > 1 && plain(wrapped).equals(cjk), "CJK wrapping preserves text");
        for (Line line : wrapped) {
            for (Span span : line.spans()) {
                checks.require("test".equals(span.link()), "wrapped CJK fragment retains link");
            }
        }
        List<Line> list = BookTextParser.layout("$(li2)nested long content wraps to another line", font, 70);
        checks.require(list.size() > 1, "list text wraps");
        checks.require(
            list.get(1)
                .spans()
                .get(0)
                .x() == 8,
            "list continuation keeps indentation");
        Map<String, String> macros = new LinkedHashMap<>();
        macros.put("$(first)", "$(second)");
        macros.put("$(second)", "$(l)macro$()");
        checks.require(plain(BookTextParser.layout("$(first)", font, 116, macros)).equals("macro"), "nested macros");
        checks.require(
            BookTextParser.expandMacros("$(cycle)", Map.of("$(cycle)", "$(cycle)"))
                .equals("$(cycle)"),
            "circular macro terminates");
        List<Line> aliases = BookTextParser.layout("$(list2)first<br>$(4)red/$plain", font, 400);
        checks.require(
            aliases.size() == 2 && plain(aliases).equals("\u25e6 firstredplain"),
            "upstream default list and HTML break aliases render through the common parser");
        checks.require(
            find(aliases, "red").color() == 0xAA0000
                && find(aliases, "plain").color() == find(BookTextParser.layout("plain", font, 400), "plain").color(),
            "upstream slash-dollar alias resets text formatting");
        checks.require(
            BookTextParser.expandMacros("<br>", Map.of("<br>", "overridden"))
                .equals("overridden"),
            "book macros override upstream default aliases");
        BookTextParser.registerCommand("smoke_text", style -> {
            style.format('n');
            return "registered";
        });
        BookTextParser.registerFunction("smoke_function", (value, style) -> value.toUpperCase(java.util.Locale.ROOT));
        checks.require(
            find(BookTextParser.layout("$(smoke_text)", font, 116), "registered").text()
                .contains("\u00a7n"),
            "addon text command applies style");
        checks.require(
            plain(BookTextParser.layout("$(smoke_function:hello)", font, 116)).equals("HELLO"),
            "addon text function receives argument");
        checks.require(
            plain(BookTextParser.layout("$(unregistered)", font, 116)).equals("$(unregistered)"),
            "unknown command remains visible");
        String key = minecraft.gameSettings.keyBindUseItem.getKeyDescription();
        checks.require(
            plain(BookTextParser.layout("$(k:" + key + ")", font, 300))
                .equals(GameSettings.getKeyDisplayString(minecraft.gameSettings.keyBindUseItem.getKeyCode())),
            "keybind command reads actual configured key");
        checks.require(
            plain(BookTextParser.layout("$(playername)", font, 300)).equals(minecraft.thePlayer.getCommandSenderName()),
            "playername command");
        templateChecks(checks);
        return checks.count;
    }

    private static void templateChecks(Checks checks) {
        JsonObject variables = json("{\"title\":\"Fantasy\",\"count\":7,\"child\":{\"extra\":\"nested\"}}");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("#count"), variables)
                .getAsInt() == 7,
            "variable preserves numeric type");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("Hello #title#!"), variables)
                .getAsString()
                .equals("Hello Fantasy!"),
            "inline template substitution");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("  hELLO tHERE ->trim->fcapital"), variables)
                .getAsString()
                .equals("Hello There"),
            "template function chain");
        checks.require(
            !TemplateEngine.resolve(new JsonPrimitive("#missing->exists"), variables)
                .getAsBoolean(),
            "missing variable exists guard");
        JsonObject stacks = json("""
            {"named":{"item":"minecraft:paper","count":3,"nbt":{"display":{"Name":"Template paper"}}},
             "variant":"minecraft:planks@2#4","missing":"demo:unregistered","ore":{"ore":"logWood"}}
            """);
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("#named->iname"), stacks)
                .getAsString()
                .equals("Template paper"),
            "item name function preserves custom display NBT");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("#named->icount"), stacks)
                .getAsInt() == 3,
            "item count function preserves serialized object count");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("#variant->iexists"), stacks)
                .getAsBoolean(),
            "item existence function accepts native metadata syntax");
        JsonObject variant = TemplateEngine.resolve(new JsonPrimitive("#variant->stacks"), stacks)
            .getAsJsonArray()
            .get(0)
            .getAsJsonObject();
        checks.require(
            variant.get("data")
                .getAsInt() == 2
                && variant.get("count")
                    .getAsInt() == 4,
            "stacks function retains metadata and count");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("#ore->stacks"), stacks)
                .getAsJsonArray()
                .size() > 0,
            "stacks function accepts native ore dictionary ingredient objects");
        checks.require(
            !TemplateEngine.resolve(new JsonPrimitive("#missing->iexists"), stacks)
                .getAsBoolean(),
            "unregistered item does not exist");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("minecraft:pig->ename"), stacks)
                .getAsString()
                .equals(net.minecraft.util.StatCollector.translateToLocal("entity.Pig.name")),
            "entity name function uses the actual 1.7.10 registry translation");
        checks.require(
            TemplateEngine.resolve(new JsonPrimitive("minecraft:pig{CustomName:\"Template pig\"}->ename"), stacks)
                .getAsString()
                .equals("Template pig"),
            "entity name function preserves entity custom-name NBT");
        checks.require(
            BookPages.resolveItems("minecraft:paper{\"display\":{\"Name\":\"Page paper\"}}")
                .get(0)
                .getDisplayName()
                .equals("Page paper"),
            "page item JSON NBT preserves native compound keys");
        checks.require(
            BookPages.createEntity("minecraft:pig{\"CustomName\":\"JSON pig\"}")
                .getCommandSenderName()
                .equals("JSON pig"),
            "page entity JSON NBT preserves native compound keys");
        var nativeNbt = BookPages.parseNbt(new JsonPrimitive("{byte:1b,short:2s,long:3L,ints:[1,2]}"));
        checks.require(
            nativeNbt.getTag("byte")
                .getId() == 1
                && nativeNbt.getTag("short")
                    .getId() == 2
                && nativeNbt.getTag("long")
                    .getId() == 4
                && nativeNbt.getTag("ints")
                    .getId() == 11,
            "native SNBT keeps byte, short, long and integer-array tag types");
        Map<String, JsonObject> templates = new LinkedHashMap<>();
        templates.put("smoke:parent", json("""
            {"include":[{"template":"child","as":"child","x":7,"y":8,"using":{"text":"#title->upper"}}],
             "components":[{"type":"header","text":"Hello #title#!","x":1,"y":2},
                           {"type":"text","guard":"#missing->exists","text":"hidden"},
                           {"type":"text","flag":"disabled","text":"disabled"},
                           {"type":"text","advancement":"unmet","text":"locked"}]}
            """));
        templates.put("smoke:child", json("""
            {"components":[{"type":"text","x":3,"y":4,"text":"#text"},
                           {"type":"text","text":"#extra","guard":false}]}
            """));
        List<JsonObject> result = TemplateEngine.expand(
            "smoke:parent",
            variables,
            templates::get,
            flag -> !"disabled".equals(flag),
            advancement -> !"unmet".equals(advancement));
        checks.require(result.size() == 2, "guard, flag and advancement filter components");
        checks.require(
            result.get(0)
                .get("text")
                .getAsString()
                .equals("FANTASY"),
            "included using binding");
        checks.require(
            result.get(0)
                .get("x")
                .getAsInt() == 10
                && result.get(0)
                    .get("y")
                    .getAsInt() == 12,
            "include adds x/y offset");
        checks.require(
            result.get(0)
                .get("group")
                .getAsString()
                .equals("child."),
            "include group scope");
        checks.require(
            result.get(1)
                .get("text")
                .getAsString()
                .equals("Hello Fantasy!"),
            "parent variable scope");
        final boolean[] setup = { false };
        TemplateEngine.registerProcessor("smoke:processor", () -> new TemplateEngine.Processor() {

            @Override
            public void setup(JsonObject page) {
                setup[0] = page.get("title")
                    .getAsString()
                    .equals("Fantasy");
            }

            @Override
            public JsonElement process(String key) {
                return "derived".equals(key) ? new JsonPrimitive("processed") : null;
            }

            @Override
            public boolean allowRender(String group) {
                return !"hidden".equals(group);
            }
        });
        templates.put("smoke:processed", json("""
            {"processor":"smoke:processor","components":[{"type":"text","text":"#derived"},
            {"type":"text","text":"excluded","group":"hidden"}]}
            """));
        List<JsonObject> processed = TemplateEngine.expand("smoke:processed", variables, templates::get);
        checks.require(setup[0], "processor setup receives variables");
        checks.require(
            processed.size() == 1 && processed.get(0)
                .get("text")
                .getAsString()
                .equals("processed"),
            "processor resolves variables and filters groups");
        templates.put("smoke:cycle", json("{\"include\":[{\"template\":\"cycle\",\"as\":\"loop\"}]}"));
        boolean cycleRejected = false;
        try {
            TemplateEngine.expand("smoke:cycle", variables, templates::get);
        } catch (IllegalArgumentException expected) {
            cycleRejected = true;
        }
        checks.require(cycleRejected, "cyclic template inclusion rejected");
        boolean missingRejected = false;
        try {
            TemplateEngine.expand("smoke:missing", variables, templates::get);
        } catch (IllegalArgumentException expected) {
            missingRejected = true;
        }
        checks.require(missingRejected, "missing template reports useful failure");
        checks.require(
            variables.get("title")
                .getAsString()
                .equals("Fantasy"),
            "template expansion preserves source");
    }

    private static JsonObject json(String source) {
        return new JsonParser().parse(source)
            .getAsJsonObject();
    }

    private static Span find(List<Line> lines, String text) {
        for (Line line : lines) {
            for (Span span : line.spans()) {
                if (span.text()
                    .replaceAll("\u00a7[0-9a-fk-or]", "")
                    .equals(text)) return span;
            }
        }
        throw new IllegalStateException("Missing text span: " + text);
    }

    private static String plain(List<Line> lines) {
        StringBuilder result = new StringBuilder();
        for (Line line : lines) {
            for (Span span : line.spans()) result.append(
                span.text()
                    .replaceAll("\u00a7[0-9a-fk-or]", ""));
        }
        return result.toString();
    }

    private static final class Checks {

        private int count;

        private void require(boolean condition, String message) {
            if (!condition) throw new IllegalStateException("Patchouli text/template: " + message);
            count++;
        }
    }
}
