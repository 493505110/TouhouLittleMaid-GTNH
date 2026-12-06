package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.template;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPages;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

// PORT: Patchouli client/book/template/{BookTemplate,TemplateInclusion,VariableAssigner}.java.
// Compile to JSON components so the 1.7.10 renderer and addon components share one variable model.
public final class TemplateEngine {

    private static final Pattern INLINE = Pattern.compile("#([^#]+)#");
    private static final Map<String, Supplier<Processor>> PROCESSORS = new ConcurrentHashMap<>();
    private static final Map<String, UnaryOperator<JsonElement>> FUNCTIONS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Supplier<InputStream>> BUILTINS = new ConcurrentHashMap<>();

    static {
        registerFunction("lower", value -> string(text(value).toLowerCase(Locale.ROOT)));
        registerFunction("upper", value -> string(text(value).toUpperCase(Locale.ROOT)));
        registerFunction("trim", value -> string(text(value).trim()));
        registerFunction("capital", value -> string(capitalize(text(value), false)));
        registerFunction("fcapital", value -> string(capitalize(text(value), true)));
        registerFunction("i18n", value -> string(StatCollector.translateToLocal(text(value))));
        registerFunction("exists", value -> new JsonPrimitive(value != null && !value.isJsonNull()));
        registerFunction("inv", value -> new JsonPrimitive(!truth(value)));
        registerFunction("iname", value -> {
            ItemStack stack = item(value);
            return string(stack == null ? "" : stack.getDisplayName());
        });
        registerFunction("icount", value -> {
            ItemStack stack = item(value);
            return new JsonPrimitive(stack == null ? 0 : stack.stackSize);
        });
        registerFunction("iexists", value -> new JsonPrimitive(item(value) != null));
        registerFunction("ename", value -> string(entityName(text(value))));
        registerFunction("stacks", TemplateEngine::stacks);
    }

    private TemplateEngine() {}

    public interface Processor {

        default void setup(JsonObject variables) {}

        default JsonElement process(String key) {
            return null;
        }

        default boolean allowRender(String group) {
            return true;
        }
    }

    public static void registerProcessor(String id, Supplier<Processor> factory) {
        PROCESSORS.put(id, factory);
    }

    public static void registerFunction(String id, UnaryOperator<JsonElement> function) {
        FUNCTIONS.put(id, function);
    }

    public static void registerBuiltin(ResourceLocation id, Supplier<InputStream> stream) {
        BUILTINS.put(java.util.Objects.requireNonNull(id), java.util.Objects.requireNonNull(stream));
    }

    public static JsonObject builtin(ResourceLocation id) {
        Supplier<InputStream> factory = BUILTINS.get(id);
        if (factory == null) return null;
        try (InputStream stream = factory.get()) {
            if (stream == null) throw new IllegalArgumentException("Empty builtin template: " + id);
            return new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
        } catch (IOException failure) {
            throw new IllegalArgumentException("Unable to read builtin template: " + id, failure);
        }
    }

    public static List<JsonObject> expand(String id, JsonObject page, Function<String, JsonObject> resolver) {
        return expand(id, page, resolver, ignored -> true, ignored -> true);
    }

    public static List<JsonObject> expand(String id, JsonObject page, Function<String, JsonObject> resolver,
        Predicate<String> flags, Predicate<String> advancements) {
        return new Session().expand(id, page, resolver, flags, advancements);
    }

    /** A page owns one session: processor state survives frames, while lock checks stay dynamic. */
    public static final class Session {

        private final Map<String, Processor> processors = new LinkedHashMap<>();

        public List<JsonObject> expand(String id, JsonObject page, Function<String, JsonObject> resolver,
            Predicate<String> flags, Predicate<String> advancements) {
            List<JsonObject> result = new ArrayList<>();
            compile(id, page, resolver, flags, advancements, "", Map.of(), 0, 0, new HashSet<>(), processors, result);
            return List.copyOf(result);
        }
    }

    /** Resolve a value independently, useful for processors and addon component fields. */
    public static JsonElement resolve(JsonElement value, JsonObject variables) {
        return resolve(value, new Context(variables, "", Map.of(), null), 0);
    }

