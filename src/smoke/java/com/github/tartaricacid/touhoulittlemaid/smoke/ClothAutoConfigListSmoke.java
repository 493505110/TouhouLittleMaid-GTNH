// MIT. Headless regression for the bundled AutoConfig list providers and real save callbacks.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.AbstractSequentialList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.IntStream;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.DefaultGuiProviders;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.ComposedGuiRegistryAccess;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.DefaultGuiRegistryAccess;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.GuiRegistry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ListEntry;

public final class ClothAutoConfigListSmoke {

    private static int checks;

    private ClothAutoConfigListSmoke() {}

    public static void main(String[] args) throws Exception {
        var registry = new ComposedGuiRegistryAccess(
            DefaultGuiProviders.apply(new GuiRegistry()),
            new DefaultGuiRegistryAccess());
        Fixture config = new Fixture();
        Fixture defaults = new Fixture();
        int fields = 0;
        for (Field field : Fixture.class.getDeclaredFields()) {
            Object original = field.get(config);
            List<?> before = values(original);
            Class<?> elementType = before.getFirst()
                .getClass();
            List<?> expected = List.of(parse("7", elementType), parse("9", elementType));
            var entries = registry.getAndTransform("cloth.audit." + field.getName(), field, config, defaults, registry);
            require(entries.size() == 1 && entries.getFirst() instanceof ListEntry<?>, field + " provider exists");
            ListEntry<?> entry = (ListEntry<?>) entries.getFirst();
            require(
                entry.getValue()
                    .equals(before) && !entry.isEdited(),
                field + " initial values");
            var first = entry.getElements()
                .getFirst();
            first.setText("7");
            var inserted = entry.insertElement();
            inserted.setText("9");
            require(entry.moveElement(inserted, 1), field + " reorder accepted");
            entry.removeElement(
                entry.getElements()
                    .getLast());
            require(
                entry.getValue()
                    .equals(expected),
                field + " edit insert reorder delete");
            require(
                field.get(config) == original && values(field.get(config)).equals(before),
                field + " isolated draft");
            require(
                entry.getError()
                    .isEmpty() && entry.isEdited(),
                field + " valid edited draft");
            entry.save();
            Object saved = field.get(config);
            require(
                saved != original && field.getType()
                    .isInstance(saved),
                field + " save preserves declared type");
            require(values(saved).equals(expected), field + " save applies values");
            if (field.getType()
                .isArray()) {
                require(saved.getClass() == original.getClass(), field + " exact array component type");
            }
            if (elementType != String.class) {
                first.setText("not a number");
                require(
                    entry.getError()
                        .isPresent(),
                    field + " invalid input reported");
            }
            require(entry.canReset(), field + " reset available");
            entry.reset();
            require(
                entry.getError()
                    .isEmpty()
                    && entry.getValue()
                        .equals(values(field.get(defaults))),
                field + " reset draft");
            require(values(field.get(config)).equals(expected), field + " reset waits for save");
            // A second draft opened from the saved values verifies a reset is persisted by the real callback.
            var resetEntry = (ListEntry<?>) registry
                .getAndTransform("cloth.audit." + field.getName(), field, config, defaults, registry)
                .getFirst();
            resetEntry.reset();
            resetEntry.save();
            require(values(field.get(config)).equals(before), field + " reset persisted");
            require(
                field.getType()
                    .isInstance(field.get(config)),
                field + " reset preserves declared type");
            require(values(original).equals(before), field + " original container unmodified");
            fields++;
        }
        System.out.println("CLOTH_AUTOCONFIG_LIST_PASS fields=" + fields + " checks=" + checks);
    }

    private static Object parse(String value, Class<?> type) {
        if (type == Integer.class) return Integer.valueOf(value);
        if (type == Long.class) return Long.valueOf(value);
        if (type == Float.class) return Float.valueOf(value);
        if (type == Double.class) return Double.valueOf(value);
        return value;
    }

    private static List<?> values(Object value) {
        if (value instanceof List<?>list) return new ArrayList<>(list);
        return IntStream.range(0, Array.getLength(value))
            .mapToObj(index -> Array.get(value, index))
            .toList();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    public static final class Fixture {

        public List<Integer> list = new ArrayList<>(List.of(1, 2));
        public ArrayList<Long> arrayList = new ArrayList<>(List.of(1L, 2L));
        public LinkedList<String> linkedList = new LinkedList<>(List.of("one", "two"));
        public AbstractList<Double> abstractList = new ArrayList<>(List.of(1D, 2D));
        public AbstractSequentialList<Float> sequentialList = new LinkedList<>(List.of(1F, 2F));
        public CustomList<Integer> customList = new CustomList<>(List.of(1, 2));
        public CollectionList<String> collectionList = new CollectionList<>(List.of("one", "two"));
        public FixedIntList fixedList = new FixedIntList(List.of(1, 2));
        public SeededIntList seededList = new SeededIntList(List.of(1, 2));
        public AliasList<String, Integer> aliasedList = new AliasList<>(List.of(1, 2));
        public ListContract<Integer> listContract = new ContractList<>(List.of(1, 2));
        public int[] ints = { 1, 2 };
        public Integer[] boxedInts = { 1, 2 };
        public long[] longs = { 1L, 2L };
        public Long[] boxedLongs = { 1L, 2L };
        public float[] floats = { 1F, 2F };
        public Float[] boxedFloats = { 1F, 2F };
        public double[] doubles = { 1D, 2D };
        public Double[] boxedDoubles = { 1D, 2D };
        public String[] strings = { "one", "two" };
    }

    public static final class CustomList<T> extends ArrayList<T> {

        private CustomList() {}

        private CustomList(List<T> items) {
            super(items);
        }
    }

    public static final class CollectionList<T> extends ArrayList<T> {

        private CollectionList(Collection<T> items) {
            super(items);
        }
    }

    public static final class FixedIntList extends ArrayList<Integer> {

        private FixedIntList() {}

        private FixedIntList(List<Integer> items) {
            super(items);
        }
    }

    public static final class SeededIntList extends ArrayList<Integer> {

        private SeededIntList() {
            add(99);
        }

        private SeededIntList(List<Integer> items) {
            super(items);
        }
    }

    public static final class AliasList<A, B> extends ArrayList<B> {

        private AliasList() {}

        private AliasList(List<B> items) {
            super(items);
        }
    }

    public interface ListContract<T> extends List<T> {
    }

    public static final class ContractList<T> extends ArrayList<T> implements ListContract<T> {

        private ContractList() {}

        private ContractList(List<T> items) {
            super(items);
        }
    }
}
