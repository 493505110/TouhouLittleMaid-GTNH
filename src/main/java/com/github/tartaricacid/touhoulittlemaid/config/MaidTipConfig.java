package com.github.tartaricacid.touhoulittlemaid.config;

import java.util.Locale;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

// PORT: upstream RenderConfig — local HUD settings backed by the Forge configuration file.
public enum MaidTipConfig {

    COMPASS("EnableCompassTip"),
    GOLDEN_APPLE("EnableGoldenAppleTip"),
    POTION("EnablePotionTip"),
    MILK_BUCKET("EnableMilkBucketTip"),
    GLASS_BOTTLE("EnableGlassBottleTip"),
    NAME_TAG("EnableNameTagTip"),
    LEAD("EnableLeadTip"),
    SADDLE("EnableSaddleTip"),
    SHEARS("EnableShearsTip");

    private final String propertyName;
    private Property property;

    MaidTipConfig(String propertyName) {
        this.propertyName = propertyName;
    }

    static void load(Configuration configuration) {
        for (MaidTipConfig tip : values()) {
            tip.property = configuration.get("render", tip.propertyName, true);
        }
    }

    public String menuKey() {
        return "render.enable_" + name().toLowerCase(Locale.ROOT) + "_tip";
    }

    public boolean isEnabled() {
        return this.property == null || this.property.getBoolean();
    }

    public void setEnabled(boolean enabled) {
        this.property.set(enabled);
    }
}
