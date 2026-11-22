package com.github.tartaricacid.touhoulittlemaid.compat.cloth;

import static com.github.tartaricacid.touhoulittlemaid.compat.cloth.MenuIntegration.label;
import static com.github.tartaricacid.touhoulittlemaid.compat.cloth.MenuIntegration.placeholder;

import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigEntryBuilder;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream compat/cloth/GlobalAIIntegration.java — show the upstream controls without initializing AI services.
@SideOnly(Side.CLIENT)
final class GlobalAIIntegration {

    private GlobalAIIntegration() {}

    static void aiChat(ConfigBuilder root, ConfigEntryBuilder entries) {
        var category = root.getOrCreateCategory(label("global_ai"));
        var llm = entries.startSubCategory(label("global_ai.llm"))
            .setExpanded(true);
        llm.add(
            placeholder(
                "global_ai.llm_enable",
                entries.startBooleanToggle(label("global_ai.llm_enable"), true)
                    .build()));
        llm.add(
            placeholder(
                "global_ai.auto_gen_setting_enabled",
                entries.startBooleanToggle(label("global_ai.auto_gen_setting_enabled"), true)
                    .build()));
        llm.add(
            placeholder(
                "global_ai.llm_proxy_address",
                entries.startStrField(label("global_ai.llm_proxy_address"), "")
                    .build()));
        llm.add(
            placeholder(
                "global_ai.maid_history_compress_token_limit",
                entries.startIntField(label("global_ai.maid_history_compress_token_limit"), 48)
                    .setMin(8)
                    .setMax(1024)
                    .build()));
        llm.add(
            placeholder(
                "global_ai.max_tokens_per_player",
                entries.startIntField(label("global_ai.max_tokens_per_player"), Integer.MAX_VALUE)
                    .build()));
        category.addEntry(llm.build());

        var tts = entries.startSubCategory(label("global_ai.tts"))
            .setExpanded(true);
        tts.add(
            placeholder(
                "global_ai.tts_enable",
                entries.startBooleanToggle(label("global_ai.tts_enable"), true)
                    .build()));
        tts.add(
            placeholder(
                "global_ai.tts_proxy_address",
                entries.startStrField(label("global_ai.tts_proxy_address"), "")
                    .build()));
        tts.add(
            placeholder(
                "global_ai.tts_language",
                entries.startStringDropdownMenu(label("global_ai.tts_language"), "en_us")
                    .setSelections(List.of("en_us"))
                    .build()));
        category.addEntry(tts.build());

        var stt = entries.startSubCategory(label("global_ai.stt"))
            .setExpanded(true);
        stt.add(
            placeholder(
                "global_ai.stt_enable",
                entries.startBooleanToggle(label("global_ai.stt_enable"), true)
                    .build()));
        stt.add(
            placeholder(
                "global_ai.stt_type",
                entries
                    .startSelector(
                        label("global_ai.stt_type"),
                        new String[] { "PLAYER2", "ALIYUN", "SILICONFLOW", "TENCENT" },
                        "PLAYER2")
                    .build()));
        stt.add(
            placeholder(
                "global_ai.stt_microphone",
                entries.startSelector(label("global_ai.stt_microphone"), new String[] { "" }, "")
                    .build()));
        stt.add(
            placeholder(
                "global_ai.maid_can_chat_distance",
                entries.startIntSlider(label("global_ai.maid_can_chat_distance"), 12, 1, 256)
                    .build()));
        stt.add(
            placeholder(
                "global_ai.stt_proxy_address",
                entries.startStrField(label("global_ai.stt_proxy_address"), "")
                    .build()));
        category.addEntry(stt.build());
    }
}
