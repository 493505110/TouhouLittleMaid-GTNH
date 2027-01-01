package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.Random;

import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code util/SoundUtil}. 1.7.10 has no {@code SoundEvent} type
 * for mod sounds, so the helpers return voice event paths
 * ({@code "<category>.<event>"}) that {@link EntityMaid} resolves against the
 * maid's selected voice pack.
 */
public final class SoundUtil {

    private static final long MORNING_START = 0;
    private static final long MORNING_END = 3000;
    private static final long EVENING_START = 12000;
    private static final long EVENING_END = 15000;

    private SoundUtil() {}

    public static String environmentSound(EntityMaid maid, String fallback, float probability) {
        World world = maid.worldObj;
        Random rand = maid.getRNG();
        long dayTime = world.getWorldTime() % 24000L;
        int x = MathHelper.floor_double(maid.posX);
        int y = MathHelper.floor_double(maid.posY);
        int z = MathHelper.floor_double(maid.posZ);
        BiomeGenBase biome = world.getBiomeGenForCoords(x, z);
        float temperature = biome.getFloatTemperature(x, y, z);
        boolean snowyBiome = biome.getEnableSnow();
        boolean rainBiome = biome.canSpawnLightningBolt();
        boolean snowy = (rainBiome || snowyBiome) && (snowyBiome || temperature < 0.15F);

        // Roughly 6:00 - 9:00.
        if (rand.nextFloat() < probability && MORNING_START < dayTime && dayTime < MORNING_END) {
            return "environment.morning";
        }
        // Roughly 18:00 - 21:00.
        if (rand.nextFloat() < probability && EVENING_START < dayTime && dayTime < EVENING_END) {
            return "environment.night";
        }
        if (rand.nextFloat() < probability && world.isRaining()
            && rainBiome
            && temperature >= 0.15F
            && temperature <= 1.0F) {
            return "environment.rain";
        }
        if (rand.nextFloat() < probability && world.isRaining() && snowy) {
            return "environment.snow";
        }
        if (rand.nextFloat() < probability && temperature < 0.15F) {
            return "environment.cold";
        }
        if (rand.nextFloat() < probability && temperature > 1.0F) {
            return "environment.hot";
        }
        return fallback;
    }

    public static String attackSound(EntityMaid maid, String fallback, float probability) {
        return maid.getRNG()
            .nextFloat() < probability ? "ai.find_target" : fallback;
    }
}
