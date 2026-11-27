package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;

import cpw.mods.fml.common.discovery.ASMDataTable;

/** PORT: upstream util/AnnotatedInstanceUtil — FML 1.7.10 supplies annotation scan data during preInit. */
public final class AnnotatedInstanceUtil {

    private AnnotatedInstanceUtil() {}

    /** Collect names only; other mods have not necessarily registered their items yet. */
    public static List<String> getExtensionClassNames(ASMDataTable data) {
        TreeSet<String> names = new TreeSet<>();
        for (ASMDataTable.ASMData annotation : data.getAll(LittleMaidExtension.class.getName())) {
            names.add(annotation.getClassName());
        }
        return List.copyOf(names);
    }

    public static List<ILittleMaid> getModExtensions(List<String> classNames) {
        List<ILittleMaid> extensions = new ArrayList<>();
        for (String name : new TreeSet<>(classNames)) {
            try {
                ILittleMaid extension = Class.forName(name, true, ILittleMaid.class.getClassLoader())
                    .asSubclass(ILittleMaid.class)
                    .getConstructor()
                    .newInstance();
                extensions.add(extension);
            } catch (ReflectiveOperationException | ClassCastException | LinkageError error) {
                TouhouLittleMaid.LOGGER.error("Failed to load maid extension {}", name, error);
            }
        }
        return List.copyOf(extensions);
    }
}
