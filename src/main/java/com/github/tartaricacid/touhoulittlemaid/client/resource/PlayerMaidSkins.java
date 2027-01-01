package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.minecraft.MinecraftSessionService;

// PORT: upstream PlayerMaidModels. Read full skins because the 1.7.10 skin buffer crops every skin to 64x32.
final class PlayerMaidSkins {

    private static final Pattern PROFILE_ID = Pattern.compile("[0-9a-f]{32}");
    private static final Pattern SKIN_HASH = Pattern.compile("[0-9a-f]{32,64}");

    private PlayerMaidSkins() {}

    static Skin load(String name, GameProfile knownProfile, MinecraftSessionService session, Proxy proxy)
        throws IOException {
        MinecraftProfileTexture texture = knownProfile == null ? null
            : session.getTextures(knownProfile, false)
                .get(MinecraftProfileTexture.Type.SKIN);
        if (texture == null) {
            URI profileUri = URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name);
            byte[] payload = fetch(profileUri, proxy, 4096);
            if (payload == null) {
                return null;
            }
            String id;
            try (var reader = new InputStreamReader(new ByteArrayInputStream(payload), StandardCharsets.UTF_8)) {
                id = new JsonParser().parse(reader)
                    .getAsJsonObject()
                    .get("id")
                    .getAsString();
            }
            if (!PROFILE_ID.matcher(id)
                .matches()) {
                return null;
            }
            UUID uuid = UUID
                .fromString(id.replaceFirst("(........)(....)(....)(....)(............)", "$1-$2-$3-$4-$5"));
            GameProfile profile = session.fillProfileProperties(new GameProfile(uuid, name), false);
            texture = session.getTextures(profile, false)
                .get(MinecraftProfileTexture.Type.SKIN);
        }
        if (texture == null || !SKIN_HASH.matcher(texture.getHash())
            .matches()) {
            return null;
        }
        URI skinUri = URI.create("https://textures.minecraft.net/texture/" + texture.getHash());
        byte[] payload = fetch(skinUri, proxy, 128 * 1024);
        if (payload == null) {
            return null;
        }
        BufferedImage image = readSkin(payload);
        return image == null ? null : new Skin(image, "slim".equals(texture.getMetadata("model")));
    }

    private static byte[] fetch(URI uri, Proxy proxy, int limit) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) uri.toURL()
            .openConnection(proxy);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] payload = input.readNBytes(limit + 1);
                return payload.length <= limit ? payload : null;
            }
        } finally {
            connection.disconnect();
        }
    }

    private static BufferedImage readSkin(byte[] payload) throws IOException {
        var readers = ImageIO.getImageReadersByFormatName("png");
        if (!readers.hasNext()) {
            return null;
        }
        ImageReader reader = readers.next();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(payload))) {
            reader.setInput(input);
            if (reader.getWidth(0) != 64 || (reader.getHeight(0) != 32 && reader.getHeight(0) != 64)) {
                return null;
            }
            return normalize(reader.read(0));
        } finally {
            reader.dispose();
        }
    }

    static BufferedImage normalize(BufferedImage source) {
        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = skin.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
            if (source.getHeight() == 32) {
                mirrorLimb(graphics, source, 0, 16, 16, 48);
                mirrorLimb(graphics, source, 40, 16, 32, 48);
            }
        } finally {
            graphics.dispose();
        }
        if (source.getHeight() == 32 && isOpaqueHat(skin)) {
            for (int y = 0; y < 16; y++) {
                for (int x = 32; x < 64; x++) {
                    skin.setRGB(x, y, skin.getRGB(x, y) & 0xFFFFFF);
                }
            }
        }
        setOpaque(skin, 0, 0, 32, 16);
        setOpaque(skin, 0, 16, 64, 32);
        setOpaque(skin, 16, 48, 48, 64);
        return skin;
    }

    private static void mirrorLimb(Graphics2D graphics, BufferedImage source, int x, int y, int leftX, int leftY) {
        for (int cap = 4; cap <= 8; cap += 4) {
            mirrorFace(graphics, source, x + cap, y, leftX + cap, leftY, 4);
        }
        for (int side = 0; side < 16; side += 4) {
            int reflectedSide = side % 8 == 0 ? 8 - side : side;
            mirrorFace(graphics, source, x + reflectedSide, y + 4, leftX + side, leftY + 4, 12);
        }
    }

    private static void mirrorFace(Graphics2D graphics, BufferedImage source, int x, int y, int leftX, int leftY,
        int height) {
        graphics.drawImage(source, leftX + 4, leftY, leftX, leftY + height, x, y, x + 4, y + height, null);
    }

    private static boolean isOpaqueHat(BufferedImage skin) {
        for (int y = 0; y < 16; y++) {
            for (int x = 32; x < 64; x++) {
                if ((skin.getRGB(x, y) >>> 24) < 128) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void setOpaque(BufferedImage skin, int minX, int minY, int maxX, int maxY) {
        for (int y = minY; y < maxY; y++) {
            for (int x = minX; x < maxX; x++) {
                skin.setRGB(x, y, skin.getRGB(x, y) | 0xFF000000);
            }
        }
    }

    record Skin(BufferedImage image, boolean slim) {}
}
