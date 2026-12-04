package com.github.tartaricacid.touhoulittlemaid.smoke;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;

/** MIT. Real ASM-discovered addon provider; registration runs through the public postInit callback. */
@LittleMaidExtension
public final class BackpackExtensionProvider implements ILittleMaid {

    static int instances;
    static int registrations;

    public BackpackExtensionProvider() {
        ++instances;
    }

    @Override
    public void addMaidBackpack(BackpackManager manager) {
        if (!BackpackExtensionFixture.isAddonJar()) return;
        BackpackExtensionFixture
            .require(manager == BackpackManager.INSTANCE, "extension receives the public backpack manager");
        ++registrations;
        manager.add(BackpackExtensionFixture.BACKPACK);
    }
}
