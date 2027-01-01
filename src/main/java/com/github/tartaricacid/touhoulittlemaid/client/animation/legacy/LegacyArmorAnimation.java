package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import java.util.function.Predicate;

import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.BiomeGenBase;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;

// PORT: client/animation/inner/MaidArmorAnimation — legacy armor appearance by world and equipment state.
public enum LegacyArmorAnimation implements LegacyAnimation {

    COLD("TempCold", maid -> biomeTemperature(maid) == BiomeGenBase.TempCategory.COLD),
    OCEAN("TempOcean", maid -> biomeTemperature(maid) == BiomeGenBase.TempCategory.OCEAN),
    MEDIUM("TempMedium", maid -> biomeTemperature(maid) == BiomeGenBase.TempCategory.MEDIUM),
    WARM("TempWarm", maid -> biomeTemperature(maid) == BiomeGenBase.TempCategory.WARM),
    ARMOR_LOW("ValueLow", maid -> armorInRange(maid, 0, 5)),
    ARMOR_NORMAL("ValueNormal", maid -> armorInRange(maid, 5, 10)),
    ARMOR_HIGH("ValueHigh", maid -> armorInRange(maid, 10, 15)),
    ARMOR_FULL("ValueFull", maid -> maid.getTotalArmorValue() > 15),
    RAINING("WeatherRaining", maid -> maid.worldObj.isRaining()),
    THUNDERING("WeatherThundering", maid -> maid.worldObj.isThundering());

    private final String[] bones;
    private final Predicate<EntityMaid> visible;

    LegacyArmorAnimation(String suffix, Predicate<EntityMaid> visible) {
        this.bones = boneNames(suffix);
        this.visible = visible;
    }

    public static LegacyArmorAnimation fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/maid/default/armor/temp/cold.js" -> COLD;
            case "animation/maid/default/armor/temp/ocean.js" -> OCEAN;
            case "animation/maid/default/armor/temp/medium.js" -> MEDIUM;
            case "animation/maid/default/armor/temp/warm.js" -> WARM;
            case "animation/maid/default/armor/value/value_low.js" -> ARMOR_LOW;
            case "animation/maid/default/armor/value/value_normal.js" -> ARMOR_NORMAL;
            case "animation/maid/default/armor/value/value_high.js" -> ARMOR_HIGH;
            case "animation/maid/default/armor/value/value_full.js" -> ARMOR_FULL;
            case "animation/maid/default/armor/weather/raining.js" -> RAINING;
            case "animation/maid/default/armor/weather/thundering.js" -> THUNDERING;
            default -> null;
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        boolean hidden = !this.visible.test(maid);
        for (String bone : this.bones) {
            LegacyEntityAnimation.setHidden(model, bone, hidden);
        }
    }

    private static String[] boneNames(String suffix) {
        // Enum constructors run before the enum's static fields.
        String[] names = { "helmet", "chestPlate", "chestPlateLeft", "chestPlateMiddle", "chestPlateRight", "leggings",
            "leggingsLeft", "leggingsMiddle", "leggingsRight", "bootsLeft", "bootsRight" };
        for (int i = 0; i < names.length; i++) {
            names[i] += suffix;
        }
        return names;
    }

    static BiomeGenBase.TempCategory biomeTemperature(EntityMaid maid) {
        double temperature = maid.worldObj
            .getBiomeGenForCoords(MathHelper.floor_double(maid.posX), MathHelper.floor_double(maid.posZ)).temperature;
        if (temperature < 0.15D) {
            return BiomeGenBase.TempCategory.COLD;
        }
        if (temperature < 0.55D) {
            return BiomeGenBase.TempCategory.OCEAN;
        }
        return temperature < 0.95D ? BiomeGenBase.TempCategory.MEDIUM : BiomeGenBase.TempCategory.WARM;
    }

    private static boolean armorInRange(EntityMaid maid, int minExclusive, int maxInclusive) {
        int armor = maid.getTotalArmorValue();
        return armor > minExclusive && armor <= maxInclusive;
    }
}
