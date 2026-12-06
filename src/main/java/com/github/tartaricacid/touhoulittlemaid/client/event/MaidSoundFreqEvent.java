package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidSoundInstance;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// MIT. PORT: upstream client/event/MaidSoundFreqEvent — each listener applies its own frequency setting.
@SideOnly(Side.CLIENT)
public final class MaidSoundFreqEvent {

    @SubscribeEvent
    public void onPlaySoundEvent(PlaySoundEvent17 event) {
        if (event.result instanceof MaidSoundInstance sound) {
            double frequency = sound.getMaid()
                .getSoundFreq() * GeneralConfig.globalMaidSoundFrequency
                / 100.0D;
            if (!sound.canPlaySound() || !sound.isTestSound() && Math.random() > frequency) {
                event.result = null;
            }
        }
    }
}