    private static void compile(String id, JsonObject page, Function<String, JsonObject> resolver,
        Predicate<String> flags, Predicate<String> advancements, String scope, Map<String, JsonElement> bindings,
        int offsetX, int offsetY, Set<String> active, Map<String, Processor> processors, List<JsonObject> target) {
        if (active.size() >= 64 || !active.add(id)) {
            throw new IllegalArgumentException("Circular or excessively nested Patchouli template: " + id);
        }
        try {
            JsonObject template = resolver.apply(id);
            if (template == null) throw new IllegalArgumentException("Unknown Patchouli template: " + id);
            String processorKey = id + "@" + scope;
            boolean initialized = processors.containsKey(processorKey);
            Processor processor = initialized ? processors.get(processorKey)
                : createProcessor(text(template.get("processor")));
            Context context = new Context(page, scope, bindings, processor);
            if (!initialized) {
                if (processor != null) processor.setup(context.variables());
                processors.put(processorKey, processor);
            }
            List<JsonObject> components = new ArrayList<>();
            JsonArray included = template.getAsJsonArray("include");
            if (included != null) {
                for (JsonElement element : included) {
                    JsonObject include = element.getAsJsonObject();
                    String child = text(resolve(include.get("template"), context, 0));
                    String alias = text(resolve(include.get("as"), context, 0));
                    if (child.isEmpty() || alias.isEmpty()) {
                        throw new IllegalArgumentException("Template include needs template and as");
                    }
                    if (!child.contains(":") && id.contains(":")) {
                        child = id.substring(0, id.indexOf(':') + 1) + child;
                    }
                    Map<String, JsonElement> local = new LinkedHashMap<>();
                    JsonObject using = include.getAsJsonObject("using");
                    if (using != null) {
                        for (Map.Entry<String, JsonElement> binding : using.entrySet()) {
                            local.put(binding.getKey(), resolve(binding.getValue(), context, 0));
                        }
                    }
                    compile(
                        child,
                        page,
                        resolver,
                        flags,
                        advancements,
                        scope + alias + ".",
                        local,
                        offsetX + number(resolve(include.get("x"), context, 0)),
                        offsetY + number(resolve(include.get("y"), context, 0)),
                        active,
                        processors,
                        components);
                }
            }
            JsonArray rawComponents = template.getAsJsonArray("components");
            if (rawComponents != null) {
                for (JsonElement element : rawComponents) {
                    JsonObject component = resolve(element, context, 0).getAsJsonObject();
                    if (!visible(component, flags, advancements)) continue;
                    component.addProperty("x", number(component.get("x")) + offsetX);
                    component.addProperty("y", number(component.get("y")) + offsetY);
                    String group = text(component.get("group"));
                    component.addProperty("group", scope + group);
                    components.add(component);
                }
            }
            for (JsonObject component : components) {
                String group = text(component.get("group"));
                String relative = group.startsWith(scope) ? group.substring(scope.length()) : group;
                if (processor == null || relative.isEmpty() || processor.allowRender(relative)) target.add(component);
            }
        } finally {
            active.remove(id);
        }
    }

    private static boolean visible(JsonObject component, Predicate<String> flags, Predicate<String> advancements) {
        if (component.has("guard") && !truth(component.get("guard"))) return false;
        String flag = text(component.get("flag"));
        if (!flag.isEmpty() && !flags.test(flag)) return false;
        String advancement = text(component.get("advancement"));
        return advancement.isEmpty() || advancements.test(advancement) != truth(component.get("negate_advancement"));
    }

    private static Processor createProcessor(String id) {
        if (id.isEmpty()) return null;
        Supplier<Processor> factory = PROCESSORS.get(id);
        if (factory != null) return factory.get();
        try {
            return (Processor) Class.forName(id)
                .getDeclaredConstructor()
                .newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalArgumentException("Cannot create Patchouli template processor " + id, e);
        }
    }

