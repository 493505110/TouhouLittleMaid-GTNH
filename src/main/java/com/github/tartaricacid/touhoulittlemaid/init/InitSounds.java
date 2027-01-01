package com.github.tartaricacid.touhoulittlemaid.init;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

// PORT: upstream init/InitSounds.java — 1.7.10 registers string events through sounds.json.
public final class InitSounds {

    public static final String CAMERA_USE = TouhouLittleMaid.MOD_ID + ":item.camera_use";
    public static final String ALTAR_CRAFT = TouhouLittleMaid.MOD_ID + ":block.altar_craft";
    public static final String CHESS_CHECK = TouhouLittleMaid.MOD_ID + ":block.chess_check";
    public static final String GOMOKU = TouhouLittleMaid.MOD_ID + ":block.gomoku";
    public static final String GOMOKU_RESET = TouhouLittleMaid.MOD_ID + ":block.gomoku_reset";
    public static final String GAME_WIN = TouhouLittleMaid.MOD_ID + ":maid.touhou_little_maid.ai.game_win";
    public static final String GAME_LOST = TouhouLittleMaid.MOD_ID + ":maid.touhou_little_maid.ai.game_lost";
    public static final String BOX_OPEN = TouhouLittleMaid.MOD_ID + ":entity.box";
    public static final String COMPASS_POINT = TouhouLittleMaid.MOD_ID + ":item.compass";
    public static final String RECORDING_START = TouhouLittleMaid.MOD_ID + ":ui.recording_start";
    public static final String RECORDING_END = TouhouLittleMaid.MOD_ID + ":ui.recording_end";

    private InitSounds() {}
}
