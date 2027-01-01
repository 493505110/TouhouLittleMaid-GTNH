package com.github.tartaricacid.touhoulittlemaid.init;

import java.util.List;
import java.util.function.Consumer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockManager;
import com.github.tartaricacid.touhoulittlemaid.compat.enderstorage.EnderStorageCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.ironchest.IronChestCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.storagedrawers.StorageDrawersCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.ExtraMaidBrainManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.chatbubble.ChatBubbleRegister;
import com.github.tartaricacid.touhoulittlemaid.entity.data.TaskDataRegister;
import com.github.tartaricacid.touhoulittlemaid.entity.item.control.BroomControlManager;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.util.AnnotatedInstanceUtil;

import cpw.mods.fml.common.discovery.ASMDataTable;

/** PORT: upstream init/registry/CommonRegistry#modApiInit — preserve the port's direct registration APIs. */
public final class MaidExtensions {

    private static List<String> classNames = List.of();
    private static boolean initialized;

    private MaidExtensions() {}

    public static void discover(ASMDataTable data) {
        if (!initialized) {
            classNames = AnnotatedInstanceUtil.getExtensionClassNames(data);
        }
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        TouhouLittleMaid.EXTENSIONS = AnnotatedInstanceUtil.getModExtensions(classNames);
        // Keep the upstream registry-by-registry ordering, with built-in defaults already installed.
        register(extension -> extension.addExtraMaidBrain(ExtraMaidBrainManager.INSTANCE));
        register(extension -> extension.addMaidTask(MaidTaskManager.INSTANCE));
        register(extension -> extension.addMaidBackpack(BackpackManager.INSTANCE));
        register(extension -> extension.bindMaidBauble(BaubleManager.INSTANCE));
        register(extension -> extension.addMultiBlock(MultiBlockManager.INSTANCE));
        IronChestCompat.register(ChestManager.INSTANCE);
        StorageDrawersCompat.register(ChestManager.INSTANCE);
        EnderStorageCompat.register(ChestManager.INSTANCE);
        register(extension -> extension.addChestType(ChestManager.INSTANCE));
        ChestManager.INSTANCE.finishRegistration();
        register(extension -> extension.addMaidVehicle(VehicleManager.INSTANCE));
        VehicleManager.INSTANCE.finishRegistration();
        register(extension -> extension.addMaidMeal(MaidMealManager.INSTANCE));
        register(extension -> extension.registerTaskData(TaskDataRegister.INSTANCE));
        TaskDataRegister.INSTANCE.finishRegistration();
        register(extension -> extension.registerChatBubble(ChatBubbleRegister.INSTANCE));
        ChatBubbleRegister.INSTANCE.finishRegistration();
        register(extension -> extension.registerBroomControl(BroomControlManager.INSTANCE));
        register(extension -> extension.registerSpecialCropHandler(SpecialCropManager.INSTANCE));
        register(extension -> extension.registerMaidEdibleBlock(MaidEdibleBlockManager.INSTANCE));
        TouhouLittleMaid.LOGGER.info("Loaded {} maid extensions", TouhouLittleMaid.EXTENSIONS.size());
    }

    private static void register(Consumer<ILittleMaid> callback) {
        // Callback failures must fail startup; do not report a partially registered addon as working.
        TouhouLittleMaid.EXTENSIONS.forEach(callback);
    }
}
