package com.github.tartaricacid.touhoulittlemaid.entity.item.control;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IBroomControl;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;

// PORT: upstream entity/item/control/BroomControlManager — addons register directly during mod initialization.
public final class BroomControlManager {

    public static final BroomControlManager INSTANCE = new BroomControlManager();

    private static final List<IBroomControl.Factory> FACTORIES = new CopyOnWriteArrayList<>(
        List.of(PlayerBroomControl::new));

    private BroomControlManager() {}

    /** Registers a factory for subsequently constructed brooms. */
    public static void register(IBroomControl.Factory factory) {
        FACTORIES.add(Objects.requireNonNull(factory, "factory"));
    }

    public static List<IBroomControl> onBroomInit(EntityBroom broom) {
        List<IBroomControl> controls = new ArrayList<>();
        for (IBroomControl.Factory factory : FACTORIES) {
            controls.add(Objects.requireNonNull(factory.create(broom), "control"));
        }
        controls.sort(
            Comparator.comparingInt(IBroomControl::getPriority)
                .reversed());
        return List.copyOf(controls);
    }
}
