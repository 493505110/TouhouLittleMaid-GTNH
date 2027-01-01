package com.github.tartaricacid.touhoulittlemaid.compat.waila;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;

import cpw.mods.fml.common.Loader;

/**
 * Optional Waila 1.19 integration. Reflection keeps Waila out of the published
 * classpath while the runtime proxy still implements its provider interface.
 */
public final class WailaCompat {

    private static boolean registered;

    private WailaCompat() {}

    public static void register() {
        if (registered || !Loader.isModLoaded("Waila")) {
            return;
        }
        try {
            ClassLoader loader = WailaCompat.class.getClassLoader();
            Class<?> providerType = Class.forName("mcp.mobius.waila.api.IWailaEntityProvider", true, loader);
            Class<?> registrarType = Class.forName("mcp.mobius.waila.api.impl.ModuleRegistrar", true, loader);
            Object registrar = registrarType.getMethod("instance")
                .invoke(null);
            Object provider = Proxy
                .newProxyInstance(providerType.getClassLoader(), new Class<?>[] { providerType }, new MaidProvider());
            registrarType.getMethod("registerBodyProvider", providerType, Class.class)
                .invoke(registrar, provider, EntityMaid.class);
            registered = true;
            TouhouLittleMaid.LOGGER.info("Registered Waila maid information provider");
        } catch (ReflectiveOperationException | RuntimeException error) {
            TouhouLittleMaid.LOGGER.warn("Unable to register optional Waila integration", error);
        }
    }

    private static final class MaidProvider implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            String name = method.getName();
            if ("getWailaBody".equals(name) && arguments != null
                && arguments.length >= 2
                && arguments[0] instanceof EntityMaid maid
                && arguments[1] instanceof List<?>) {
                @SuppressWarnings("unchecked")
                List<String> tip = (List<String>) arguments[1];
                appendMaidInfo(tip, maid);
                return tip;
            }
            if ("toString".equals(name)) {
                return "Touhou Little Maid Waila provider";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == arguments[0];
            }
            return null;
        }
    }

    private static void appendMaidInfo(List<String> tip, EntityMaid maid) {
        if (!maid.isTamed()) {
            return;
        }
        // Wawla uses the local Forge UsernameCache, which can be empty on a dedicated server connection.
        if (maid.getOwner() instanceof EntityPlayer owner) {
            String label = StatCollector.translateToLocal("tooltip.wawla.owner") + ":";
            String unknown = StatCollector.translateToLocal("tooltip.wawla.unknownplayer");
            for (int i = 0; i < tip.size(); i++) {
                String line = tip.get(i);
                if (line.startsWith(label) && line.substring(label.length())
                    .trim()
                    .equals(unknown)) {
                    tip.set(i, label + " " + owner.getCommandSenderName());
                    break;
                }
            }
        }
        tip.add(
            infoLine(
                "task",
                maid.getTask()
                    .getName()));
        MaidActivity activity = maid.getSchedule()
            .getActivityAt(maid.worldObj.getWorldTime());
        String activityKey = "gui.touhou_little_maid.activity." + activity.name()
            .toLowerCase(Locale.ROOT);
        tip.add(infoLine("schedule", StatCollector.translateToLocal(activityKey)));
        tip.add(infoLine("favorability", maid.getFavorabilityLevel()));
        appendBaubles(tip, maid.getBaubleInventory());
        if (maid.isMaidInvulnerable()) {
            tip.add("§5" + StatCollector.translateToLocal("tooltips.touhou_little_maid.info.invulnerable"));
        }
    }

    private static void appendBaubles(List<String> tip, BaubleInventory inventory) {
        List<String> names = new ArrayList<>();
        for (int slot = 0; slot < inventory.getUnlockedSlots(); slot++) {
            if (inventory.getStackInSlot(slot) != null) {
                names.add(
                    inventory.getStackInSlot(slot)
                        .getDisplayName());
            }
        }
        if (!names.isEmpty()) {
            tip.add(infoLine("baubles", String.join(", ", names)));
        }
    }

    private static String infoLine(String key, Object value) {
        return "§a█ §b" + StatCollector.translateToLocal("tooltips.touhou_little_maid.info." + key) + ": §r" + value;
    }
}