    private static JsonElement resolve(JsonElement value, Context context, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Recursive Patchouli variable");
        if (value == null || value.isJsonNull()) return JsonNull.INSTANCE;
        if (value.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject()
                .entrySet()) {
                result.add(entry.getKey(), resolve(entry.getValue(), context, depth + 1));
            }
            return result;
        }
        if (value.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement element : value.getAsJsonArray()) result.add(resolve(element, context, depth + 1));
            return result;
        }
        if (!value.getAsJsonPrimitive()
            .isString()) return copy(value);
        String source = value.getAsString();
        Matcher inline = INLINE.matcher(source);
        StringBuffer expanded = new StringBuffer();
        boolean replaced = false;
        while (inline.find()) {
            replaced = true;
            JsonElement replacement = expression("#" + inline.group(1), context, depth + 1);
            inline.appendReplacement(expanded, Matcher.quoteReplacement(text(replacement)));
        }
        if (replaced) {
            inline.appendTail(expanded);
            return expression(expanded.toString(), context, depth + 1);
        }
        return expression(source, context, depth + 1);
    }

    private static JsonElement expression(String source, Context context, int depth) {
        int function = source.lastIndexOf("->");
        if (function >= 0) {
            String name = source.substring(function + 2);
            UnaryOperator<JsonElement> operation = FUNCTIONS.get(name);
            if (operation == null) throw new IllegalArgumentException("Unknown Patchouli variable function " + name);
            return operation.apply(expression(source.substring(0, function), context, depth + 1));
        }
        if (!source.startsWith("#")) return string(source);
        String key = source.substring(1);
        JsonElement value = context.bindings()
            .get(key);
        if (value == null && context.processor() != null) value = context.processor()
            .process(key);
        if (value == null) value = lookup(context.page(), context.scope() + key);
        return value == null ? JsonNull.INSTANCE : copy(value);
    }

    private static JsonElement lookup(JsonObject page, String key) {
        if (page.has(key)) return page.get(key);
        JsonElement current = page;
        for (String part : key.split("\\.")) {
            if (current == null || !current.isJsonObject()) return null;
            current = current.getAsJsonObject()
                .get(part);
        }
        return current;
    }

    private static JsonElement copy(JsonElement element) {
        return element == null ? JsonNull.INSTANCE : new JsonParser().parse(element.toString());
    }

    private static String text(JsonElement value) {
        return value == null || value.isJsonNull() ? ""
            : value.isJsonPrimitive() ? value.getAsString() : value.toString();
    }

    private static JsonPrimitive string(String value) {
        return new JsonPrimitive(value);
    }

    private static int number(JsonElement value) {
        return value == null || value.isJsonNull() || text(value).isEmpty() ? 0 : value.getAsInt();
    }

    private static boolean truth(JsonElement value) {
        return value != null && !value.isJsonNull()
            && value.isJsonPrimitive()
            && !text(value).isEmpty()
            && !"false".equals(text(value))
            && value.getAsBoolean();
    }

    private static String capitalize(String text, boolean lower) {
        String source = lower ? text.toLowerCase(Locale.ROOT) : text;
        StringBuilder result = new StringBuilder();
        boolean initial = true;
        for (int i = 0; i < source.length(); i++) {
            char letter = source.charAt(i);
            result.append(initial ? Character.toTitleCase(letter) : letter);
            initial = Character.isWhitespace(letter);
        }
        return result.toString();
    }

    private static String entityName(String id) {
        var entity = BookPages.createEntity(id);
        return entity == null ? "" : entity.getCommandSenderName();
    }

    private static ItemStack item(JsonElement value) {
        List<ItemStack> resolved = resolveStacks(value);
        return resolved.isEmpty() ? null : resolved.get(0);
    }

    private static List<ItemStack> resolveStacks(JsonElement value) {
        if (value == null || value.isJsonNull()) return List.of();
        if (value.isJsonArray()) {
            List<ItemStack> result = new ArrayList<>();
            for (JsonElement element : value.getAsJsonArray()) result.addAll(resolveStacks(element));
            return result;
        }
        JsonObject object = value.isJsonObject() ? value.getAsJsonObject() : null;
        String specification = object == null ? text(value)
            : object.has("ore") ? "ore:" + text(object.get("ore"))
                : object.has("tag") ? "tag:" + text(object.get("tag")) : text(object.get("item"));
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack original : BookPages.resolveItems(specification)) {
            ItemStack stack = original.copy();
            if (object != null) {
                if (object.has("count")) stack.stackSize = number(object.get("count"));
                if (object.has("data")) stack.setItemDamage(number(object.get("data")));
                else if (object.has("damage")) stack.setItemDamage(number(object.get("damage")));
                if (object.has("nbt")) {
                    stack.setTagCompound(BookPages.parseNbt(object.get("nbt")));
                }
            }
            result.add(stack);
        }
        return result;
    }

    private static JsonElement stacks(JsonElement value) {
        JsonArray result = new JsonArray();
        for (ItemStack stack : resolveStacks(value)) {
            JsonObject serialized = new JsonObject();
            serialized.addProperty("item", String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem())));
            serialized.addProperty("data", stack.getItemDamage());
            serialized.addProperty("count", stack.stackSize);
            if (stack.hasTagCompound()) serialized.addProperty(
                "nbt",
                stack.getTagCompound()
                    .toString());
            result.add(serialized);
        }
        return result;
    }

    private record Context(JsonObject page, String scope, Map<String, JsonElement> bindings, Processor processor) {

        private JsonObject variables() {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : page.entrySet()) {
                if (scope.isEmpty()) result.add(entry.getKey(), copy(entry.getValue()));
                else if (entry.getKey()
                    .startsWith(scope)) {
                        result.add(
                            entry.getKey()
                                .substring(scope.length()),
                            copy(entry.getValue()));
                    }
            }
            JsonElement nested = scope.isEmpty() ? page : lookup(page, scope.substring(0, scope.length() - 1));
            if (nested != null && nested.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : nested.getAsJsonObject()
                    .entrySet()) {
                    result.add(entry.getKey(), copy(entry.getValue()));
                }
            }
            bindings.forEach((key, value) -> result.add(key, copy(value)));
            return result;
        }
    }
}
