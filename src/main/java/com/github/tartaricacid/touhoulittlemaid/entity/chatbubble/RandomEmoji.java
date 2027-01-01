package com.github.tartaricacid.touhoulittlemaid.entity.chatbubble;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

// PORT: upstream entity/chatbubble/RandomEmoji and datapack/KaomojiData — use the bundled 1.7.10 data.
public final class RandomEmoji {

    private static final int DURATION = 15 * 20;
    private static final String KAOMOJI_PATH = "/assets/touhou_little_maid/chat_bubble/kaomoji.json";

    private RandomEmoji() {}

    public static void tick(EntityMaid maid) {
        int rate = GeneralConfig.emojiCheckRate;
        int imageWeight = GeneralConfig.imageEmojiWeight;
        int totalWeight = imageWeight + GeneralConfig.kaomojiEmojiWeight;
        if (!GeneralConfig.enableEmoji || totalWeight == 0
            || Math.floorMod(
                maid.ticksExisted + maid.getUniqueID()
                    .getLeastSignificantBits(),
                rate) != 0) {
            return;
        }
        Random random = maid.getRNG();
        if (random.nextInt(totalWeight) < imageWeight) {
            maid.showChatBubble(EmojiChatBubble.ID, Integer.toString(random.nextInt(Integer.MAX_VALUE)), DURATION);
            return;
        }
        MaidActivity activity = maid.getSchedule()
            .getActivityAt(maid.worldObj.getWorldTime());
        if (activity == MaidActivity.REST) {
            showKaomoji(maid, "sleep", false);
        } else {
            boolean idle = activity == MaidActivity.IDLE || maid.getTask() == MaidTaskManager.getIdleTask();
            showKaomoji(maid, idle ? "idle" : "work", true);
        }
    }

    public static void onHurt(EntityMaid maid) {
        if (GeneralConfig.enableEmoji && maid.isChatBubbleShow()
            && maid.getChatBubble()
                .isEmpty()) {
            showKaomoji(maid, "hurt", false);
        }
    }

    private static void showKaomoji(EntityMaid maid, String category, boolean includeCore) {
        List<String> choices = Kaomoji.DATA.getOrDefault(category, List.of());
        List<String> core = includeCore ? Kaomoji.DATA.getOrDefault("core", List.of()) : List.of();
        int total = choices.size() + core.size();
        if (total > 0) {
            int index = maid.getRNG()
                .nextInt(total);
            maid.showChatBubble(
                index < choices.size() ? choices.get(index) : core.get(index - choices.size()),
                DURATION);
        }
    }

    private static final class Kaomoji {

        private static final Map<String, List<String>> DATA = load();

        private static Map<String, List<String>> load() {
            try (var stream = RandomEmoji.class.getResourceAsStream(KAOMOJI_PATH)) {
                if (stream != null) {
                    var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
                    return new Gson().fromJson(reader, new TypeToken<Map<String, List<String>>>() {}.getType());
                }
                TouhouLittleMaid.LOGGER.warn("Missing maid kaomoji data {}", KAOMOJI_PATH);
            } catch (IOException | JsonParseException e) {
                TouhouLittleMaid.LOGGER.warn("Unable to read maid kaomoji data", e);
            }
            return Map.of();
        }
    }
}
