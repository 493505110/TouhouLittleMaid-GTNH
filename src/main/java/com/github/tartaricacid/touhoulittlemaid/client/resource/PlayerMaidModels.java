package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyMaidPose;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidAssetLoader;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.mojang.authlib.GameProfile;

// PORT: upstream SpecialMaidRenderEvent and PlayerMaidModels using Gecko geometry and local pose actions.
public final class PlayerMaidModels {

    private static final String NAME_PREFIX = "=>";
    private static final Pattern PLAYER_NAME = Pattern.compile("[a-zA-Z0-9_]{1,16}");
    private static final ResourceLocation STEVE_TEXTURE = new ResourceLocation("textures/entity/steve.png");
    private static final ResourceLocation STANDARD = new ResourceLocation(TouhouLittleMaid.MOD_ID, "player_maid");
    private static final ResourceLocation SLIM = new ResourceLocation(TouhouLittleMaid.MOD_ID, "player_maid_slim");
    private static final Map<String, String> LOCATORS = Map.of(
        "armLeftPositioningBone",
        "LeftHandLocator",
        "armRightPositioningBone",
        "RightHandLocator",
        "backpackPositioningBone",
        "BackpackLocator");
    private static final List<LegacyAnimation> POSES = List.of(
        LegacyMaidPose.PLAYER_HEAD,
        LegacyMaidPose.LEGS,
        LegacyMaidPose.PLAYER_ARMS,
        LegacyMaidPose.ARM_SWING,
        LegacyMaidPose.PLAYER_SIT);

    private static final ThreadPoolExecutor DOWNLOADS = new ThreadPoolExecutor(
        0,
        2,
        30L,
        TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),
        new ThreadFactoryBuilder().setNameFormat("TLM player skin %d")
            .setDaemon(true)
            .build());
    private static final Cache<String, SkinRequest> SKINS = CacheBuilder.newBuilder()
        .maximumSize(128)
        .expireAfterAccess(30, TimeUnit.MINUTES)
        .<String, SkinRequest>removalListener(
            removal -> removal.getValue()
                .release())
        .build();
    private static MaidModelEntry fallback;
    private static DynamicTexture fallbackTexture;

    private PlayerMaidModels() {}

    static void load() {
        SKINS.invalidateAll();
        SKINS.cleanUp();
        if (fallbackTexture != null) fallbackTexture.deleteGlTexture();
        fallbackTexture = null;
        fallback = null;
        try {
            registerModel(STANDARD);
            registerModel(SLIM);
            try (InputStream stream = open(STEVE_TEXTURE)) {
                var image = ImageIO.read(stream);
                if (image == null) {
                    throw new IOException("Missing default player skin");
                }
                fallbackTexture = new DynamicTexture(PlayerMaidSkins.normalize(image));
                fallback = entry(STANDARD, fallbackTexture);
            }
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load player maid models", e);
        }
    }

    private static void registerModel(ResourceLocation id) throws Exception {
        var model = new ResourceLocation(
            TouhouLittleMaid.MOD_ID,
            "models/bedrock/entity/" + id.getResourcePath() + ".json");
        try (InputStream stream = open(model)) {
            MaidAssetLoader.registerGeo(id, stream, true, LOCATORS);
        }
        GeckoLibCache.getInstance()
            .getAnimations()
            .put(id, new AnimationFile());
    }

    private static InputStream open(ResourceLocation location) throws IOException {
        return Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(location)
            .getInputStream();
    }

    public static MaidModelEntry get(EntityMaid maid) {
        String nameTag = maid.getCustomNameTag();
        if (fallback == null || !nameTag.startsWith(NAME_PREFIX)) {
            return null;
        }
        String name = nameTag.substring(NAME_PREFIX.length());
        if (!PLAYER_NAME.matcher(name)
            .matches()) {
            return null;
        }
        String key = name.toLowerCase(Locale.ROOT);
        SkinRequest request = SKINS.getIfPresent(key);
        if (request == null) {
            request = new SkinRequest();
            SKINS.put(key, request);
            queueSkin(name, key, knownProfile(maid, name), request);
        }
        return request.entry == null ? fallback : request.entry;
    }

    private static GameProfile knownProfile(EntityMaid maid, String name) {
        var player = maid.worldObj.getPlayerEntityByName(name);
        return player == null ? null : player.getGameProfile();
    }

    private static void queueSkin(String name, String key, GameProfile profile, SkinRequest request) {
        if (DOWNLOADS.getQueue()
            .remainingCapacity() == 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        DOWNLOADS.execute(() -> {
            try {
                var skin = PlayerMaidSkins.load(name, profile, minecraft.func_152347_ac(), minecraft.getProxy());
                if (skin != null) {
                    minecraft.func_152344_a(() -> {
                        if (SKINS.asMap()
                            .get(key) == request) {
                            request.texture = new DynamicTexture(skin.image());
                            request.entry = entry(skin.slim() ? SLIM : STANDARD, request.texture);
                        }
                    });
                }
            } catch (IOException | RuntimeException e) {
                TouhouLittleMaid.LOGGER.debug("Could not load player maid skin for {}", name, e);
            }
        });
    }

    private static MaidModelEntry entry(ResourceLocation id, DynamicTexture texture) {
        return new MaidModelEntry(
            id.toString(),
            id,
            id,
            "",
            STEVE_TEXTURE,
            texture.getGlTextureId(),
            1.0F,
            1.0F,
            List.of(),
            "",
            POSES,
            true,
            true,
            false,
            true);
    }

    private static final class SkinRequest {

        private DynamicTexture texture;
        private MaidModelEntry entry;

        private void release() {
            if (this.texture != null) {
                this.texture.deleteGlTexture();
            }
        }
    }
}
